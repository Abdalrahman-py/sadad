import { useEffect, useRef } from "react";

/** Each section's key, shown in the nav tooltips and the palette. */
export const KEY_HINTS = {
  "#/tasks": "G ثم T",
  "#/stores": "G ثم S",
  "#/create": "C",
  "#/audit": "G ثم A",
} as const;

export type SectionHref = keyof typeof KEY_HINTS;

const AFTER_G: Record<string, SectionHref> = { t: "#/tasks", s: "#/stores", a: "#/audit" };
const AFTER_G_MS = 1200;

// An open menu finds its items by typed letters, so it keeps them like a field does.
const TYPING =
  'input, textarea, select, [contenteditable]:not([contenteditable="false"]), [role="menu"], [role="listbox"]';

/** The Latin key pressed; an Arabic layout reports its own letters, so the key's place decides. */
function latinKey(event: KeyboardEvent): string {
  if (/^[\x20-\x7e]$/.test(event.key)) return event.key.toLowerCase();
  if (event.code === "Slash" && !event.shiftKey) return "/";
  return /^Key[A-Z]$/.test(event.code) ? event.code.slice(3).toLowerCase() : "";
}

/** The dashboard's one keydown listener: Ctrl/Cmd+K and /, G then T/S/A, and C. */
export function useShortcuts(options: {
  /** True while any dialog is open: every key belongs to it. */
  blocked: boolean;
  /** True while the page shows something that leaving it would lose: the letters do nothing. */
  stay: boolean;
  canCreate: boolean;
  openPalette: () => void;
}) {
  const latest = useRef(options);
  useEffect(() => {
    latest.current = options;
  });
  useEffect(() => {
    let pressedG = Number.NEGATIVE_INFINITY;
    const onKeyDown = (event: KeyboardEvent) => {
      const { blocked, stay, canCreate, openPalette } = latest.current;
      const key = latinKey(event);
      if ((event.ctrlKey || event.metaKey) && key === "k") {
        // Even when blocked: the browser would move the focus to its own search bar.
        event.preventDefault();
        if (!blocked) openPalette();
        return;
      }
      if (blocked || event.ctrlKey || event.metaKey || event.altKey) return;
      if (event.target instanceof Element && event.target.closest(TYPING)) return;
      const afterG = Date.now() - pressedG < AFTER_G_MS;
      pressedG = Number.NEGATIVE_INFINITY;
      if (key === "/") {
        event.preventDefault();
        openPalette();
      } else if (stay) {
        return;
      } else if (afterG) {
        if (AFTER_G[key]) window.location.hash = AFTER_G[key];
      } else if (key === "g") {
        pressedG = Date.now();
      } else if (key === "c" && canCreate) {
        window.location.hash = "#/create";
      }
    };
    document.addEventListener("keydown", onKeyDown);
    return () => document.removeEventListener("keydown", onKeyDown);
  }, []);
}
