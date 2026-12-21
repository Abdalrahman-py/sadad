import { Lock } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { Textarea } from "@/components/ui/textarea";
import type { LedgerKind, StoreDetail } from "../../api";
import { dateTime, fmt, money } from "../../format";
import type { LedgerState } from "../../model";
import { useActions } from "../../react/controller-context";
import { Panel } from "./ActivityFeed";

type Row = Record<string, unknown>;
const text = (row: Row, key: string) => {
  const value = row[key];
  return value === null || value === undefined ? "" : String(value);
};
const cents = (row: Row, key: string) => money(Number(row[key] ?? 0));
const direction = (row: Row) =>
  row.direction === "receivable" ? "للمتجر" : row.direction === "payable" ? "على المتجر" : "—";

export const LEDGER_KINDS: Record<LedgerKind, string> = {
  contacts: "جهات الاتصال",
  debts: "الديون",
  payments: "الدفعات",
  events: "سجل الحركات",
};

/** Header and cells per kind; the CSV export uses the same columns. */
export const LEDGER_COLUMNS: Record<LedgerKind, [string, (row: Row) => string][]> = {
  contacts: [
    ["الشخص", (r) => text(r, "name")],
    ["الهاتف", (r) => text(r, "phone")],
    ["الحالة", (r) => (r.archived ? "مؤرشف" : "نشط")],
    ["مستحق للمتجر", (r) => cents(r, "receivableCents")],
    ["مستحق على المتجر", (r) => cents(r, "payableCents")],
    ["ملاحظة", (r) => text(r, "note")],
  ],
  debts: [
    ["الشخص", (r) => text(r, "contactName")],
    ["الاتجاه", direction],
    ["المبلغ الحالي", (r) => cents(r, "amountCents")],
    ["المدفوع", (r) => cents(r, "paidCents")],
    ["المتبقي", (r) => cents(r, "remainingCents")],
    ["الاستحقاق", (r) => text(r, "dueDate") || "—"],
    ["التاريخ", (r) => dateTime(text(r, "createdAt"))],
    ["البيان", (r) => text(r, "note")],
  ],
  payments: [
    ["الشخص", (r) => text(r, "contactName")],
    ["الاتجاه", direction],
    ["المبلغ", (r) => cents(r, "amountCents")],
    ["الطريقة", (r) => text(r, "method")],
    ["الحالة", (r) => (r.reversed ? "معكوسة" : "سارية")],
    ["التاريخ", (r) => dateTime(text(r, "createdAt"))],
    ["البيان", (r) => text(r, "note")],
  ],
  events: [
    ["التسلسل", (r) => text(r, "sequence")],
    ["النوع", (r) => text(r, "kind")],
    ["الجهاز", (r) => text(r, "installationId").slice(0, 8)],
    ["الجيل", (r) => text(r, "generation")],
    ["التاريخ", (r) => dateTime(text(r, "createdAt"))],
    ["رقم العملية", (r) => text(r, "operationId")],
  ],
};

const seg =
  "inline-flex flex-wrap gap-[3px] rounded-[var(--r-control)] border border-[var(--border-strong)] bg-ground p-[3px]";
const segButton =
  "h-7 rounded-[5px] px-3 text-[var(--muted)] aria-pressed:bg-[#ffffff14] aria-pressed:text-ink";

function ReasonGate() {
  const actions = useActions();
  const [reason, setReason] = useState("");
  const ready = reason.trim().length >= 4;
  return (
    <Panel id="ledger-gate-h" title="دفتر المتجر خاص بصاحبه">
      <div className="flex flex-col gap-3 px-[18px] py-4">
        <p className="m-0 flex items-start gap-2 text-[var(--muted)]">
          <Lock aria-hidden className="mt-0.5 size-4 shrink-0 text-green" strokeWidth={1.75} />
          <span>
            كل قراءة تُسجَّل باسمك مع السبب في «سجل النشاط» تحت «قراءات الدفتر». التصحيحات المالية
            يجريها صاحب المتجر من الهاتف.
          </span>
        </p>
        <form
          className="flex flex-col gap-3"
          onSubmit={(event) => {
            event.preventDefault();
            actions.openLedger(reason);
          }}
        >
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="ledger-reason">سبب القراءة</Label>
            <Textarea
              id="ledger-reason"
              name="reason"
              rows={2}
              maxLength={2000}
              required
              placeholder="مثال: شكوى من صاحب المتجر حول رصيد زبون"
              value={reason}
              onChange={(event) => setReason(event.currentTarget.value)}
            />
          </div>
          <div>
            <Button type="submit" size="sm" className="h-8" disabled={!ready}>
              عرض الدفتر وتسجيل القراءة
            </Button>
          </div>
        </form>
      </div>
    </Panel>
  );
}

function LedgerTable(props: { kind: LedgerKind; rows: Row[] }) {
  const columns = LEDGER_COLUMNS[props.kind];
  return (
    <div className="overflow-x-auto">
      <Table>
        <TableHeader>
          <TableRow className="hover:bg-transparent">
            {columns.map(([label]) => (
              <TableHead key={label} scope="col" className="text-faint">
                {label}
              </TableHead>
            ))}
          </TableRow>
        </TableHeader>
        <TableBody>
          {props.rows.length ? (
            props.rows.map((row, index) => (
              <TableRow key={String(row.id ?? row.sequence ?? index)}>
                {columns.map(([label, cell]) => (
                  <TableCell key={label}>{cell(row)}</TableCell>
                ))}
              </TableRow>
            ))
          ) : (
            <TableRow>
              <TableCell colSpan={columns.length} className="py-6 text-center text-faint">
                لا توجد سجلات مطابقة
              </TableCell>
            </TableRow>
          )}
        </TableBody>
      </Table>
    </div>
  );
}

function Metric(props: { label: string; value: string }) {
  return (
    <div className="flex flex-col gap-1.5 rounded-[var(--r-panel)] border bg-[#ffffff03] px-[18px] py-4">
      <span className="text-[13px] text-[var(--muted)]">{props.label}</span>
      <b className="font-medium text-[22px] text-ink leading-[1.1]">{props.value}</b>
    </div>
  );
}

/** قراءة الدفتر: asks for a reason first, then the audited tables and CSV. */
export function Ledger(props: { detail: StoreDetail; state: LedgerState | null }) {
  const actions = useActions();
  const { detail, state } = props;
  const [query, setQuery] = useState(props.state?.q ?? "");
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null);
  useEffect(
    () => () => {
      if (timer.current) clearTimeout(timer.current);
    },
    [],
  );
  if (!detail.ledgerInitialized) {
    return (
      <Panel id="ledger-h" title="دفتر المتجر">
        <p className="m-0 px-[18px] py-5 text-[var(--muted)]">
          لم يُهيأ الدفتر بعد؛ يبدأ بعد تسجيل جهاز واعتماده.
        </p>
      </Panel>
    );
  }
  if (!state) return <ReasonGate />;
  const page = state.page;
  const kinds = Object.keys(LEDGER_KINDS) as LedgerKind[];
  return (
    <Panel id="ledger-h" title="دفتر المتجر">
      <div className="flex flex-col gap-4 px-[18px] py-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <span className="text-[13px] text-[var(--muted)]">
            سُجّلت القراءة · السبب: {state.reason}
          </span>
          <Button
            variant="outline"
            size="sm"
            className="h-[30px]"
            disabled={state.loading}
            onClick={actions.downloadLedger}
          >
            تنزيل CSV
          </Button>
        </div>
        <div className="flex flex-wrap items-center gap-3">
          <fieldset aria-label="أقسام الدفتر" className={seg}>
            {kinds.map((kind) => (
              <button
                key={kind}
                type="button"
                aria-pressed={state.kind === kind}
                className={segButton}
                onClick={() => {
                  if (timer.current) clearTimeout(timer.current);
                  setQuery("");
                  actions.setLedgerKind(kind);
                }}
              >
                {LEDGER_KINDS[kind]}
              </button>
            ))}
          </fieldset>
          <Input
            type="search"
            aria-label="بحث في الدفتر"
            placeholder="بحث في الدفتر"
            maxLength={120}
            value={query}
            onChange={(event) => {
              const value = event.currentTarget.value;
              setQuery(value);
              if (timer.current) clearTimeout(timer.current);
              const q = value.trim();
              // Every read writes an audit row: wait for a pause, like the old search box did.
              timer.current = setTimeout(() => actions.searchLedger(q), 300);
            }}
            className="max-w-[280px] flex-1"
          />
        </div>
        {state.error ? (
          <p role="alert" className="m-0 text-red text-sm">
            {state.error}
          </p>
        ) : state.loading ? (
          <p role="status" className="m-0 text-[var(--muted)]">
            جارٍ التحميل…
          </p>
        ) : null}
        {page && page.kind === state.kind ? (
          <>
            <div className="grid grid-cols-3 gap-[var(--gap)] max-[760px]:grid-cols-1">
              <Metric label="مستحق للمتجر" value={money(page.totals.receivableCents)} />
              <Metric label="مستحق على المتجر" value={money(page.totals.payableCents)} />
              <Metric label="صافي الرصيد" value={money(page.totals.netCents)} />
            </div>
            <p className="m-0 text-[12.5px] text-faint">آخر حركة رقم {fmt(page.latestSequence)}</p>
            <LedgerTable kind={page.kind} rows={page.rows} />
            <nav
              aria-label="صفحات الدفتر"
              className="flex items-center gap-3 border-rule border-t pt-3"
            >
              <Button
                variant="outline"
                size="sm"
                className="h-[30px]"
                disabled={state.cursors.length <= 1 || state.loading}
                onClick={() => actions.pageLedger("prev")}
              >
                السابق
              </Button>
              <span role="status" className="text-[13px] text-[var(--muted)]">
                صفحة {fmt(state.cursors.length)}
              </span>
              <Button
                variant="outline"
                size="sm"
                className="h-[30px]"
                disabled={!state.next || state.loading}
                onClick={() => actions.pageLedger("next")}
              >
                التالي
              </Button>
            </nav>
          </>
        ) : state.loading ? null : (
          <p className="m-0 py-6 text-center text-faint">لا سجلات بعد</p>
        )}
      </div>
    </Panel>
  );
}
