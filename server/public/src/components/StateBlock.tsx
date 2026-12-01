import { RefreshCw } from "lucide-react";
import type { ReactNode } from "react";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { cn } from "@/lib/utils";

/** One grey bar; the pulse stops under prefers-reduced-motion. */
export function Pulse(props: { className?: string }) {
  return (
    <Skeleton
      className={cn("h-2.5 rounded-[4px] bg-[#1d1e21] motion-reduce:animate-none", props.className)}
    />
  );
}

/**
 * Any data block's three stand-ins: skeleton rows while it loads, one line and retry when it
 * failed, a title and one line saying what will appear when it is empty. Otherwise the children.
 */
export function StateBlock(props: {
  loading: boolean;
  error: string;
  empty: boolean;
  emptyTitle: string;
  emptyText: string;
  onRetry: () => void;
  /** Extra after the error line, for example a link to the source. */
  failedNote?: ReactNode;
  rows?: number;
  children?: ReactNode;
}) {
  if (props.loading) {
    return (
      <div role="status" aria-busy="true" aria-label="جارٍ التحميل" className="px-[18px] py-2">
        {[...Array(props.rows ?? 3).keys()].map((row) => (
          <div
            key={row}
            className="flex h-[52px] items-center gap-6 border-rule border-b last:border-b-0"
          >
            <Pulse className="w-[30%]" />
            <Pulse className="w-[20%]" />
            <Pulse className="ms-auto w-[12%]" />
          </div>
        ))}
      </div>
    );
  }
  if (props.error) {
    return (
      <div
        role="alert"
        className="flex flex-col items-center gap-1.5 px-[18px] py-9 text-center text-[var(--muted)]"
      >
        <b className="font-medium text-ink">تعذّر تحميل البيانات</b>
        <span>تحقّق من الاتصال ثم أعد المحاولة.</span>
        {props.failedNote}
        <Button variant="outline" size="sm" className="mt-1.5 h-[30px]" onClick={props.onRetry}>
          <RefreshCw aria-hidden strokeWidth={1.75} />
          إعادة المحاولة
        </Button>
      </div>
    );
  }
  if (props.empty) {
    return (
      <div className="flex flex-col items-center gap-1.5 px-[18px] py-9 text-center text-[var(--muted)]">
        <b className="font-medium text-ink">{props.emptyTitle}</b>
        <span>{props.emptyText}</span>
      </div>
    );
  }
  return props.children;
}
