import { useState } from "react";
import { StatusMark } from "@/components/StatusMark";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { cn } from "@/lib/utils";
import type { Store } from "../../api";
import { DAY_MS, daysLeft, fmt, fullDay } from "../../format";
import { useActions } from "../../react/controller-context";
import { arabicDays, subscriptionState } from "../../subscription";
import { Panel } from "./ActivityFeed";
import { DetailsList } from "./Overview";

const PERIODS = [30, 90, 180, 365];

const seg =
  "inline-flex flex-wrap gap-[3px] rounded-[var(--r-control)] border border-[var(--border-strong)] bg-ground p-[3px]";
const segButton =
  "h-7 rounded-[5px] px-3 text-[var(--muted)] aria-pressed:bg-[#ffffff14] aria-pressed:text-ink disabled:cursor-not-allowed disabled:opacity-50";

function Extend(props: { store: Store }) {
  const actions = useActions();
  const [days, setDays] = useState(30);
  const { store } = props;
  // quickExtend makes the subscription timed: offering it elsewhere would convert the store.
  const timed = store.subscriptionMode === "timed" && !store.archived;
  const from = Math.max(Date.now(), store.subscriptionExpiresAt ?? 0);
  return (
    <Panel id="extend-h" title="تمديد">
      <div className="flex flex-col gap-3 px-[18px] py-4">
        <span className="text-[var(--muted)]">أضف إلى تاريخ الانتهاء</span>
        <div className={seg}>
          {PERIODS.map((period) => (
            <button
              key={period}
              type="button"
              aria-pressed={days === period}
              disabled={!timed}
              className={segButton}
              onClick={() => setDays(period)}
            >
              {arabicDays(period)}
            </button>
          ))}
        </div>
        <span className="text-[12.5px] text-faint">
          {timed
            ? `ينتهي بعد التمديد في ${fullDay(from + days * DAY_MS)}.`
            : store.archived
              ? "المتجر مؤرشف؛ ألغِ الأرشفة أولًا."
              : store.subscriptionMode === "permanent"
                ? "الاشتراك دائم، لا يحتاج تمديدًا."
                : "الاشتراك موقوف؛ أعد تفعيله أولًا."}
        </span>
        <div>
          <Button
            size="sm"
            className="h-[30px]"
            disabled={!timed}
            onClick={() => actions.quickExtend(store, days)}
          >
            تمديد {arabicDays(days)}
          </Button>
        </div>
      </div>
    </Panel>
  );
}

/** The old mode control: permanent, timed by a number of days, or paused. */
function Mode(props: { store: Store }) {
  const actions = useActions();
  const { store } = props;
  const locked = store.archived;
  const modes: [Store["subscriptionMode"], string][] = [
    ["permanent", "دائم"],
    ["timed", "بعدد أيام"],
    ["paused", "إيقاف مؤقت"],
  ];
  return (
    <Panel id="mode-h" title="نوع الاشتراك">
      <div className="flex flex-col gap-3 px-[18px] py-4">
        <fieldset className={seg} aria-labelledby="mode-h">
          {modes.map(([mode, label]) => (
            <button
              key={mode}
              type="button"
              aria-pressed={store.subscriptionMode === mode}
              disabled={locked}
              className={segButton}
              onClick={() => mode !== "timed" && actions.saveSubscription(mode)}
            >
              {label}
            </button>
          ))}
        </fieldset>
        <span className="text-[12.5px] text-faint">
          «إيقاف مؤقت» ينهي جلسات المتجر ويحفظ المدة المتبقية، ويعيدها عند التفعيل من جديد.
        </span>
        <form
          className="flex flex-wrap items-end gap-2"
          onSubmit={(event) => {
            event.preventDefault();
            const days = Number(new FormData(event.currentTarget).get("days") ?? 0);
            if (Number.isSafeInteger(days) && days > 0) actions.saveSubscription("timed", days);
          }}
        >
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="sub-days">عدد أيام التفعيل</Label>
            <Input
              id="sub-days"
              name="days"
              inputMode="numeric"
              defaultValue="30"
              disabled={locked}
              className="w-28"
            />
          </div>
          <Button type="submit" size="sm" className="h-8" disabled={locked}>
            تفعيل بعدد الأيام
          </Button>
        </form>
      </div>
    </Panel>
  );
}

export function Subscription(props: { store: Store; write: boolean }) {
  const { store } = props;
  const state = subscriptionState(store);
  const left = state.leftMs ?? 0;
  const remaining = store.archived ? (
    <span className="text-grey">—</span>
  ) : store.subscriptionMode === "permanent" ? (
    <span className="text-faint">دائم</span>
  ) : left < 0 ? (
    <span className="text-red">{`انتهى منذ ${arabicDays(daysLeft(-left))}`}</span>
  ) : (
    <span className={state.tone === "warn" ? "text-amber" : undefined}>{fmt(daysLeft(left))}</span>
  );
  return (
    <div
      className={cn(
        "grid items-start gap-[var(--gap)]",
        props.write && "grid-cols-[minmax(0,1fr)_320px] max-[1000px]:grid-cols-1",
      )}
    >
      <div className="flex min-w-0 flex-col gap-[var(--gap)]">
        <Panel id="current-h" title="الاشتراك الحالي">
          <DetailsList
            rows={[
              ["الحالة", <StatusMark key="status" store={store} />],
              ["نوع الاشتراك", store.subscriptionMode === "permanent" ? "دائم" : "بمدة"],
              [
                "ينتهي في",
                store.subscriptionMode === "timed" && store.subscriptionExpiresAt ? (
                  fullDay(store.subscriptionExpiresAt)
                ) : (
                  <span key="expires" className="text-grey">
                    —
                  </span>
                ),
              ],
              ["الأيام المتبقية", remaining],
            ]}
          />
          {store.archived ? (
            <p className="m-0 border-rule border-t px-[18px] py-3 text-[13px] text-[var(--muted)]">
              الحساب مؤرشف: ألغِ الأرشفة أولًا من «إجراءات حساسة».
            </p>
          ) : null}
          {props.write ? null : (
            <p className="m-0 border-rule border-t px-[18px] py-3 text-[13px] text-[var(--muted)]">
              تعديل الاشتراك للإدارة فقط.
            </p>
          )}
        </Panel>
        {props.write ? <Mode store={store} /> : null}
      </div>
      {props.write ? <Extend store={store} /> : null}
    </div>
  );
}
