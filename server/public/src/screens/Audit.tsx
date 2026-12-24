import { ChevronDown, ListFilter } from "lucide-react";
import { StateBlock } from "@/components/StateBlock";
import { Button } from "@/components/ui/button";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuRadioGroup,
  DropdownMenuRadioItem,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { cn } from "@/lib/utils";
import type { AuditEvent, AuditSource, StoreRow } from "../api";
import { dateTime, fmt } from "../format";
import type { Model } from "../model";
import { useActions, useModel } from "../react/controller-context";
import { usePageHead } from "../react/page-head";
import { Ago, auditWhat } from "./store/ActivityFeed";

/** The log's two sources, as the api keeps them; it has no source that merges both. */
const KINDS: Record<AuditSource, string> = {
  control: "تعديلات",
  access: "قراءات الدفتر",
};

// Below 620px of panel width a row becomes a few lines: action and time, then the store and reason.
const NARROW = {
  table: "@max-[620px]:block",
  head: "@max-[620px]:hidden",
  body: "@max-[620px]:block",
  row: "border-rule hover:bg-transparent @max-[620px]:grid @max-[620px]:grid-cols-[minmax(0,1fr)_auto] @max-[620px]:gap-x-3 @max-[620px]:gap-y-1 @max-[620px]:px-4 @max-[620px]:py-3.5",
  cell: "border-rule px-3.5 py-[11px] first:ps-[18px] last:pe-[18px] @max-[620px]:block @max-[620px]:border-0 @max-[620px]:p-0 @max-[620px]:first:ps-0 @max-[620px]:last:pe-0 @max-[620px]:whitespace-normal",
  id: "min-w-[140px] whitespace-normal @max-[620px]:col-start-1 @max-[620px]:min-w-0",
  lead: "text-faint @max-[620px]:col-start-2 @max-[620px]:row-start-1 @max-[620px]:text-left",
  detail:
    "whitespace-normal @max-[620px]:col-span-full @max-[620px]:text-[13px] @max-[620px]:text-[var(--muted)]",
};

const th = "h-auto px-3.5 py-2.5 font-normal text-[13px] text-faint first:ps-[18px] last:pe-[18px]";

/** The label a detail cell carries once the header row is hidden. */
const Label = (props: { children: string }) => (
  <span className="hidden text-faint @max-[620px]:inline">{props.children}: </span>
);

const Dash = () => <span className="text-grey">—</span>;

/** The api sends no totals: the first page's exact number, or a floor when more pages follow. */
function loadedCount(audit: Model["audit"]): string | null {
  if (audit.loading || audit.error || audit.cursors.length > 1) return null;
  return `${fmt(audit.rows.length)}${audit.next ? "+" : ""}`;
}

function Row(props: { event: AuditEvent; stores: StoreRow[] }) {
  const { event } = props;
  const store = props.stores.find((row) => row.id === event.storeId);
  return (
    <TableRow className={NARROW.row}>
      <TableCell className={cn(NARROW.cell, NARROW.lead)}>
        <Ago at={event.createdAt} />
      </TableCell>
      <TableCell className={cn(NARROW.cell, "@max-[620px]:hidden")}>
        <span dir="ltr">{event.actor}</span>
      </TableCell>
      <TableCell className={cn(NARROW.cell, NARROW.id)}>
        <span className="font-medium text-ink">{auditWhat(event)}</span>
        <span className="mt-0.5 block text-[12.5px] text-faint">{dateTime(event.createdAt)}</span>
        {event.recordCounts ? (
          <span className="block text-[12.5px] text-faint">
            {Object.entries(event.recordCounts)
              .map(([name, count]) => `${name}: ${fmt(count)}`)
              .join(" · ")}
          </span>
        ) : null}
      </TableCell>
      <TableCell className={cn(NARROW.cell, NARROW.detail)}>
        <Label>المتجر</Label>
        {event.storeId ? (
          <a href={`#/stores/${event.storeId}`} className="hover:underline">
            {store?.name ?? `متجر رقم ${event.storeId}`}
          </a>
        ) : (
          <Dash />
        )}
      </TableCell>
      <TableCell className={cn(NARROW.cell, NARROW.detail)}>
        <Label>السبب</Label>
        {event.reason || <Dash />}
      </TableCell>
    </TableRow>
  );
}

/** سجل الإدارة: every admin action or every ledger read, newest first, server-paged. */
export function Audit() {
  const { audit, stores } = useModel();
  const actions = useActions();
  usePageHead("سجل الإدارة");
  const count = loadedCount(audit);
  return (
    <>
      <p className="m-0 text-[var(--muted)]">كل تعديل وكل قراءة دفتر قام بها حساب إدارة أو دعم.</p>
      <div>
        <DropdownMenu>
          <DropdownMenuTrigger render={<Button variant="outline" className="h-8 gap-1.5" />}>
            <ListFilter aria-hidden strokeWidth={1.75} />
            النوع: {KINDS[audit.source]}
            {count ? <span className="text-faint">{count}</span> : null}
            <ChevronDown aria-hidden strokeWidth={1.75} />
          </DropdownMenuTrigger>
          <DropdownMenuContent align="start" sideOffset={6} dir="rtl" className="min-w-[210px]">
            <DropdownMenuRadioGroup
              value={audit.source}
              onValueChange={(source) => actions.setAuditSource(source as AuditSource)}
            >
              {Object.entries(KINDS).map(([source, label]) => (
                <DropdownMenuRadioItem
                  key={source}
                  value={source}
                  closeOnClick
                  className="h-[34px]"
                >
                  {label}
                </DropdownMenuRadioItem>
              ))}
            </DropdownMenuRadioGroup>
          </DropdownMenuContent>
        </DropdownMenu>
      </div>
      <section
        aria-label="سجل الإدارة"
        className="@container min-w-0 rounded-[var(--r-panel)] border bg-[#ffffff03]"
      >
        <StateBlock
          // Rows of the previous source must not stand under the new source's name.
          loading={audit.loading}
          error={audit.error}
          empty={!audit.rows.length}
          emptyTitle="لا نشاط بعد"
          emptyText="تظهر هنا تعديلات حسابات الإدارة وقراءات الدفتر."
          onRetry={() => actions.refresh()}
        >
          <Table className={NARROW.table}>
            <TableHeader className={NARROW.head}>
              <TableRow className="hover:bg-transparent">
                <TableHead className={th}>الوقت</TableHead>
                <TableHead className={th}>من</TableHead>
                <TableHead className={th}>الإجراء</TableHead>
                <TableHead className={th}>المتجر</TableHead>
                <TableHead className={th}>السبب</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody className={NARROW.body}>
              {audit.rows.map((event) => (
                <Row key={String(event.id)} event={event} stores={stores.rows} />
              ))}
            </TableBody>
          </Table>
        </StateBlock>
        <nav
          aria-label="صفحات سجل الإدارة"
          className="flex items-center gap-3 border-rule border-t px-[18px] py-3"
        >
          <Button
            variant="outline"
            size="sm"
            className="h-[30px]"
            disabled={audit.cursors.length <= 1 || audit.loading}
            onClick={() => actions.pageAudit("prev")}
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
            onClick={() => actions.pageAudit("next")}
          >
            التالي
          </Button>
        </nav>
      </section>
    </>
  );
}
