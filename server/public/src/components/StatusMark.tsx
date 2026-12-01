import { cn } from "@/lib/utils";
import type { Store } from "../api";
import { subscriptionState } from "../subscription";

/** The One Meaning Rule's colours (DESIGN.md); "none" is the outlined dot of «الكل». */
export type DotTone = "green" | "amber" | "red" | "blue" | "grey" | "none";

const DOT: Record<DotTone, string> = {
  green: "bg-green",
  amber: "bg-amber",
  red: "bg-red",
  blue: "bg-blue",
  grey: "bg-grey",
  none: "bg-transparent shadow-[inset_0_0_0_1px_var(--faint)]",
};

export function StatusDot(props: { tone: DotTone }) {
  return (
    <span
      aria-hidden
      data-tone={props.tone}
      className={cn("inline-block size-2 shrink-0 rounded-full", DOT[props.tone])}
    />
  );
}

/** A store's one status word and its colour: archived, frozen, ended, ending, then active. */
export function storeStatus(store: Store): { tone: DotTone; text: string } {
  if (store.archived) return { tone: "grey", text: "مؤرشف" };
  if (store.status !== "active") return { tone: "blue", text: "مجمّد" };
  if (store.subscriptionMode === "permanent") return { tone: "green", text: "نشط، دائم" };
  // A paused subscription is off, not frozen by an admin: grey.
  if (store.subscriptionMode === "paused") return { tone: "grey", text: "موقوف" };
  const tone = subscriptionState(store).tone;
  if (tone === "danger") return { tone: "red", text: "منتهي" };
  if (tone === "warn") return { tone: "amber", text: "ينتهي قريبًا" };
  return { tone: "green", text: "نشط" };
}

/** Dot plus word, never a colour alone. */
export function StatusMark(props: { store: Store }) {
  const status = storeStatus(props.store);
  return (
    <span className="inline-flex items-center gap-2 whitespace-nowrap">
      <StatusDot tone={status.tone} />
      {status.text}
    </span>
  );
}
