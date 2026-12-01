import {
  ArrowDown,
  ArrowUp,
  ArrowUpLeft,
  CalendarPlus,
  Copy,
  Ellipsis,
  KeyRound,
  Plus,
} from "lucide-react";
import { type ReactNode, useMemo, useState } from "react";
import { CopyButton, copyText } from "@/components/CopyButton";
import { FilterMenu, type FilterOption } from "@/components/FilterMenu";
import { StateBlock } from "@/components/StateBlock";
import { StatusMark } from "@/components/StatusMark";
import { Button, buttonVariants } from "@/components/ui/button";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import { TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { cn } from "@/lib/utils";
import type { StoreRow } from "../api";
import type { Controller } from "../controller";
import { daysLeft, fmt, fullDay, money } from "../format";
import { canWrite, type StoreFilter } from "../model";
import { useActions, useModel } from "../react/controller-context";
import { usePageHead } from "../react/page-head";
import { arabicCount, matchesFilter, subscriptionState } from "../subscription";

const FILTERS: [StoreFilter, string, FilterOption<StoreFilter>["dot"]][] = [
  ["all", "الكل", "none"],
  ["active", "نشطة", "green"],
  ["soon", "تنتهي قريبًا", "amber"],
  ["over", "منتهية", "red"],
  ["suspended", "مجمّدة", "blue"],
  ["archived", "مؤرشفة", "grey"],
];

type SortKey = "days" | "devices" | "contacts" | "debts" | "owed";

/** The number a column sorts by; null (no data yet) always sorts last. */
const SORT_VALUE: Record<SortKey, (store: StoreRow) => number | null> = {
  // Permanent never ends, so it sorts after every timed store; archived and paused have no days.
  days: (store) =>
    store.archived || store.subscriptionMode === "paused"
      ? null
      : store.subscriptionMode === "permanent"
        ? Number.POSITIVE_INFINITY
        : store.subscriptionRemainingMs,
  devices: (store) => store.activeDevices,
  contacts: (store) =>
    store.summary.initialized
      ? (store.summary.activeContacts ?? store.summary.contacts ?? 0)
      : null,
  debts: (store) => (store.summary.initialized ? (store.summary.openDebts ?? 0) : null),
  owed: (store) => (store.summary.initialized ? (store.summary.receivableCents ?? 0) : null),
};

interface Sort {
  key: SortKey;
  dir: 1 | -1;
}

function sortRows(rows: StoreRow[], sort: Sort | null): StoreRow[] {
  if (!sort) return rows;
  const value = SORT_VALUE[sort.key];
  return [...rows].sort((a, b) => {
    const x = value(a);
    const y = value(b);
    if (x === null || y === null) return x === y ? 0 : x === null ? 1 : -1;
    // Three-way compare: Infinity - Infinity would be NaN.
    return (x < y ? -1 : x > y ? 1 : 0) * sort.dir;
  });
}

/** Opens the store page, then asks for a temporary password once its detail has loaded. */
function resetFromList(controller: Controller, id: number) {
  const target = `#/stores/${id}`;
  window.location.hash = target;
  const stop = controller.subscribe(() => {
    const store = controller.model.store;
    // The admin went elsewhere, or the store failed to load: drop the request.
    if (window.location.hash !== target || (store?.id === id && store.error)) {
      stop();
      return;
    }
    if (controller.model.screen === "store" && store?.id === id && store.detail && !store.loading) {
      stop();
      controller.resetPassword();
    }
  });
}

const open = (id: number) => {
  window.location.hash = `#/stores/${id}`;
};

// Below 900px of panel width a row becomes two lines (name and status, then the numbers) and
// the ⋯ menu hides: the row itself opens the store. Named container, so nested panels never match.
const NARROW = {
  table: "@max-[900px]/wide:block",
  head: "@max-[900px]/wide:hidden",
  body: "@max-[900px]/wide:block",
  row: "group cursor-pointer border-rule @max-[900px]/wide:grid @max-[900px]/wide:grid-cols-[minmax(0,1fr)_auto] @max-[900px]/wide:gap-x-3 @max-[900px]/wide:gap-y-1 @max-[900px]/wide:px-4 @max-[900px]/wide:py-3.5",
  cell: "border-rule px-3.5 py-[11px] first:ps-[18px] last:pe-[18px] @max-[900px]/wide:block @max-[900px]/wide:border-0 @max-[900px]/wide:p-0 @max-[900px]/wide:first:ps-0 @max-[900px]/wide:last:pe-0 @max-[900px]/wide:whitespace-normal",
  id: "min-w-[160px] whitespace-normal @max-[900px]/wide:col-start-1 @max-[900px]/wide:min-w-0",
  lead: "@max-[900px]/wide:col-start-2 @max-[900px]/wide:row-start-1 @max-[900px]/wide:text-left",
  num: "text-left @max-[900px]/wide:col-span-full @max-[900px]/wide:text-start @max-[900px]/wide:text-[13px] @max-[900px]/wide:text-[var(--muted)]",
  hide: "@max-[900px]/wide:hidden",
};

// The sheet header is sticky at 8px and 48px tall; the column titles stay in view under it.
const th =
  "sticky top-[56px] z-[2] h-auto bg-surface px-3.5 py-2.5 font-normal text-[13px] text-faint first:ps-[18px] last:pe-[18px]";

/** The label a number carries once the header row is hidden. */
const Label = (props: { children: string }) => (
  <span className="hidden text-faint @max-[900px]/wide:inline">{props.children}: </span>
);

const Dash = () => <span className="text-grey">—</span>;

function SortHead(props: {
  id: SortKey;
  sort: Sort | null;
  onSort: (key: SortKey) => void;
  hint?: string;
  children: string;
}) {
  const dir = props.sort?.key === props.id ? props.sort.dir : 0;
  const Arrow = dir > 0 ? ArrowUp : ArrowDown;
  return (
    <TableHead
      className={cn(th, "text-left")}
      aria-sort={dir > 0 ? "ascending" : dir < 0 ? "descending" : "none"}
    >
      <button
        type="button"
        onClick={() => props.onSort(props.id)}
        className="inline-flex cursor-pointer items-center gap-1 rounded-[3px] hover:text-ink focus-visible:outline-2 focus-visible:outline-ink focus-visible:outline-offset-2"
      >
        {props.children}
        {dir ? <Arrow aria-hidden className="size-[13px]" strokeWidth={1.75} /> : null}
      </button>
      {props.hint ? <span className="block text-[11.5px] text-grey">{props.hint}</span> : null}
    </TableHead>
  );
}

function DaysLeft(props: { store: StoreRow }) {
  const { store } = props;
  if (store.archived) return <Dash />;
  if (store.subscriptionMode === "permanent") return <span className="text-faint">دائم</span>;
  const state = subscriptionState(store);
  if (store.subscriptionMode === "paused") return <span className="text-faint">{state.label}</span>;
  if (state.tone === "danger") return <span className="text-red">{state.label}</span>;
  const days = daysLeft(state.leftMs);
  return <span className={state.tone === "warn" ? "text-amber" : undefined}>{fmt(days)}</span>;
}

function RowMenu(props: { store: StoreRow }) {
  const actions = useActions();
  const { store } = props;
  const item = "h-[34px] gap-2.5";
  return (
    <DropdownMenu>
      <DropdownMenuTrigger
        render={
          <Button
            variant="ghost"
            size="icon-sm"
            aria-label={`إجراءات ${store.name}`}
            className="size-[30px]"
          />
        }
      >
        <Ellipsis aria-hidden strokeWidth={1.75} />
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end" sideOffset={6} dir="rtl" className="min-w-[200px]">
        <DropdownMenuItem className={item} onClick={() => open(store.id)}>
          <ArrowUpLeft aria-hidden strokeWidth={1.75} />
          فتح المتجر
        </DropdownMenuItem>
        {/* quickExtend sends a timed subscription: on a permanent or paused store it would convert it. */}
        {store.subscriptionMode === "timed" && !store.archived ? (
          <DropdownMenuItem className={item} onClick={() => actions.quickExtend(store, 30)}>
            <CalendarPlus aria-hidden strokeWidth={1.75} />
            تمديد 30 يومًا
          </DropdownMenuItem>
        ) : null}
        <DropdownMenuItem className={item} onClick={() => resetFromList(actions, store.id)}>
          <KeyRound aria-hidden strokeWidth={1.75} />
          كلمة مرور مؤقتة
        </DropdownMenuItem>
        <DropdownMenuItem className={item} onClick={() => void copyText(store.username)}>
          <Copy aria-hidden strokeWidth={1.75} />
          نسخ اسم المستخدم
        </DropdownMenuItem>
      </DropdownMenuContent>
    </DropdownMenu>
  );
}

function Row(props: { store: StoreRow; write: boolean }) {
  const { store } = props;
  const summary = store.summary;
  const known = (value: number | null | undefined, show: (n: number) => ReactNode = fmt) =>
    summary.initialized ? show(value ?? 0) : <Dash />;
  return (
    <TableRow
      data-archived={store.archived || undefined}
      className={cn(NARROW.row, store.archived && "text-faint")}
      onClick={(event) => {
        // The name link navigates by itself (and opens new tabs on ctrl or cmd click).
        if (!(event.target as Element).closest("a")) open(store.id);
      }}
    >
      <TableCell className={cn(NARROW.cell, NARROW.id)}>
        <a
          href={`#/stores/${store.id}`}
          className={cn(
            "font-medium text-ink hover:underline",
            store.archived && "text-[var(--muted)] line-through decoration-grey",
          )}
        >
          {store.name}
        </a>
        <span className="mt-0.5 flex items-center gap-1 text-[12.5px] text-faint">
          <span dir="ltr">{store.username}</span>
          <CopyButton text={store.username} label={`نسخ اسم المستخدم ${store.username}`} />
        </span>
      </TableCell>
      <TableCell className={cn(NARROW.cell, NARROW.lead)}>
        <StatusMark store={store} />
      </TableCell>
      <TableCell className={cn(NARROW.cell, NARROW.num)}>
        <Label>الأيام المتبقية</Label>
        <DaysLeft store={store} />
      </TableCell>
      <TableCell className={cn(NARROW.cell, NARROW.hide)}>
        {store.archived || store.subscriptionMode !== "timed" ? (
          <Dash />
        ) : (
          fullDay(store.subscriptionExpiresAt)
        )}
      </TableCell>
      <TableCell className={cn(NARROW.cell, NARROW.num)}>
        <Label>الأجهزة</Label>
        {fmt(store.activeDevices)}{" "}
        <span className="text-faint">من {fmt(store.allowedDevices)}</span>
        {store.pendingDevices ? (
          <span className="ms-1.5 text-[13px] text-amber">+{fmt(store.pendingDevices)} ينتظر</span>
        ) : null}
      </TableCell>
      <TableCell className={cn(NARROW.cell, NARROW.num)}>
        <Label>الزبائن</Label>
        {known(summary.activeContacts ?? summary.contacts)}
      </TableCell>
      <TableCell className={cn(NARROW.cell, NARROW.num, NARROW.hide)}>
        {known(summary.openDebts)}
      </TableCell>
      <TableCell className={cn(NARROW.cell, NARROW.num)}>
        <Label>لنا عند الزبائن</Label>
        {known(summary.receivableCents, money)}
      </TableCell>
      {props.write ? (
        // The menu lives in a portal, but React events still bubble here: keep them off the row.
        <TableCell
          className={cn(NARROW.cell, NARROW.hide, "w-[1%] text-end")}
          onClick={(event) => event.stopPropagation()}
        >
          <RowMenu store={store} />
        </TableCell>
      ) : null}
    </TableRow>
  );
}

/** Every store: one status filter, sortable number columns and a quick menu per row. */
export function Stores() {
  const model = useModel();
  const actions = useActions();
  const write = canWrite(model);
  const [sort, setSort] = useState<Sort | null>(null);
  const action = useMemo(
    () =>
      write ? (
        <a href="#/create" className={buttonVariants({ size: "sm", className: "h-[30px]" })}>
          <Plus aria-hidden strokeWidth={1.75} />
          إنشاء متجر
        </a>
      ) : undefined,
    [write],
  );
  usePageHead("المتاجر", action);

  const page = model.stores;
  const options = FILTERS.map(([id, label, dot]) => ({
    id,
    label,
    dot,
    count: page.rows.filter((store) => matchesFilter(store, id)).length,
  }));
  const rows = sortRows(
    page.rows.filter((store) => matchesFilter(store, page.filter)),
    sort,
  );
  const onSort = (key: SortKey) =>
    setSort((now) => (now?.key === key ? { key, dir: now.dir === 1 ? -1 : 1 } : { key, dir: 1 }));
  const loading = page.loading && !page.rows.length;
  const none = !page.rows.length;

  return (
    <>
      <div className="flex flex-wrap items-center gap-2.5">
        <FilterMenu
          label="الحالة"
          value={page.filter}
          options={options}
          onChange={actions.setStoreFilter}
        />
        {loading || page.error ? null : (
          <span className="text-[13px] text-[var(--muted)]">
            {arabicCount(rows.length, "متجر واحد", "متجران", "متاجر", "متجرًا")}
          </span>
        )}
      </div>
      <section
        aria-label="المتاجر"
        className="@container/wide min-w-0 rounded-[var(--r-panel)] border bg-[#ffffff03]"
      >
        <StateBlock
          loading={loading}
          error={page.error}
          empty={!rows.length}
          emptyTitle={none ? "لا متاجر بعد" : "لا متاجر بهذه الحالة"}
          emptyText={none ? "أنشئ أول متجر وأرسل بياناته لصاحبه." : "اختر حالة أخرى من «الحالة»."}
          onRetry={() => actions.refresh()}
        >
          {/* No overflow wrapper (the shadcn Table has one): it would break the sticky header. */}
          <table className={cn("w-full caption-bottom text-sm", NARROW.table)}>
            <TableHeader className={NARROW.head}>
              <TableRow className="hover:bg-transparent">
                <TableHead className={th}>المتجر</TableHead>
                <TableHead className={th}>الحالة</TableHead>
                <SortHead id="days" sort={sort} onSort={onSort}>
                  الأيام المتبقية
                </SortHead>
                <TableHead className={th}>ينتهي في</TableHead>
                <SortHead id="devices" sort={sort} onSort={onSort} hint="معتمدة من الحد">
                  الأجهزة
                </SortHead>
                <SortHead id="contacts" sort={sort} onSort={onSort}>
                  الزبائن
                </SortHead>
                <SortHead id="debts" sort={sort} onSort={onSort}>
                  ديون مفتوحة
                </SortHead>
                <SortHead id="owed" sort={sort} onSort={onSort}>
                  لنا عند الزبائن
                </SortHead>
                {write ? (
                  <TableHead className={th}>
                    <span className="sr-only">إجراءات</span>
                  </TableHead>
                ) : null}
              </TableRow>
            </TableHeader>
            <TableBody className={NARROW.body}>
              {rows.map((store) => (
                <Row key={store.id} store={store} write={write} />
              ))}
            </TableBody>
          </table>
        </StateBlock>
      </section>
    </>
  );
}
