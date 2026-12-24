import { ChevronLeft, Plus } from "lucide-react";
import { Button, buttonVariants } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Switch } from "@/components/ui/switch";
import { DAY_MS, day, fmt } from "../format";
import { type CreatePlan, type CreateState, canWrite } from "../model";
import { useActions, useModel } from "../react/controller-context";
import { usePageHead } from "../react/page-head";
import { arabicCount } from "../subscription";
import { SecretCard } from "./store/SecretCard";

const PLANS: [CreatePlan, string][] = [
  [30, "30 يومًا"],
  [90, "90 يومًا"],
  [365, "سنة"],
  ["permanent", "دائم"],
];

// The prototype's rule: lower-case Latin letters, digits and hyphens, 3 to 30, no edge hyphen.
const USERNAME = /^[a-z0-9](?:[a-z0-9-]{1,28}[a-z0-9])$/;

const seg =
  "inline-flex flex-wrap gap-[3px] rounded-[var(--r-control)] border border-[var(--border-strong)] bg-ground p-[3px]";
const segButton =
  "h-7 rounded-[5px] px-3 text-[var(--muted)] aria-pressed:bg-[#ffffff14] aria-pressed:text-ink";

function usernameHelp(
  username: string,
  taken: boolean,
  stores: { complete: boolean; loading: boolean },
): [string, string] {
  if (!username) {
    return [
      "",
      "يكتبه صاحب المتجر عند الدخول، مثل amal-grocery. حروف إنجليزية صغيرة وأرقام وشرطة.",
    ];
  }
  if (taken) return ["error", "مستخدم من متجر آخر."];
  if (!USERNAME.test(username)) {
    return ["error", "حروف إنجليزية صغيرة وأرقام وشرطة فقط، من 3 إلى 30، بلا شرطة في الطرفين."];
  }
  if (stores.complete) return ["ok", "متاح."];
  if (stores.loading) return ["", "يتحقق من توفّر الاسم…"];
  return ["", "تعذّر التحقق من توفّر الاسم الآن؛ يُفحص عند الإنشاء."];
}

function Field(props: {
  id: string;
  label: string;
  hint?: string;
  hintClass?: string;
  children: React.ReactNode;
}) {
  return (
    <div className="flex flex-col gap-1.5">
      <Label htmlFor={props.id}>{props.label}</Label>
      {props.children}
      {props.hint ? (
        <span
          id={`${props.id}-help`}
          className={
            props.hintClass === "ok"
              ? "text-[12.5px] text-green"
              : props.hintClass === "error"
                ? "text-[12.5px] text-red"
                : "text-[12.5px] text-faint"
          }
        >
          {props.hint}
        </span>
      ) : null}
    </div>
  );
}

/** Success replaces the form with the one-time secret card and the next steps. */
function Created(props: { done: NonNullable<CreateState["done"]> }) {
  const actions = useActions();
  return (
    <div className="mx-auto flex w-full max-w-[600px] flex-col gap-4">
      <SecretCard secret={props.done} storeName={props.done.name} dismissible={false} />
      <div className="flex flex-wrap gap-2">
        <a href={`#/stores/${props.done.storeId}`} className={buttonVariants({ className: "h-8" })}>
          فتح صفحة المتجر
        </a>
        <Button variant="outline" className="h-8" onClick={actions.restartCreate}>
          <Plus aria-hidden strokeWidth={1.75} />
          إنشاء متجر آخر
        </Button>
      </div>
    </div>
  );
}

/** إنشاء متجر: one centred 600px form, then the secret card. */
export function CreateStore() {
  const model = useModel();
  const actions = useActions();
  const state = model.create;
  const write = canWrite(model);
  usePageHead(state.done ? `تم إنشاء ${state.done.name}` : "إنشاء متجر");

  if (!write) {
    return (
      <section className="mx-auto flex w-full max-w-[600px] flex-col gap-2 rounded-[var(--r-panel)] border bg-[#ffffff03] px-[18px] py-5">
        <b className="font-medium text-ink">إنشاء حساب متجر</b>
        <p className="m-0 text-[var(--muted)]">
          هذا القسم للإدارة فقط؛ حسابك للدعم يقرأ ويعرض بلا تعديل.
        </p>
      </section>
    );
  }
  if (state.done) return <Created done={state.done} />;

  // The server refuses a taken name, so a list that failed or is capped never blocks submit.
  const taken = model.stores.rows.some((store) => store.username === state.username);
  const [helpClass, help] = usernameHelp(state.username, taken, model.stores);
  const validUser = USERNAME.test(state.username);
  const ready =
    state.name.trim().length >= 2 &&
    validUser &&
    !taken &&
    state.allowedDevices.trim() !== "" &&
    state.debtorLimit.trim() !== "" &&
    !state.busy;
  const ends = state.paused
    ? "موقوف حتى تمدده"
    : state.plan === "permanent"
      ? "اشتراك دائم"
      : `ينتهي في ${day(Date.now() + state.plan * DAY_MS)}`;
  const devices = Number(state.allowedDevices);
  const debtors = Number(state.debtorLimit);
  const devicesText =
    state.allowedDevices.trim() !== "" && Number.isFinite(devices)
      ? arabicCount(devices, "جهاز واحد", "جهازان", "أجهزة", "جهازًا")
      : "—";
  const debtorsText =
    state.debtorLimit.trim() !== "" && Number.isFinite(debtors) ? fmt(debtors) : "—";
  const extras = `${devicesText}، ${debtorsText} زبون، كل الصلاحيات${state.paused ? "، موقوف" : ""}`;

  return (
    <form
      noValidate
      className="mx-auto flex w-full max-w-[600px] flex-col rounded-[var(--r-panel)] border bg-[#ffffff03]"
      onSubmit={(event) => {
        event.preventDefault();
        actions.createStore();
      }}
    >
      <div className="flex flex-col gap-4 px-[18px] py-5">
        <Field id="create-name" label="اسم المتجر">
          <Input
            id="create-name"
            name="name"
            placeholder="مثال: بقالة الأمل"
            autoComplete="off"
            required
            maxLength={120}
            value={state.name}
            onChange={(event) => actions.setName(event.currentTarget.value)}
          />
        </Field>
        <Field id="create-username" label="اسم المستخدم" hint={help} hintClass={helpClass}>
          <Input
            id="create-username"
            name="username"
            dir="ltr"
            autoComplete="off"
            spellCheck={false}
            required
            aria-invalid={state.username !== "" && (taken || !validUser)}
            aria-describedby="create-username-help"
            value={state.username}
            onChange={(event) => actions.setUsername(event.currentTarget.value)}
          />
        </Field>
        <div className="flex flex-col gap-1.5">
          <span id="create-plan-l" className="text-sm font-medium">
            الاشتراك
          </span>
          <fieldset aria-labelledby="create-plan-l" className={seg}>
            {PLANS.map(([plan, label]) => (
              <button
                key={String(plan)}
                type="button"
                aria-pressed={state.plan === plan}
                className={segButton}
                onClick={() => actions.setPlan(plan)}
              >
                {label}
              </button>
            ))}
          </fieldset>
          <span className="text-[12.5px] text-faint">{ends}.</span>
        </div>
        <details className="rounded-[var(--r-panel)] border">
          <summary className="flex cursor-pointer list-none items-center gap-2 px-[14px] py-3 text-sm font-medium [&::-webkit-details-marker]:hidden">
            <ChevronLeft aria-hidden className="size-3.5 text-faint" strokeWidth={1.75} />
            إعدادات إضافية <span className="font-normal text-faint">· {extras}</span>
          </summary>
          <div className="flex flex-col gap-4 border-t px-[14px] py-4">
            <div className="grid grid-cols-2 gap-4 max-[760px]:grid-cols-1">
              <Field id="create-devices" label="الأجهزة المسموحة">
                <Input
                  id="create-devices"
                  name="allowedDevices"
                  type="number"
                  min={1}
                  max={20}
                  value={state.allowedDevices}
                  onChange={(event) => actions.setAllowedDevices(event.currentTarget.value)}
                />
              </Field>
              <Field id="create-debtors" label="حد الزبائن">
                <Input
                  id="create-debtors"
                  name="debtorLimit"
                  type="number"
                  min={1}
                  value={state.debtorLimit}
                  onChange={(event) => actions.setDebtorLimit(event.currentTarget.value)}
                />
              </Field>
            </div>
            <div className="flex items-center gap-4">
              <div className="flex min-w-0 flex-1 flex-col gap-0.5">
                <Label htmlFor="create-paused">إنشاء الحساب موقوفًا</Label>
                <span className="text-[12.5px] text-faint">
                  لا يعمل التطبيق حتى تمدد الاشتراك، مثلًا قبل الدفع.
                </span>
              </div>
              <Switch
                id="create-paused"
                checked={state.paused}
                onCheckedChange={(checked) => actions.setPaused(checked)}
              />
            </div>
            <p className="m-0 text-[12.5px] text-faint">
              الصلاحيات تُعدّل لاحقًا من «الصلاحيات والحدود» في صفحة المتجر.
            </p>
          </div>
        </details>
        {state.error ? (
          <p role="alert" className="m-0 text-red text-sm">
            {state.error}
          </p>
        ) : null}
      </div>
      <div className="flex flex-wrap items-center gap-3 border-t px-[18px] py-4">
        <span className="text-[12.5px] text-faint">
          بعد الإنشاء تحصل على كلمة مرور مؤقتة ورسالة جاهزة.
        </span>
        <Button type="submit" className="ms-auto h-8" disabled={!ready}>
          إنشاء المتجر
        </Button>
      </div>
    </form>
  );
}
