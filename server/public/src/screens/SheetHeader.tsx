import { ChevronLeft } from "lucide-react";
import { cn } from "@/lib/utils";
import { useModel } from "../react/controller-context";
import { usePageHeadValue } from "../react/page-head";

/** The sheet's 48px bar: the page title or the store's breadcrumbs, then the primary action. */
export function SheetHeader(props: { phone: boolean }) {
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
      {action ? <div className="ms-auto flex items-center gap-2">{action}</div> : null}
    </header>
  );
}
