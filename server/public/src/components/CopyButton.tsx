import { Check, Copy, X } from "lucide-react";
import { useEffect, useState } from "react";
import { cn } from "@/lib/utils";

/** Copies `text`; false when the browser refuses (no permission, no clipboard). */
export async function copyText(text: string): Promise<boolean> {
  try {
    await navigator.clipboard.writeText(text);
    return true;
  } catch {
    return false;
  }
}

/**
 * A small copy icon after a value. It shows on row hover and always on touch screens, and says
 * on itself whether the copy worked.
 */
export function CopyButton(props: { text: string; label: string; className?: string }) {
  const [state, setState] = useState<"idle" | "done" | "failed">("idle");
  useEffect(() => {
    if (state === "idle") return;
    const timer = setTimeout(() => setState("idle"), 2200);
    return () => clearTimeout(timer);
  }, [state]);
  const Icon = state === "done" ? Check : state === "failed" ? X : Copy;
  const label = state === "done" ? "نُسخ" : state === "failed" ? "تعذّر النسخ" : props.label;
  return (
    <button
      type="button"
      aria-label={label}
      title={label}
      onClick={(event) => {
        // The button sits in a clickable row; copying must not open the store.
        event.stopPropagation();
        void copyText(props.text).then((ok) => setState(ok ? "done" : "failed"));
      }}
      className={cn(
        "inline-grid size-5 shrink-0 cursor-pointer place-items-center rounded-[4px] text-faint opacity-0 transition-opacity",
        "hover:bg-[var(--active)] hover:text-ink focus-visible:opacity-100 focus-visible:outline-2 focus-visible:outline-ink",
        "group-hover:opacity-100 [@media(hover:none)]:opacity-100",
        state !== "idle" && "opacity-100",
        props.className,
      )}
    >
      <Icon aria-hidden className="size-[13px]" strokeWidth={1.75} />
    </button>
  );
}
