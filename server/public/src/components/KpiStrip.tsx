import type { ReactNode } from "react";
import { cn } from "@/lib/utils";
import { Pulse } from "./StateBlock";

export interface Kpi {
  label: string;
  value: ReactNode;
  hint: string;
  href: string;
  /** A status dot beside the label (The One Meaning Rule), only when the number asks for action. */
  dot?: "amber" | "red";
  loading: boolean;
}

/** One ruled strip of labelled numbers, each a link to its list. Four across, two on narrow sheets. */
export function KpiStrip(props: { label: string; items: Kpi[] }) {
  return (
    <section
      aria-label={props.label}
      className="grid grid-cols-4 overflow-hidden rounded-[var(--r-panel)] border bg-[#ffffff03] max-[1100px]:grid-cols-2"
    >
      {props.items.map((item, index) => (
        <a
          key={item.label}
          href={item.href}
          className={cn(
            "flex flex-col gap-1.5 border-s px-[18px] py-4 text-start transition-colors hover:bg-hover",
            index === 0 && "border-s-0",
            "max-[1100px]:nth-3:border-s-0 max-[1100px]:nth-[n+3]:border-t",
          )}
        >
          <span className="flex items-center gap-2 text-[13px] text-[var(--muted)]">
            {item.dot && !item.loading ? (
              <span
                aria-hidden
                className={cn("size-2 rounded-full", item.dot === "red" ? "bg-red" : "bg-amber")}
              />
            ) : null}
            {item.label}
          </span>
          <span
            aria-busy={item.loading || undefined}
            className="font-medium text-[26px] text-ink leading-[1.1] max-[760px]:text-[22px]"
          >
            {item.loading ? <Pulse className="h-[22px] w-14" /> : item.value}
          </span>
          <span className="text-faint text-xs">{item.hint}</span>
        </a>
      ))}
    </section>
  );
}
