import { Dialog as DialogPrimitive } from "@base-ui/react/dialog";
import { Command as CommandPrimitive } from "cmdk";
import {
  CircleAlert,
  Clock,
  ListChecks,
  type LucideIcon,
  Plus,
  ScrollText,
  Search,
  Store,
} from "lucide-react";
import { type ReactNode, useState } from "react";
import {
  Command,
  CommandEmpty,
  CommandGroup,
  CommandItem,
  CommandList,
  CommandShortcut,
} from "@/components/ui/command";
import { Dialog, DialogOverlay, DialogPortal, DialogTitle } from "@/components/ui/dialog";
import { cn } from "@/lib/utils";
import { canWrite, type StoreFilter } from "../model";
import { useActions, useModel } from "../react/controller-context";
import { KEY_HINTS, type SectionHref } from "../react/shortcuts";
import { StatusMark } from "./StatusMark";

interface Page {
  label: string;
  icon: LucideIcon;
  href: SectionHref;
  /** Opens the store list on this status. */
  filter?: StoreFilter;
}

const PAGES: Page[] = [
  { label: "المهام", icon: ListChecks, href: "#/tasks" },
  { label: "المتاجر", icon: Store, href: "#/stores" },
  { label: "إنشاء متجر", icon: Plus, href: "#/create" },
  { label: "سجل الإدارة", icon: ScrollText, href: "#/audit" },
  { label: "المتاجر التي تنتهي قريبًا", icon: Clock, href: "#/stores", filter: "soon" },
  { label: "المتاجر المنتهية", icon: CircleAlert, href: "#/stores", filter: "over" },
];

const MAX_STORES = 6;

export const Kbd = (props: { className?: string; children: ReactNode }) => (
  <kbd
    className={cn(
      "inline-block h-[18px] min-w-[18px] whitespace-nowrap rounded-[4px] border border-border-strong px-[5px] text-center font-medium font-sans text-[11px] text-faint leading-4",
      props.className,
    )}
  >
    {props.children}
  </kbd>
);

/** Ctrl/Cmd+K: finds a loaded store or a page and opens it. */
export function CommandPalette(props: { open: boolean; onOpenChange: (open: boolean) => void }) {
  return (
    <Dialog open={props.open} onOpenChange={props.onOpenChange}>
      <DialogPortal>
        <DialogOverlay className="bg-black/60 supports-backdrop-filter:backdrop-blur-none" />
        <DialogPrimitive.Popup
          data-slot="dialog-content"
          className="fixed start-1/2 top-[12vh] z-50 w-[min(600px,calc(100vw-32px))] -translate-x-1/2 overflow-hidden rounded-[var(--r-palette)] border border-border-strong bg-raised text-ink shadow-[0_24px_64px_#000000b3] outline-none duration-100 data-closed:animate-out data-open:animate-in data-closed:fade-out-0 data-open:fade-in-0 rtl:translate-x-1/2"
        >
          <DialogTitle className="sr-only">بحث وأوامر</DialogTitle>
          <PaletteBody close={() => props.onOpenChange(false)} />
        </DialogPrimitive.Popup>
      </DialogPortal>
    </Dialog>
  );
}

// Mounted only while the palette is open, so every opening starts with an empty search.
function PaletteBody(props: { close: () => void }) {
  const model = useModel();
  const actions = useActions();
  const [query, setQuery] = useState("");
  const q = query.trim().toLowerCase();
  const stores = q
    ? model.stores.rows
        .filter(
          (store) =>
            store.name.toLowerCase().includes(q) || store.username.toLowerCase().includes(q),
        )
        .slice(0, MAX_STORES)
    : [];
  const pages = PAGES.filter(
    (page) => page.label.includes(q) && (page.href !== "#/create" || canWrite(model)),
  );
  // A store missing from a partial list may still exist.
  const empty = model.stores.loading
    ? ["المتاجر قيد التحميل", "انتظر قليلًا ثم ابحث مرة أخرى."]
    : model.stores.complete
      ? ["لا نتائج", "جرّب اسم متجر أو اسم المستخدم."]
      : ["لم تُحمَّل كل المتاجر", "قد يكون المتجر موجودًا. حدّث الصفحة ثم ابحث مرة أخرى."];
  const go = (href: string) => {
    window.location.hash = href;
    props.close();
  };
  const item =
    "h-10 gap-2.5 rounded-[6px]! px-2.5 text-[var(--muted)] data-selected:bg-accent data-selected:text-ink [&>svg]:text-faint [&>svg:last-child]:hidden";
  return (
    // vimBindings would take Ctrl+K as "previous item".
    <Command
      label="بحث وأوامر"
      shouldFilter={false}
      loop
      vimBindings={false}
      className="h-auto rounded-none! bg-transparent p-0"
    >
      <div className="flex h-[52px] items-center gap-2.5 border-b px-4">
        <Search aria-hidden className="size-4 shrink-0 text-faint" strokeWidth={1.75} />
        <CommandPrimitive.Input
          value={query}
          onValueChange={setQuery}
          placeholder="ابحث عن متجر أو اكتب أمرًا"
          className="h-full min-w-0 flex-1 bg-transparent text-[15px] text-ink outline-none placeholder:text-faint"
        />
        <Kbd>Esc</Kbd>
      </div>
      <CommandList label="النتائج" className="max-h-[360px] p-1.5">
        <CommandEmpty className="flex flex-col gap-1.5 py-9 text-[var(--muted)]">
          <b className="font-medium text-ink">{empty[0]}</b>
          <span>{empty[1]}</span>
        </CommandEmpty>
        {stores.length ? (
          <CommandGroup heading="المتاجر" className="p-0">
            {stores.map((store) => (
              <CommandItem
                key={store.id}
                value={`store-${store.id}`}
                onSelect={() => go(`#/stores/${store.id}`)}
                className={item}
              >
                <Store aria-hidden strokeWidth={1.75} />
                <span className="truncate">{store.name}</span>
                <span dir="ltr" className="truncate text-[12.5px] text-faint">
                  {store.username}
                </span>
                <span className="ms-auto text-[13px]">
                  <StatusMark store={store} />
                </span>
              </CommandItem>
            ))}
          </CommandGroup>
        ) : null}
        {pages.length ? (
          <CommandGroup heading="انتقال" className="p-0">
            {pages.map((page) => (
              <CommandItem
                key={page.label}
                value={page.label}
                onSelect={() => {
                  if (page.filter) actions.setStoreFilter(page.filter);
                  go(page.href);
                }}
                className={item}
              >
                <page.icon aria-hidden strokeWidth={1.75} />
                {page.label}
                {page.filter ? null : (
                  <CommandShortcut className="tracking-normal">
                    <Kbd>{KEY_HINTS[page.href]}</Kbd>
                  </CommandShortcut>
                )}
              </CommandItem>
            ))}
          </CommandGroup>
        ) : null}
      </CommandList>
      <div className="flex gap-4 border-t px-4 py-2.5 text-faint text-xs">
        <span>
          <Kbd>↑</Kbd> <Kbd>↓</Kbd> تنقّل
        </span>
        <span>
          <Kbd>Enter</Kbd> فتح
        </span>
      </div>
    </Command>
  );
}
