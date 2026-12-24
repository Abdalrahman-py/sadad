import { ChevronLeft, Search } from "lucide-react";
import { Kbd } from "@/components/CommandPalette";
import { cn } from "@/lib/utils";
import { useModel } from "../react/controller-context";
import { usePageHeadValue } from "../react/page-head";

/** The sheet's 48px bar: the page title or the store's breadcrumbs, the search, then the primary action. */
export function SheetHeader(props: { phone: boolean; onSearch: () => void }) {
  const { title, action } = usePageHeadValue();
  const model = useModel();
  const store = model.store;
  const storeName =
    model.screen === "store" && store
      ? (store.detail?.store.name ?? model.stores.rows.find((row) => row.id === store.id)?.name)
      : undefined;
  return (
    <header
      className={cn(
        "flex items-center gap-3",
        props.phone
          ? "flex-wrap px-4 pt-3"
          : "sticky top-2 z-10 h-12 rounded-t-[10px] border-b bg-surface px-5",
      )}
    >
      {title ? (
        <h1
          className={cn("m-0 font-bold text-ink", props.phone ? "flex-1 text-lg" : "text-[15px]")}
        >
          {title}
        </h1>
      ) : storeName !== undefined && !props.phone ? (
        <nav
          aria-label="المسار"
          className="flex min-w-0 items-center gap-1.5 font-medium text-faint"
        >
          <a href="#/stores" className="hover:text-ink">
            المتاجر
          </a>
          <ChevronLeft aria-hidden className="size-3.5 text-grey" />
          <span className="truncate text-ink">{storeName}</span>
        </nav>
      ) : null}
      <button
        type="button"
        onClick={props.onSearch}
        aria-keyshortcuts="Control+K Meta+K /"
        className={cn(
          "flex h-8 cursor-pointer items-center gap-2 rounded-[var(--r-control)] border bg-[#ffffff05] px-2.5 text-faint hover:border-border-strong hover:text-[var(--muted)]",
          props.phone ? "order-3 w-full" : "ms-auto w-[300px] shrink-0",
        )}
      >
        <Search aria-hidden className="size-4" strokeWidth={1.75} />
        <span className="flex-1 text-start">ابحث عن متجر أو انتقل…</span>
        {props.phone ? null : (
          <span aria-hidden dir="ltr">
            <Kbd>Ctrl K</Kbd>
          </span>
        )}
      </button>
      {action ? <div className="flex items-center gap-2">{action}</div> : null}
    </header>
  );
}
