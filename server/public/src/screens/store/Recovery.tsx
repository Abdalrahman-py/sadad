import { Check } from "lucide-react";
import { useEffect, useState } from "react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Textarea } from "@/components/ui/textarea";
import type { StoreDetail } from "../../api";
import { dateTime, fmt, money } from "../../format";
import type { RecoveryState } from "../../model";
import { useActions } from "../../react/controller-context";
import { inspectManifest } from "../../recovery-manifest";
import { Panel } from "./ActivityFeed";

/** The phones a recovery can move commands between: revoked ones, and the active ones after them. */
export function recoveryChoices(detail: StoreDetail) {
  const active = detail.installations.filter((p) => p.status === "active");
  const newest = Math.max(-1, ...active.map((p) => p.generation));
  const old = detail.installations.filter((p) => p.status === "revoked" && p.generation < newest);
  return { active, old };
}

const STEPS = ["اختر الهاتفين", "تحقق من البيان", "السبب والتصريح"];

function Metric(props: { label: string; value: string }) {
  return (
    <div className="flex flex-col gap-1 rounded-[var(--r-panel)] border bg-[#ffffff03] px-3.5 py-3">
      <span className="text-faint text-xs">{props.label}</span>
      <b className="font-medium text-ink">{props.value}</b>
    </div>
  );
}

function preview(state: RecoveryState, detail: StoreDetail) {
  if (!state.manifest.trim()) return { view: null, ready: false };
  const old = detail.installations.find((p) => p.installationId === state.oldId);
  const report = inspectManifest(state.manifest, old);
  const blocking = report.problems.filter((p) => p.blocking);
  const warnings = report.problems.filter((p) => !p.blocking);
  const stats = report.stats;
  const verdict = !stats
    ? "تعذّرت قراءة القائمة."
    : blocking.length
      ? `${fmt(blocking.length)} مشكلة تمنع الاعتماد.`
      : warnings.length
        ? `جاهز للاعتماد مع ${fmt(warnings.length)} تنبيه.`
        : "جاهز للاعتماد.";
  return {
    ready: !!stats && blocking.length === 0,
    view: (
      <div className="flex flex-col gap-3">
        <div className="flex items-center justify-between gap-3">
          <h3 className="m-0 font-medium text-ink">معاينة قبل الاعتماد</h3>
          <span className="text-[13px] text-[var(--muted)]" role="status">
            {verdict}
          </span>
        </div>
        {stats ? (
          <>
            <div className="grid grid-cols-3 gap-2.5 max-[760px]:grid-cols-2">
              <Metric label="الإدخالات" value={fmt(stats.total)} />
              <Metric label="أشخاص" value={fmt(stats.byType["contact.create"] ?? 0)} />
              <Metric label="ديون" value={fmt(stats.byType["debt.create"] ?? 0)} />
              <Metric label="دفعات" value={fmt(stats.byType["payment.create"] ?? 0)} />
              <Metric label="خصم من الرصيد" value={fmt(stats.byType["debt.offset"] ?? 0)} />
              <Metric label="إجمالي الديون" value={money(stats.debtCents)} />
              <Metric label="إجمالي الدفعات" value={money(stats.paymentCents)} />
            </div>
            {stats.first !== null && stats.last !== null ? (
              <p className="m-0 text-[12.5px] text-faint">
                أقدم إدخال {dateTime(stats.first)} · أحدث إدخال {dateTime(stats.last)}
              </p>
            ) : null}
          </>
        ) : null}
        <div className="flex flex-col rounded-[var(--r-panel)] border">
          {report.problems.length ? (
            report.problems.map((problem) => (
              <div
                key={problem.message}
                className="flex flex-col gap-0.5 border-rule border-b px-3.5 py-2.5 last:border-b-0"
              >
                <b className={problem.blocking ? "font-medium text-red" : "font-medium"}>
                  {problem.blocking ? "يمنع الاعتماد" : "تنبيه"}
                </b>
                <span className="text-[12.5px] text-[var(--muted)]">{problem.message}</span>
              </div>
            ))
          ) : (
            <div className="flex flex-col gap-0.5 px-3.5 py-2.5">
              <b className="font-medium">لا مشاكل في الصيغة</b>
              <span className="text-[12.5px] text-[var(--muted)]">
                كل إدخال يحمل النوع ومعرّف العملية وهوية الهاتف السابق.
              </span>
            </div>
          )}
        </div>
        <details>
          <summary className="cursor-pointer text-sm">تفاصيل الإدخالات</summary>
          <div className="mt-2 flex flex-col rounded-[var(--r-panel)] border">
            {report.details.slice(0, 200).map((detailRow) => (
              <div
                key={`${detailRow.at}-${detailRow.text}`}
                className="flex flex-col gap-0.5 border-rule border-b px-3.5 py-2.5 last:border-b-0"
              >
                <b>{detailRow.at}</b>
                <span className="text-[12.5px] text-[var(--muted)]">
                  {detailRow.text} · {detailRow.sub}
                </span>
              </div>
            ))}
          </div>
        </details>
      </div>
    ),
  };
}

function Permits(props: { detail: StoreDetail }) {
  if (!props.detail.recoveryPermits.length) return null;
  return (
    <div className="flex flex-col gap-2">
      <h3 className="m-0 font-medium text-ink">تصاريح الاسترداد السابقة</h3>
      <div className="flex flex-col rounded-[var(--r-panel)] border">
        {props.detail.recoveryPermits.map((permit) => (
          <div
            key={permit.permitId}
            className="flex flex-col gap-0.5 border-rule border-b px-3.5 py-2.5 last:border-b-0"
          >
            <b>
              {permit.approvedBy} · {new Date(permit.expiresAt) > new Date() ? "صالح" : "منتهٍ"}
            </b>
            <span className="text-[12.5px] text-[var(--muted)]">
              {permit.reason} · ينتهي {dateTime(permit.expiresAt)}
            </span>
            <code dir="ltr" className="text-[12.5px] text-faint">
              {permit.permitId}
            </code>
          </div>
        ))}
      </div>
    </div>
  );
}

const select =
  "h-8 w-full rounded-lg border border-input bg-transparent px-2.5 text-sm outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50 disabled:opacity-50";

/** الاسترداد: pick the two phones, check the manifest, then the reason and the permit. */
export function Recovery(props: { detail: StoreDetail; state: RecoveryState; write: boolean }) {
  const actions = useActions();
  const { detail, state } = props;
  const [step, setStep] = useState<1 | 2 | 3>(1);
  // An approval empties the draft, so the next one starts from the phones again.
  useEffect(() => {
    if (state.permit) setStep(1);
  }, [state.permit]);
  const { active, old } = recoveryChoices(detail);
  const permitted = active.length > 0 && old.length > 0 && !detail.store.archived;
  const check = preview(state, detail);
  const optionLabel = (phone: (typeof active)[number]) =>
    `${fmt(phone.generation)} · ${phone.staffName || phone.label || phone.installationId}`;

  if (!props.write) {
    return (
      <Panel id="recovery-h" title="نقل بيانات المتجر إلى هاتف جديد">
        <div className="flex flex-col gap-4 px-[18px] py-4">
          <p className="m-0 text-[13px] text-[var(--muted)]">اعتماد الاسترداد للإدارة فقط.</p>
          <Permits detail={detail} />
        </div>
      </Panel>
    );
  }

  return (
    <Panel id="recovery-h" title="نقل بيانات المتجر إلى هاتف جديد">
      <div className="flex flex-col gap-4 px-[18px] py-4">
        <ol className="flex flex-wrap items-center gap-3 text-[13px]">
          {STEPS.map((label, index) => {
            const number = (index + 1) as 1 | 2 | 3;
            const done = step > number;
            const current = step === number;
            return (
              <li
                key={label}
                aria-current={current ? "step" : undefined}
                className={current ? "font-medium text-ink" : "text-faint"}
              >
                <span
                  className={
                    current
                      ? "me-1.5 inline-grid size-5 place-items-center rounded-full bg-ink text-ground"
                      : done
                        ? "me-1.5 inline-grid size-5 place-items-center rounded-full bg-green text-[#04140f]"
                        : "me-1.5 inline-grid size-5 place-items-center rounded-full border text-faint"
                  }
                >
                  {done ? <Check aria-hidden className="size-3" strokeWidth={2} /> : fmt(number)}
                </span>
                {label}
              </li>
            );
          })}
        </ol>
        <form
          className="flex flex-col gap-4"
          onSubmit={(event) => {
            event.preventDefault();
            if (step === 3) actions.approveRecovery();
          }}
        >
          <fieldset
            disabled={!permitted || state.busy}
            className="m-0 flex flex-col gap-4 border-0 p-0"
          >
            {step === 1 ? (
              <>
                <div className="grid grid-cols-2 gap-4 max-[760px]:grid-cols-1">
                  <div className="flex flex-col gap-1.5">
                    <Label htmlFor="recovery-old">الهاتف القديم</Label>
                    <select
                      id="recovery-old"
                      required
                      value={state.oldId}
                      onChange={(event) =>
                        actions.setRecovery({ oldId: event.currentTarget.value })
                      }
                      className={select}
                    >
                      <option value="">اختر الهاتف السابق</option>
                      {old.map((phone) => (
                        <option key={phone.installationId} value={phone.installationId}>
                          {optionLabel(phone)}
                        </option>
                      ))}
                    </select>
                  </div>
                  <div className="flex flex-col gap-1.5">
                    <Label htmlFor="recovery-new">الهاتف المعتمد الآن</Label>
                    <select
                      id="recovery-new"
                      required
                      value={state.newId}
                      onChange={(event) =>
                        actions.setRecovery({ newId: event.currentTarget.value })
                      }
                      className={select}
                    >
                      <option value="">
                        {active.length ? "اختر الهاتف المعتمد" : "اعتمد الهاتف الجديد أولًا"}
                      </option>
                      {active.map((phone) => (
                        <option key={phone.installationId} value={phone.installationId}>
                          {optionLabel(phone)}
                        </option>
                      ))}
                    </select>
                  </div>
                </div>
                {permitted ? null : (
                  <span className="text-[12.5px] text-amber">
                    يحتاج الاسترداد هاتفًا قديمًا ملغى وهاتفًا معتمدًا حاليًا على الأقل.
                  </span>
                )}
                <div>
                  <Button
                    type="button"
                    size="sm"
                    className="h-8"
                    disabled={!permitted || !state.oldId || !state.newId}
                    onClick={() => setStep(2)}
                  >
                    التالي
                  </Button>
                </div>
              </>
            ) : step === 2 ? (
              <>
                <div className="flex flex-col gap-1.5">
                  <Label htmlFor="recovery-file">اختر ملف القائمة (JSON)</Label>
                  <Input
                    id="recovery-file"
                    type="file"
                    accept="application/json,.json"
                    onChange={(event) => {
                      const file = event.currentTarget.files?.[0];
                      if (file) actions.loadManifestFile(file);
                    }}
                  />
                </div>
                <div className="flex flex-col gap-1.5">
                  <Label htmlFor="recovery-manifest">أو الصق محتوى القائمة</Label>
                  <Textarea
                    id="recovery-manifest"
                    dir="ltr"
                    rows={4}
                    required
                    placeholder="الصق قائمة الأوامر من الهاتف"
                    value={state.manifest}
                    onChange={(event) =>
                      actions.setRecovery({ manifest: event.currentTarget.value })
                    }
                  />
                </div>
                {check.view}
                <div className="flex flex-wrap gap-2">
                  <Button type="button" variant="outline" size="sm" onClick={() => setStep(1)}>
                    رجوع
                  </Button>
                  <Button
                    type="button"
                    size="sm"
                    className="h-8"
                    disabled={!check.ready}
                    onClick={() => setStep(3)}
                  >
                    متابعة
                  </Button>
                </div>
              </>
            ) : (
              <>
                <div className="flex flex-col gap-1.5">
                  <Label htmlFor="recovery-reason">سبب الاسترداد</Label>
                  <Textarea
                    id="recovery-reason"
                    rows={2}
                    maxLength={2000}
                    required
                    placeholder="مثال: تغيير هاتف صاحب المتجر بعد عطل"
                    value={state.reason}
                    onChange={(event) => actions.setRecovery({ reason: event.currentTarget.value })}
                  />
                </div>
                <div className="flex flex-wrap gap-2">
                  <Button type="button" variant="outline" size="sm" onClick={() => setStep(2)}>
                    رجوع
                  </Button>
                  <Button type="submit" size="sm" className="h-8" disabled={!check.ready}>
                    اعتماد الاسترداد
                  </Button>
                </div>
              </>
            )}
          </fieldset>
        </form>
        {state.error ? (
          <p role="alert" className="m-0 text-red text-sm">
            {state.error}
          </p>
        ) : null}
        {state.permit ? (
          <div
            role="status"
            className="flex flex-col gap-1.5 rounded-[var(--r-control)] border border-green/40 bg-green/10 px-3.5 py-3"
          >
            <b>تم اعتماد الاسترداد</b>
            <p dir="ltr" className="m-0 font-medium text-ink">
              {state.permit.permitId}
            </p>
            <p className="m-0 text-[12.5px] text-[var(--muted)]">
              ينتهي {dateTime(state.permit.expiresAt)}. انسخ رقم التصريح إلى الهاتف المعتمد ← مزامنة
              السجلات والاسترداد ← إدخال تصريح الاسترداد.
            </p>
          </div>
        ) : null}
        <Permits detail={detail} />
      </div>
    </Panel>
  );
}
