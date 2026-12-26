import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import type { Store } from "../../api";
import { fmt } from "../../format";
import { useActions } from "../../react/controller-context";
import { PERMISSIONS } from "../../views/common";
import { Panel } from "./ActivityFeed";

const check = "size-4 shrink-0 accent-[var(--text)]";

function Field(props: { id: string; label: string; hint?: string; children: React.ReactNode }) {
  return (
    <div className="flex flex-col gap-1.5">
      <Label htmlFor={props.id}>{props.label}</Label>
      {props.children}
      {props.hint ? <span className="text-[12.5px] text-faint">{props.hint}</span> : null}
    </div>
  );
}

/**
 * الصلاحيات والحدود: every field saveSettings reads (name, username, limits, `perm` per granted
 * permission, `verified`, `autoApproveInstalls`). Support reads it disabled with no save.
 */
export function Settings(props: { store: Store; write: boolean }) {
  const actions = useActions();
  const { store } = props;
  const locked = !props.write || store.archived;
  return (
    <form
      // A new revision after a save refreshes the uncontrolled defaults.
      key={store.revision}
      onSubmit={(event) => {
        event.preventDefault();
        actions.saveSettings(new FormData(event.currentTarget));
      }}
    >
      <fieldset className="m-0 grid grid-cols-[minmax(0,1fr)_320px] items-start gap-[var(--gap)] border-0 p-0 max-[1000px]:grid-cols-1">
        <Panel id="perms-h" title="صلاحيات أجهزة المتجر">
          {Object.entries(PERMISSIONS).map(([name, label]) => (
            <label
              key={name}
              className="flex cursor-pointer items-center gap-3.5 border-rule border-b px-[18px] py-3 last:border-b-0"
            >
              <input
                type="checkbox"
                name="perm"
                value={name}
                defaultChecked={store.permissions[name] !== false}
                disabled={locked}
                className={check}
              />
              {label}
            </label>
          ))}
        </Panel>
        <Panel id="limits-h" title="الحساب والحدود">
          <div className="flex flex-col gap-4 px-[18px] py-4">
            <Field id="set-name" label="اسم المتجر">
              <Input
                id="set-name"
                name="name"
                required
                maxLength={120}
                defaultValue={store.name}
                disabled={locked}
              />
            </Field>
            <Field id="set-username" label="اسم الدخول">
              <Input
                id="set-username"
                name="username"
                required
                dir="ltr"
                pattern="[A-Za-z0-9._\-]{3,64}"
                defaultValue={store.username}
                disabled={locked}
              />
            </Field>
            <Field
              id="set-devices"
              label="عدد الأجهزة المسموحة"
              hint={`لا يقل عن الأجهزة المعتمدة حاليًا (${fmt(store.activeDevices)}).`}
            >
              <Input
                id="set-devices"
                name="allowedDevices"
                inputMode="numeric"
                defaultValue={String(store.allowedDevices)}
                disabled={locked}
              />
            </Field>
            <Field id="set-limit" label="حد الزبائن" hint="أقصى عدد زبائن نشطين.">
              <Input
                id="set-limit"
                name="debtorLimit"
                inputMode="numeric"
                defaultValue={String(store.debtorLimit)}
                disabled={locked}
              />
            </Field>
            <label className="flex cursor-pointer items-center gap-2.5">
              <input
                type="checkbox"
                name="verified"
                defaultChecked={store.verified}
                disabled={locked}
                className={check}
              />
              حساب موثّق
            </label>
            <div className="flex flex-col gap-1">
              <label className="flex cursor-pointer items-center gap-2.5">
                <input
                  type="checkbox"
                  name="autoApproveInstalls"
                  defaultChecked={store.autoApproveInstalls}
                  disabled={locked}
                  aria-describedby="auto-approve-hint"
                  className={check}
                />
                اعتماد الأجهزة الجديدة تلقائيًا
              </label>
              <span id="auto-approve-hint" className="text-[12.5px] text-faint">
                كل من يعرف كلمة مرور المتجر يدخل دون موافقة حتى يمتلئ حد الأجهزة.
              </span>
            </div>
            {store.archived ? (
              <p className="m-0 text-[13px] text-[var(--muted)]">
                الحساب مؤرشف: ألغِ الأرشفة لتعديل الإعدادات.
              </p>
            ) : props.write ? (
              <div>
                <Button type="submit" size="sm" className="h-8">
                  حفظ التغييرات
                </Button>
              </div>
            ) : (
              <p className="m-0 text-[13px] text-[var(--muted)]">التعديل للإدارة فقط.</p>
            )}
          </div>
        </Panel>
      </fieldset>
    </form>
  );
}
