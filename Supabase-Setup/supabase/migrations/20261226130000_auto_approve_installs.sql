-- A store can auto-approve new installations up to its device cap (off by default), for the Play review demo store.
alter table public.stores add column auto_approve_installs boolean not null default false;

create or replace function sadid_private.enroll(
  p_installation uuid,
  p_key jsonb,
  p_nonce uuid,
  p_label text default '',
  p_staff_name text default ''
) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  v_user uuid := (select auth.uid());
  v_session uuid := ((select auth.jwt()) ->> 'session_id')::uuid;
  v_store_id bigint;
  s public.stores;
  i sadid_private.installations;
  v_generation integer;
  v_first boolean;
  v_approver text;
begin
  if p_key ->> 'kty' is distinct from 'EC'
     or p_key ->> 'crv' is distinct from 'P-256'
     or p_key ? 'd'
     or length(coalesce(p_key ->> 'x', '')) <> 43
     or length(coalesce(p_key ->> 'y', '')) <> 43 then
    raise exception 'invalid_public_key';
  end if;

  if v_user is null or v_session is null
     or coalesce(((select auth.jwt()) -> 'app_metadata' ->> 'force_password_change')::boolean, false) then
    raise exception 'authorization_required';
  end if;

  if not exists (
    select 1 from auth.sessions a
    where a.id = v_session and a.user_id = v_user and (a.not_after is null or a.not_after > clock_timestamp())
  ) then
    raise exception 'authorization_required';
  end if;

  select m.store_id into v_store_id from sadid_private.store_memberships m where m.user_id = v_user;
  if not found then raise exception 'authorization_required'; end if;

  select * into s from public.stores where id = v_store_id for update;
  if not found or s.status <> 'active'
     or s.subscription_mode = 'paused'
     or (s.subscription_mode = 'timed' and coalesce(s.subscription_expires_at, 0) <= (extract(epoch from clock_timestamp()) * 1000)::bigint) then
    raise exception 'store_suspended';
  end if;

  select * into i from sadid_private.installations where id = p_installation;
  if found then
    if i.store_id <> v_store_id or i.public_key <> p_key then raise exception 'installation_key_changed'; end if;
    if i.status = 'revoked' then raise exception 'installation_revoked'; end if;
    update sadid_private.installations
    set label = case when trim(coalesce(p_label, '')) <> '' then left(trim(p_label), 120) else label end,
        staff_name = case when staff_name = '' and trim(coalesce(p_staff_name, '')) <> '' then left(trim(p_staff_name), 80) else staff_name end
    where id = p_installation
    returning * into i;
  else
    select coalesce(max(generation), 0) + 1 into v_generation from sadid_private.installations where store_id = v_store_id;
    -- After any earlier row, revoked ones too, only auto_approve_installs skips the admin.
    v_first := v_generation = 1;
    -- The store row lock above makes the count safe.
    v_approver := case
      when v_first then 'first-phone'
      when s.auto_approve_installs and (
        select count(*) from sadid_private.installations where store_id = v_store_id and status = 'active'
      ) < s.allowed_devices then 'auto-approve'
    end;
    insert into sadid_private.installations(id, store_id, generation, public_key, label, staff_name, status, approved_by, approved_at)
    values (
      p_installation,
      v_store_id,
      v_generation,
      p_key,
      left(trim(coalesce(p_label, '')), 120),
      left(trim(coalesce(p_staff_name, '')), 80),
      case when v_approver is null then 'pending' else 'active' end,
      v_approver,
      case when v_approver is not null then clock_timestamp() end
    )
    returning * into i;
    if v_approver is not null then
      insert into public.sadid_ledger_state(store_id) values (v_store_id) on conflict do nothing;
      insert into sadid_private.control_events(store_id, actor, kind, reason, details)
      values (
        v_store_id,
        v_approver,
        'installation.approved',
        case when v_first then 'أول جهاز لمتجر جديد' else 'اعتماد تلقائي' end,
        jsonb_build_object('installationId', i.id, 'generation', i.generation)
      );
    end if;
  end if;

  begin
    insert into sadid_private.request_nonces(installation_id, nonce) values (p_installation, p_nonce);
  exception when unique_violation then
    raise exception 'proof_replayed';
  end;

  return jsonb_build_object(
    'installationId', i.id,
    'generation', i.generation,
    'status', i.status,
    'label', i.label,
    'staffName', i.staff_name,
    'permissions', i.permissions
  );
end $$;

create or replace function sadid_private.store_json(s public.stores) returns jsonb
language sql stable security invoker set search_path = '' as $$
  select jsonb_build_object(
    'id', s.id,
    'name', s.name,
    'username', s.username,
    'status', s.status,
    'archived', s.status = 'deleted',
    'verified', s.verified,
    'debtorLimit', s.debtor_limit,
    'allowedDevices', s.allowed_devices,
    'permissions', s.permissions,
    'autoApproveInstalls', s.auto_approve_installs,
    'revision', s.revision,
    'createdAt', s.created_at,
    'subscriptionMode', s.subscription_mode,
    'subscriptionActive', sadid_private.subscription_active(s),
    'subscriptionStartedAt', s.subscription_started_at,
    'subscriptionExpiresAt', s.subscription_expires_at,
    'subscriptionRemainingMs', case s.subscription_mode
      when 'paused' then greatest(coalesce(s.subscription_paused_remaining_ms, 0), 0)
      when 'timed' then greatest(coalesce(s.subscription_expires_at, 0) - sadid_private.now_ms(), 0)
    end,
    'activeDevices', (select count(*) from sadid_private.installations where store_id = s.id and status = 'active'),
    'pendingDevices', (select count(*) from sadid_private.installations where store_id = s.id and status = 'pending')
  )
$$;

create or replace function sadid_private.store_settings(s public.stores, p_changes jsonb) returns public.stores
language plpgsql stable security invoker set search_path = '' as $$
declare
  k text;
  v jsonb;
begin
  if jsonb_typeof(p_changes) is distinct from 'object' then raise exception 'invalid_input'; end if;
  for k, v in select key, value from jsonb_each(p_changes) loop
    case k
      when 'name' then
        if jsonb_typeof(v) <> 'string' or length(trim(v #>> '{}')) not between 1 and 120 then raise exception 'invalid_input'; end if;
        s.name := trim(v #>> '{}');
      when 'username' then
        -- The Auth email is <username>@stores.sadad.invalid, so ASCII only and at most 64 characters.
        if jsonb_typeof(v) <> 'string' or (v #>> '{}') !~ '^[A-Za-z0-9._-]{3,64}$' then raise exception 'invalid_input'; end if;
        s.username := v #>> '{}';
      when 'verified' then
        if jsonb_typeof(v) <> 'boolean' then raise exception 'invalid_input'; end if;
        s.verified := (v #>> '{}')::boolean;
      when 'autoApproveInstalls' then
        if jsonb_typeof(v) <> 'boolean' then raise exception 'invalid_input'; end if;
        s.auto_approve_installs := (v #>> '{}')::boolean;
      when 'debtorLimit' then
        if jsonb_typeof(v) <> 'number' or (v #>> '{}')::numeric not between 0 and 1000000 or (v #>> '{}')::numeric % 1 <> 0 then
          raise exception 'invalid_input';
        end if;
        s.debtor_limit := (v #>> '{}')::integer;
      when 'allowedDevices' then
        if jsonb_typeof(v) <> 'number' or (v #>> '{}')::numeric not between 1 and 50 or (v #>> '{}')::numeric % 1 <> 0 then
          raise exception 'invalid_input';
        end if;
        s.allowed_devices := (v #>> '{}')::integer;
      when 'permissions' then
        if jsonb_typeof(v) <> 'object' or exists (
          select 1 from jsonb_each(v) p
          where p.key not in ('contacts', 'debts', 'payments', 'reports', 'analytics', 'export', 'whatsapp', 'appLock')
             or jsonb_typeof(p.value) <> 'boolean'
        ) then
          raise exception 'invalid_input';
        end if;
        s.permissions := s.permissions || v;
      else
        raise exception 'invalid_input';
    end case;
  end loop;
  return s;
end $$;

create or replace function sadid_private.save_store(s public.stores) returns public.stores
language plpgsql security invoker set search_path = '' as $$
begin
  update public.stores set
    name = s.name,
    username = s.username,
    status = s.status,
    suspend_until = s.suspend_until,
    verified = s.verified,
    debtor_limit = s.debtor_limit,
    allowed_devices = s.allowed_devices,
    permissions = s.permissions,
    auto_approve_installs = s.auto_approve_installs,
    subscription_mode = s.subscription_mode,
    subscription_started_at = s.subscription_started_at,
    subscription_expires_at = s.subscription_expires_at,
    subscription_paused_remaining_ms = s.subscription_paused_remaining_ms,
    revision = revision + 1
  where id = s.id
  returning * into s;
  return s;
exception when unique_violation then
  raise exception 'username_taken';
end $$;
