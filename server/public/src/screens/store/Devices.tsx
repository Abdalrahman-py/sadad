import { Check } from "lucide-react";
import { type DotTone, StatusDot } from "@/components/StatusMark";
import { Button } from "@/components/ui/button";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { cn } from "@/lib/utils";
import type { DetailInstallation, StoreDetail } from "../../api";
import { dateTime, fmt, fullDay } from "../../format";
import { useActions } from "../../react/controller-context";
import { Ago, Panel } from "./ActivityFeed";

const STATE: Record<DetailInstallation["status"], [DotTone, string]> = {
  active: ["green", "معتمد"],
  pending: ["amber", "ينتظر الاعتماد"],
  revoked: ["grey", "ملغى"],
};

// Below 620px of panel width a row becomes two lines, as on the tasks page.
const NARROW = {
  table: "@max-[620px]:block",
  head: "@max-[620px]:hidden",
  body: "@max-[620px]:block",
  row: "border-rule hover:bg-transparent @max-[620px]:grid @max-[620px]:grid-cols-[minmax(0,1fr)_auto] @max-[620px]:gap-x-3 @max-[620px]:gap-y-1 @max-[620px]:px-4 @max-[620px]:py-3.5",
  cell: "border-rule px-3.5 py-[11px] first:ps-[18px] last:pe-[18px] @max-[620px]:block @max-[620px]:border-0 @max-[620px]:p-0 @max-[620px]:whitespace-normal",
  detail: "@max-[620px]:col-span-full @max-[620px]:text-[13px] @max-[620px]:text-[var(--muted)]",
};

const th = "h-auto px-3.5 py-2.5 font-normal text-[13px] text-faint first:ps-[18px] last:pe-[18px]";

const Label = (props: { children: string }) => (
  <span className="hidden text-faint @max-[620px]:inline">{props.children}: </span>
);

function Actions(props: { device: DetailInstallation; storeId: number; locked: boolean }) {
  const actions = useActions();
  const { device, storeId, locked } = props;
  const id = device.installationId;
  if (device.status === "revoked") {
    return (
      <Button
        variant="outline"
        size="sm"
        className="h-[30px]"
        disabled={locked}
        onClick={() => actions.reactivateDevice(id, storeId)}
      >
        إعادة الاعتماد
      </Button>
    );
  }
  return (
    <span className="inline-flex gap-2">
      {device.status === "pending" ? (
        <Button
          size="sm"
          className="h-[30px] bg-green text-[#04140f] hover:bg-[#22bba3]"
          disabled={locked}
          onClick={() => actions.approveDevice(id, storeId)}
        >
          <Check aria-hidden strokeWidth={1.75} />
          اعتماد
        </Button>
      ) : null}
      <Button
        variant="outline"
        size="sm"
        className="h-[30px]"
        disabled={locked}
        onClick={() => actions.revokeDevice(id, storeId)}
      >
        {device.status === "pending" ? "رفض" : "إلغاء الاعتماد"}
      </Button>
    </span>
  );
}

export function Devices(props: { detail: StoreDetail; write: boolean }) {
  const store = props.detail.store;
  const devices = props.detail.installations;
  const active = devices.filter((device) => device.status === "active").length;
  return (
    <Panel
      id="devices-h"
      title="الأجهزة"
      count={`${fmt(active)} معتمدة من ${fmt(store.allowedDevices)} مسموحة`}
      tail={
        props.write ? (
          <a
            href={`#/stores/${store.id}/permissions`}
            className="text-[13px] text-ink underline decoration-[#62666d] underline-offset-3"
          >
            تغيير الحد
          </a>
        ) : null
      }
    >
      {devices.length ? (
        <Table className={NARROW.table}>
          <TableHeader className={NARROW.head}>
            <TableRow className="hover:bg-transparent">
              <TableHead className={th}>الجهاز</TableHead>
              <TableHead className={th}>الموظف</TableHead>
              <TableHead className={th}>الحالة</TableHead>
              <TableHead className={th}>أُضيف</TableHead>
              <TableHead className={th}>آخر اتصال</TableHead>
              {props.write ? <TableHead className={th} /> : null}
            </TableRow>
          </TableHeader>
          <TableBody className={NARROW.body}>
            {devices.map((device) => {
              const [tone, word] = STATE[device.status];
              const revoked = device.status === "revoked";
              return (
                <TableRow
                  key={device.installationId}
                  data-revoked={revoked || undefined}
                  className={cn(NARROW.row, revoked && "text-faint")}
                >
                  <TableCell className={cn(NARROW.cell, "min-w-[160px] whitespace-normal")}>
                    <span
                      className={cn(
                        "font-medium text-ink",
                        revoked && "text-[var(--muted)] line-through decoration-[#62666d]",
                      )}
                    >
                      {device.label || "جهاز"}
                    </span>
                    <span
                      dir="ltr"
                      className="mt-0.5 block break-all text-right text-[12px] text-faint"
                    >
                      {device.installationId}
                    </span>
                  </TableCell>
                  <TableCell className={cn(NARROW.cell, NARROW.detail)}>
                    <Label>الموظف</Label>
                    {device.staffName || <span className="text-grey">—</span>}
                  </TableCell>
                  <TableCell className={NARROW.cell}>
                    <span className="inline-flex items-center gap-2 whitespace-nowrap">
                      <StatusDot tone={tone} />
                      {word}
                    </span>
                  </TableCell>
                  <TableCell
                    className={cn(NARROW.cell, NARROW.detail)}
                    title={dateTime(device.createdAt)}
                  >
                    <Label>أُضيف</Label>
                    {fullDay(device.createdAt)}
                  </TableCell>
                  <TableCell className={cn(NARROW.cell, NARROW.detail)}>
                    <Label>آخر اتصال</Label>
                    <Ago at={device.lastSeenAt} />
                  </TableCell>
                  {props.write ? (
                    <TableCell
                      className={cn(
                        NARROW.cell,
                        "w-[1%] text-end @max-[620px]:col-span-full @max-[620px]:w-auto @max-[620px]:pt-2 @max-[620px]:text-start",
                      )}
                    >
                      <Actions device={device} storeId={store.id} locked={store.archived} />
                    </TableCell>
                  ) : null}
                </TableRow>
              );
            })}
          </TableBody>
        </Table>
      ) : (
        <div className="flex flex-col items-center gap-1.5 px-[18px] py-9 text-center text-[var(--muted)]">
          <b className="font-medium text-ink">لا أجهزة بعد</b>
          <span>يسجّل صاحب المتجر الدخول ويغيّر كلمة المرور المؤقتة، ثم يظهر طلب جهازه هنا.</span>
        </div>
      )}
    </Panel>
  );
}
