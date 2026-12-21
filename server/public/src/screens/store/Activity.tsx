import { StateBlock } from "@/components/StateBlock";
import { Button } from "@/components/ui/button";
import type { AuditSource } from "../../api";
import { fmt } from "../../format";
import type { StoreState } from "../../model";
import { useActions } from "../../react/controller-context";
import { Ago, auditWhat, Panel } from "./ActivityFeed";

const SOURCES: [AuditSource, string][] = [
  ["control", "إجراءات الإدارة"],
  ["access", "قراءات الدفتر"],
];

/** سجل نشاط المتجر: the store's admin actions or ledger reads, server-paged. */
export function Activity(props: { audit: StoreState["audit"] }) {
  const actions = useActions();
  const { audit } = props;
  return (
    <Panel
      id="store-audit-h"
      title="سجل نشاط المتجر"
      tail={
        <fieldset
          aria-label="نوع السجل"
          className="m-0 inline-flex min-w-0 gap-[3px] rounded-[var(--r-control)] border border-[var(--border-strong)] bg-ground p-[3px]"
        >
          {SOURCES.map(([source, label]) => (
            <button
              key={source}
              type="button"
              aria-pressed={audit.source === source}
              className="h-7 rounded-[5px] px-3 text-[var(--muted)] aria-pressed:bg-[#ffffff14] aria-pressed:text-ink"
              onClick={() => actions.setStoreAuditSource(source)}
            >
              {label}
            </button>
          ))}
        </fieldset>
      }
    >
      <StateBlock
        loading={audit.loading && !audit.rows.length}
        error={audit.error}
        empty={!audit.rows.length}
        emptyTitle="لا نشاط بعد"
        emptyText="تظهر هنا إجراءات الإدارة على هذا المتجر وقراءات دفتره."
        onRetry={() => actions.setStoreAuditSource(audit.source)}
      >
        <ol className="m-0 list-none p-0">
          {audit.rows.map((event) => (
            <li
              key={String(event.id)}
              className="flex items-start gap-3 border-rule border-b px-[18px] py-3 last:border-b-0"
            >
              <span className="flex min-w-0 flex-1 flex-col gap-0.5">
                <span className="text-ink">
                  {auditWhat(event)} · <span dir="ltr">{event.actor}</span>
                </span>
                {event.reason ? (
                  <span className="text-[13px] text-[var(--muted)]">السبب: {event.reason}</span>
                ) : null}
                {event.recordCounts ? (
                  <span className="text-[12.5px] text-faint">
                    {Object.entries(event.recordCounts)
                      .map(([name, count]) => `${name}: ${fmt(count)}`)
                      .join(" · ")}
                  </span>
                ) : null}
              </span>
              <span className="shrink-0 text-[13px] text-faint">
                <Ago at={event.createdAt} />
              </span>
            </li>
          ))}
        </ol>
      </StateBlock>
      <nav
        aria-label="صفحات سجل المتجر"
        className="flex items-center gap-3 border-rule border-t px-[18px] py-3"
      >
        <Button
          variant="outline"
          size="sm"
          className="h-[30px]"
          disabled={audit.cursors.length <= 1 || audit.loading}
          onClick={() => actions.pageStoreAudit("prev")}
        >
          السابق
        </Button>
        <span role="status" className="text-[13px] text-[var(--muted)]">
          صفحة {fmt(audit.cursors.length)}
        </span>
        <Button
          variant="outline"
          size="sm"
          className="h-[30px]"
          disabled={!audit.next || audit.loading}
          onClick={() => actions.pageStoreAudit("next")}
        >
          التالي
        </Button>
      </nav>
    </Panel>
  );
}
