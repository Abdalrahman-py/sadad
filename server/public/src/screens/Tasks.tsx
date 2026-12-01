import { Check, Plus } from "lucide-react";
import { type ReactNode, useMemo } from "react";
import { ExtendButton } from "@/components/ExtendButton";
import { KpiStrip } from "@/components/KpiStrip";
import { StateBlock } from "@/components/StateBlock";
import { Button, buttonVariants } from "@/components/ui/button";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { VersionsPanel } from "@/components/VersionsPanel";
import { cn } from "@/lib/utils";
import type { PendingInstallation, StoreRow } from "../api";
import { dateTime, daysLeft, fmt, fullDay } from "../format";
import { canWrite } from "../model";
import { useActions, useModel } from "../react/controller-context";
import { usePageHead } from "../react/page-head";
import {
  arabicCount,
  byUrgency,
  matchesFilter,
  needsDecision,
  subscriptionState,
} from "../subscription";

// Below 620px of panel width a table row becomes two lines: name and time, then the details.
const NARROW = {
  table: "@max-[620px]:block",
  head: "@max-[620px]:hidden",
  body: "@max-[620px]:block",
  row: "hover:bg-transparent @max-[620px]:grid @max-[620px]:grid-cols-[minmax(0,1fr)_auto] @max-[620px]:gap-x-3 @max-[620px]:gap-y-1 @max-[620px]:px-4 @max-[620px]:py-3.5",
  cell: "border-rule px-3.5 py-[11px] first:ps-[18px] last:pe-[18px] @max-[620px]:block @max-[620px]:border-0 @max-[620px]:p-0 @max-[620px]:first:ps-0 @max-[620px]:last:pe-0 @max-[620px]:whitespace-normal",
  id: "min-w-[140px] whitespace-normal @max-[620px]:col-start-1 @max-[620px]:min-w-0",
  lead: "text-faint @max-[620px]:col-start-2 @max-[620px]:row-start-1 @max-[620px]:text-left",
  detail: "@max-[620px]:col-span-full @max-[620px]:text-[13px] @max-[620px]:text-[var(--muted)]",
  actions:
    "w-[1%] text-end @max-[620px]:col-span-full @max-[620px]:w-auto @max-[620px]:pt-2 @max-[620px]:text-start",
};

const th = "h-auto px-3.5 py-2.5 font-normal text-[13px] text-faint first:ps-[18px] last:pe-[18px]";

/** The label a detail cell carries once the header row is hidden. */
const Label = (props: { children: string }) => (
  <span className="hidden text-faint @max-[620px]:inline">{props.children}: </span>
);

function ago(at: number): string {
  const minutes = Math.max(1, Math.round((Date.now() - at) / 60_000));
  if (minutes < 60) return `منذ ${arabicCount(minutes, "دقيقة", "دقيقتين", "دقائق", "دقيقة")}`;
  const hours = Math.round(minutes / 60);
  if (hours < 24) return `منذ ${arabicCount(hours, "ساعة", "ساعتين", "ساعات", "ساعة")}`;
  const days = Math.round(hours / 24);
  return days === 1 ? "أمس" : `منذ ${arabicCount(days, "يوم", "يومين", "أيام", "يومًا")}`;
}

function Panel(props: {
  id: string;
  title: string;
  count: ReactNode;
  tail?: ReactNode;
  children: ReactNode;
}) {
  return (
    <section
      aria-labelledby={props.id}
      className="@container min-w-0 rounded-[var(--r-panel)] border bg-[#ffffff03]"
    >
      <div className="flex min-h-[52px] items-center gap-2.5 border-b px-[18px] py-3.5">
        <h2 id={props.id} className="m-0 font-bold text-base">
          {props.title}
        </h2>
        <span className="text-[13px] text-[var(--muted)]">{props.count}</span>
        {props.tail ? <div className="ms-auto">{props.tail}</div> : null}
      </div>
      {props.children}
    </section>
  );
}

function StoreCell(props: {
  store: StoreRow | undefined;
  name: string;
  storeId: number;
  tab: string;
}) {
  return (
    <TableCell className={cn(NARROW.cell, NARROW.id)}>
      <a
        href={`#/stores/${props.storeId}/${props.tab}`}
        className="font-medium text-ink hover:underline"
      >
        {props.name}
      </a>
      {props.store ? (
        <span dir="ltr" className="mt-0.5 block text-right text-[12.5px] text-faint">
          {props.store.username}
        </span>
      ) : null}
    </TableCell>
  );
}

function PendingTable(props: { rows: PendingInstallation[]; stores: StoreRow[]; write: boolean }) {
  const actions = useActions();
  return (
    <Table className={NARROW.table}>
      <TableHeader className={NARROW.head}>
        <TableRow className="hover:bg-transparent">
          <TableHead className={th}>المتجر</TableHead>
          <TableHead className={th}>الجهاز الجديد</TableHead>
          <TableHead className={th}>وقت الطلب</TableHead>
          <TableHead className={cn(th, "text-left")}>الأجهزة المعتمدة</TableHead>
          {props.write ? <TableHead className={th} /> : null}
        </TableRow>
      </TableHeader>
      <TableBody className={NARROW.body}>
        {props.rows.map((device) => {
          const store = props.stores.find((row) => row.id === device.storeId);
          const full = store ? store.activeDevices >= store.allowedDevices : false;
          return (
            <TableRow key={device.installationId} className={cn(NARROW.row, "border-rule")}>
              <StoreCell
                store={store}
                name={device.storeName}
                storeId={device.storeId}
                tab="devices"
              />
              <TableCell className={cn(NARROW.cell, NARROW.detail)}>
                <Label>الجهاز</Label>
                {device.label}
                <span className="mt-0.5 block text-[12.5px] text-faint">
                  {device.staffName ? `الموظف: ${device.staffName}` : "بلا اسم موظف"}
                </span>
              </TableCell>
              <TableCell
                className={cn(NARROW.cell, NARROW.lead)}
                title={dateTime(device.createdAt)}
              >
                {ago(Date.parse(device.createdAt))}
              </TableCell>
              <TableCell
                className={cn(NARROW.cell, NARROW.detail, "text-left @max-[620px]:text-start")}
              >
                <Label>الأجهزة المعتمدة</Label>
                {store ? (
                  <>
                    {fmt(store.activeDevices)}{" "}
                    <span className="text-faint">من {fmt(store.allowedDevices)}</span>
                    {full ? (
                      <span className="ms-1.5 text-[13px] text-amber">الحد ممتلئ</span>
                    ) : null}
                  </>
                ) : (
                  <span className="text-grey">—</span>
                )}
              </TableCell>
              {props.write ? (
                <TableCell className={cn(NARROW.cell, NARROW.actions)}>
                  <span className="inline-flex gap-2 @max-[620px]:flex @max-[620px]:w-full @max-[620px]:*:h-10 @max-[620px]:*:flex-1">
                    {full && store ? (
                      <Button
                        size="sm"
                        className="h-[30px] bg-green text-[#04140f] hover:bg-[#22bba3]"
                        onClick={() => actions.raiseLimitAndApprove(device, store)}
                      >
                        رفع الحد إلى {fmt(store.allowedDevices + 1)} واعتماد
                      </Button>
                    ) : (
                      <Button
                        size="sm"
                        className="h-[30px] bg-green text-[#04140f] hover:bg-[#22bba3]"
                        onClick={() => actions.quickApprove(device)}
                      >
                        <Check aria-hidden strokeWidth={1.75} />
                        اعتماد
                      </Button>
                    )}
                    <Button
                      variant="outline"
                      size="sm"
                      className="h-[30px]"
                      onClick={() => actions.quickReject(device)}
                    >
                      رفض
                    </Button>
                  </span>
                </TableCell>
              ) : null}
            </TableRow>
          );
        })}
      </TableBody>
    </Table>
  );
}

function EndingTable(props: { rows: StoreRow[]; write: boolean }) {
  const actions = useActions();
  return (
    <Table className={NARROW.table}>
      <TableHeader className={NARROW.head}>
        <TableRow className="hover:bg-transparent">
          <TableHead className={th}>المتجر</TableHead>
          <TableHead className={th}>ينتهي في</TableHead>
          <TableHead className={cn(th, "text-left")}>الأيام المتبقية</TableHead>
          {props.write ? <TableHead className={th} /> : null}
        </TableRow>
      </TableHeader>
      <TableBody className={NARROW.body}>
        {props.rows.map((store) => {
          const state = subscriptionState(store);
          const ended = state.tone === "danger";
          return (
            <TableRow key={store.id} className={cn(NARROW.row, "border-rule")}>
              <StoreCell store={store} name={store.name} storeId={store.id} tab="subscription" />
              <TableCell className={cn(NARROW.cell, NARROW.detail)}>
                <Label>ينتهي في</Label>
                {fullDay(store.subscriptionExpiresAt)}
              </TableCell>
              <TableCell
                className={cn(NARROW.cell, NARROW.detail, "text-left @max-[620px]:text-start")}
              >
                <Label>الأيام المتبقية</Label>
                {ended ? (
                  <span className="text-red">{state.label}</span>
                ) : (
                  <span className="text-amber">{fmt(daysLeft(state.leftMs))}</span>
                )}
              </TableCell>
              {props.write ? (
                <TableCell className={cn(NARROW.cell, NARROW.actions)}>
                  <ExtendButton
                    store={store}
                    onExtend={(days) => actions.quickExtend(store, days)}
                  />
                </TableCell>
              ) : null}
            </TableRow>
          );
        })}
      </TableBody>
    </Table>
  );
}

/** The landing page: what waits for the admin now, and the latest app builds. */
export function Tasks() {
  const model = useModel();
  const actions = useActions();
  const write = canWrite(model);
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
  usePageHead("المهام", action);

  const { pending, stores } = model;
  // A reload after an action keeps the rows on screen; the skeleton is for the first load only.
  const pendingLoading = pending.loading && !pending.rows.length;
  const storesLoading = stores.loading && !stores.rows.length;
  // A failed load shows a dash, never a zero that reads as "nothing waits".
  const pendingKnown = !pendingLoading && !pending.error;
  const storesKnown = !storesLoading && !stores.error;
  const known = (ok: boolean, value: number) => (ok ? fmt(value) : "—");
  const ending = stores.rows.filter(needsDecision).sort(byUrgency);
  const count = (filter: "soon" | "over" | "active" | "all") =>
    stores.rows.filter((row) => matchesFilter(row, filter)).length;
  const waiting = pending.rows.length;
  const oldest = Math.min(...pending.rows.map((row) => Date.parse(row.createdAt)));
  const retry = () => actions.refresh();

  return (
    <>
      {pendingLoading || pending.error ? null : (
        <p className="m-0 text-[var(--muted)]">
          {waiting
            ? `${arabicCount(waiting, "جهاز واحد", "جهازان", "أجهزة", "جهازًا")} ${
                waiting === 1 ? "ينتظر" : waiting === 2 ? "ينتظران" : "تنتظر"
              } اعتمادك، أقدمها ${ago(oldest)}.`
            : "لا شيء ينتظرك الآن."}
        </p>
      )}
      <KpiStrip
        label="أرقام اليوم"
        items={[
          {
            label: "أجهزة تنتظر الاعتماد",
            value: known(pendingKnown, waiting),
            hint: "طلبات من هواتف جديدة",
            href: "#/tasks",
            dot: pendingKnown && waiting ? "amber" : undefined,
            loading: pendingLoading,
          },
          {
            label: "تنتهي خلال 7 أيام",
            value: known(storesKnown, count("soon")),
            hint: "اشتراكات تحتاج تمديدًا",
            href: "#/stores",
            dot: storesKnown && count("soon") ? "amber" : undefined,
            loading: storesLoading,
          },
          {
            label: "اشتراكات منتهية",
            value: known(storesKnown, count("over")),
            hint: "التطبيق متوقف عندهم",
            href: "#/stores",
            dot: storesKnown && count("over") ? "red" : undefined,
            loading: storesLoading,
          },
          {
            label: "متاجر نشطة",
            value: storesKnown ? (
              <>
                {fmt(count("active"))}
                <small className="ms-1 font-normal text-faint text-sm">
                  من {fmt(count("all"))}
                </small>
              </>
            ) : (
              "—"
            ),
            hint: "غير المؤرشفة",
            href: "#/stores",
            loading: storesLoading,
          },
        ]}
      />
      <div className="grid grid-cols-[minmax(0,1fr)_300px] items-start gap-[var(--gap)] max-[1000px]:grid-cols-1">
        <div className="flex min-w-0 flex-col gap-[var(--gap)]">
          <Panel
            id="pending-h"
            title="أجهزة تنتظر الاعتماد"
            count={pendingKnown ? fmt(waiting) : ""}
          >
            <StateBlock
              loading={pendingLoading}
              error={pending.error}
              empty={!waiting}
              emptyTitle="لا أجهزة تنتظر"
              emptyText="كل طلبات الأجهزة الجديدة تظهر هنا لتعتمدها أو ترفضها."
              onRetry={retry}
            >
              <PendingTable rows={pending.rows} stores={stores.rows} write={write} />
            </StateBlock>
          </Panel>
          <Panel
            id="ending-h"
            title="اشتراكات تنتهي أو انتهت"
            count={storesKnown ? fmt(ending.length) : ""}
            tail={
              <a
                href="#/stores"
                className="text-[13px] text-ink underline decoration-[#62666d] underline-offset-3"
              >
                كل المتاجر
              </a>
            }
          >
            <StateBlock
              loading={storesLoading}
              error={stores.error}
              empty={!ending.length}
              emptyTitle="لا اشتراكات تنتهي هذا الأسبوع"
              emptyText="المتاجر التي ينتهي اشتراكها خلال 7 أيام أو انتهى تظهر هنا."
              onRetry={retry}
            >
              <EndingTable rows={ending} write={write} />
            </StateBlock>
          </Panel>
        </div>
        <div className="flex min-w-0 flex-col gap-[var(--gap)]">
          <VersionsPanel />
        </div>
      </div>
    </>
  );
}
