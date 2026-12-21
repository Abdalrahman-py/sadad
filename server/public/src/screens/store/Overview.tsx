import type { ReactNode } from "react";
import { KpiStrip } from "@/components/KpiStrip";
import { StatusMark } from "@/components/StatusMark";
import type { StoreDetail } from "../../api";
import { fmt, fullDay, money } from "../../format";
import type { StoreState } from "../../model";
import { ActivityFeed, Panel, storeEvents } from "./ActivityFeed";
import { SensitiveActions } from "./SensitiveActions";

const Dash = () => <span className="text-grey">—</span>;

/** A label and its value, one row of a details panel. */
export function DetailsList(props: { rows: [string, ReactNode][] }) {
  return (
    <dl className="m-0 grid grid-cols-[auto_1fr] px-[18px] py-1">
      {props.rows.map(([label, value]) => (
        <div key={label} className="contents [&:last-child>*]:border-b-0">
          <dt className="border-rule border-b py-2.5 pe-6 text-[var(--muted)]">{label}</dt>
          <dd className="m-0 border-rule border-b py-2.5 text-left">{value}</dd>
        </div>
      ))}
    </dl>
  );
}

export function Overview(props: { detail: StoreDetail; state: StoreState; write: boolean }) {
  const { detail, state } = props;
  const store = detail.store;
  // Counters come from the store list; a dash until they arrive, or when the ledger never started.
  const summary = state.summary?.initialized ? state.summary : null;
  const number = (value: ReactNode) => (summary ? value : <Dash />);
  const href = `#/stores/${store.id}`;
  return (
    <>
      <KpiStrip
        label="بيانات الدفتر"
        items={[
          {
            label: "زبائن نشطون",
            value: number(fmt(summary?.activeContacts)),
            hint: summary ? `من ${fmt(summary.contacts)} زبونًا مسجّلًا` : "زبائن مسجّلون",
            href,
            loading: false,
          },
          {
            label: "ديون مفتوحة",
            value: number(fmt(summary?.openDebts)),
            hint: "لم تُسدّد بالكامل",
            href,
            loading: false,
          },
          {
            label: "لنا عند الزبائن",
            value: number(money(summary?.receivableCents)),
            hint: "مجموع ما على الزبائن",
            href,
            loading: false,
          },
          {
            label: "علينا للزبائن",
            value: number(money(summary?.payableCents)),
            hint: "رصيد دائن للزبائن",
            href,
            loading: false,
          },
        ]}
      />
      <div className="grid grid-cols-2 items-start gap-[var(--gap)] max-[1000px]:grid-cols-1">
        <Panel id="details-h" title="تفاصيل الحساب">
          <DetailsList
            rows={[
              [
                "اسم المستخدم",
                <span key="username" dir="ltr">
                  {store.username}
                </span>,
              ],
              ["الحالة", <StatusMark key="status" store={store} />],
              [
                "نوع الاشتراك",
                store.subscriptionMode === "permanent"
                  ? "دائم"
                  : store.subscriptionMode === "paused"
                    ? "موقوف مؤقتًا"
                    : "بمدة",
              ],
              [
                "ينتهي في",
                store.subscriptionMode === "timed" && store.subscriptionExpiresAt ? (
                  fullDay(store.subscriptionExpiresAt)
                ) : (
                  <Dash key="expires" />
                ),
              ],
              ["الأجهزة المعتمدة", `${fmt(store.activeDevices)} من ${fmt(store.allowedDevices)}`],
              ["حد الزبائن", fmt(store.debtorLimit)],
              [
                "الحساب موثّق",
                store.verified ? (
                  "نعم"
                ) : (
                  <span key="verified" className="text-amber">
                    لا
                  </span>
                ),
              ],
            ]}
          />
        </Panel>
        <Panel
          id="activity-h"
          title="آخر النشاط"
          tail={
            <a
              href={`#/stores/${store.id}/activity`}
              className="text-[13px] text-ink underline decoration-[#62666d] underline-offset-3"
            >
              السجل الكامل
            </a>
          }
        >
          <ActivityFeed events={storeEvents(detail, state.audit.rows).slice(0, 6)} />
        </Panel>
      </div>
      {props.write ? <SensitiveActions store={store} /> : null}
    </>
  );
}
