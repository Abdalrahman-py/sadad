import type { ReactNode } from "react";
import { type DotTone, StatusDot } from "@/components/StatusMark";
import type { AuditEvent, StoreDetail } from "../../api";
import { dateTime } from "../../format";
import { arabicCount } from "../../subscription";

/** Audit kinds in words; a ledger read has no kind. */
export const KIND_LABELS: Record<string, string> = {
  "store.updated": "تعديل المتجر",
  "store.subscription": "تعديل الاشتراك",
  "account.password-reset": "كلمة مرور مؤقتة",
  "account.deleted": "حذف الحساب",
  "account.archive": "أرشفة الحساب",
  "account.unarchive": "إعادة من الأرشيف",
  "account.end-sessions": "إنهاء الجلسات",
  "account.revoke-all": "إلغاء جميع الأجهزة",
  "installation.approved": "اعتماد هاتف",
  "installation.revoked": "إلغاء اعتماد هاتف",
  "installation.reactivated": "إعادة اعتماد هاتف",
  "recovery.approved": "اعتماد استرداد",
};

/** "منذ ساعتين", "أمس": how long ago, for a time whose exact value sits in the title. */
export function ago(at: number): string {
  const minutes = Math.max(1, Math.round((Date.now() - at) / 60_000));
  if (minutes < 60) return `منذ ${arabicCount(minutes, "دقيقة", "دقيقتين", "دقائق", "دقيقة")}`;
  const hours = Math.round(minutes / 60);
  if (hours < 24) return `منذ ${arabicCount(hours, "ساعة", "ساعتين", "ساعات", "ساعة")}`;
  const days = Math.round(hours / 24);
  return days === 1 ? "أمس" : `منذ ${arabicCount(days, "يوم", "يومين", "أيام", "يومًا")}`;
}

/** A relative time with the exact one on hover; a dash when there is none. */
export function Ago(props: { at: string | number | null }) {
  const at = props.at === null ? Number.NaN : new Date(props.at).getTime();
  if (Number.isNaN(at)) return <span className="text-grey">—</span>;
  return (
    <time dateTime={new Date(at).toISOString()} title={dateTime(at)}>
      {ago(at)}
    </time>
  );
}

/** The store page's bordered block with its 52px head, shared by every tab. */
export function Panel(props: {
  id: string;
  title: string;
  count?: ReactNode;
  tail?: ReactNode;
  danger?: boolean;
  className?: string;
  children: ReactNode;
}) {
  return (
    <section
      aria-labelledby={props.id}
      className={`@container min-w-0 rounded-[var(--r-panel)] border bg-[#ffffff03] ${props.danger ? "border-[#3a1d1d]" : ""} ${props.className ?? ""}`}
    >
      <div className="flex min-h-[52px] items-center gap-2.5 border-b px-[18px] py-3.5">
        <h2
          id={props.id}
          className={`m-0 font-bold text-base ${props.danger ? "text-[#ff8a8a]" : ""}`}
        >
          {props.title}
        </h2>
        {props.count ? (
          <span className="text-[13px] text-[var(--muted)]">{props.count}</span>
        ) : null}
        {props.tail ? <div className="ms-auto">{props.tail}</div> : null}
      </div>
      {props.children}
    </section>
  );
}

export interface FeedEvent {
  key: string;
  at: number;
  tone: DotTone;
  what: string;
  why?: string;
}

/** What an audit row did, in words; a ledger read has no kind. */
export const auditWhat = (event: AuditEvent) =>
  event.kind ? (KIND_LABELS[event.kind] ?? event.kind) : "قراءة مسجلة";

/** The store's admin actions and its device events, newest first. */
export function storeEvents(detail: StoreDetail, audit: AuditEvent[]): FeedEvent[] {
  const events: FeedEvent[] = audit.map((event) => ({
    key: `audit-${event.id}`,
    at: Date.parse(event.createdAt),
    tone: "grey",
    what: `${auditWhat(event)} بواسطة ${event.actor}`,
    why: event.reason || undefined,
  }));
  for (const device of detail.installations) {
    const name = device.label || "جهاز";
    events.push({
      key: `added-${device.installationId}`,
      at: Date.parse(device.createdAt),
      tone: device.status === "pending" ? "amber" : "green",
      what:
        device.status === "pending"
          ? `${name} يطلب الاعتماد`
          : `أُضيف ${name}${device.staffName ? ` (${device.staffName})` : ""}`,
    });
    if (device.status === "revoked" && device.revokedAt) {
      events.push({
        key: `revoked-${device.installationId}`,
        at: Date.parse(device.revokedAt),
        tone: "red",
        what: `أُلغي ${name}`,
        why: device.reason || undefined,
      });
    }
  }
  events.push({ key: "created", at: detail.store.createdAt, tone: "green", what: "أُنشئ الحساب" });
  return events.sort((a, b) => b.at - a.at);
}

export function ActivityFeed(props: { events: FeedEvent[] }) {
  if (!props.events.length) {
    return <div className="px-[18px] py-9 text-center font-medium text-ink">لا نشاط بعد</div>;
  }
  return (
    <ol className="m-0 list-none p-0">
      {props.events.map((event) => (
        <li
          key={event.key}
          className="flex items-start gap-3 border-rule border-b px-[18px] py-3 last:border-b-0"
        >
          <span className="pt-[7px]">
            <StatusDot tone={event.tone} />
          </span>
          <span className="flex min-w-0 flex-1 flex-col gap-0.5">
            <span data-what className="text-ink">
              {event.what}
            </span>
            {event.why ? (
              <span className="text-[13px] text-[var(--muted)]">السبب: {event.why}</span>
            ) : null}
          </span>
          <span className="shrink-0 text-[13px] text-faint">
            <Ago at={event.at} />
          </span>
        </li>
      ))}
    </ol>
  );
}
