import { Lock, Menu } from "lucide-react";
import {
  type CSSProperties,
  type ReactNode,
  useEffect,
  useState,
  useSyncExternalStore,
} from "react";
import { DialogHost } from "@/components/DialogHost";
import { NoticeToaster } from "@/components/NoticeToaster";
import { Drawer, DrawerContent, DrawerTitle } from "@/components/ui/drawer";
import { cn } from "@/lib/utils";
import logo from "../assets/logo.svg";
import { canWrite } from "../model";
import { useModel } from "../react/controller-context";
import { PageHeadProvider } from "../react/page-head";
import { CreateStore } from "./CreateStore";
import { SheetHeader } from "./SheetHeader";
import { Sidebar } from "./Sidebar";
import { StorePage } from "./StorePage";
import { Stores } from "./Stores";
import { Tasks } from "./Tasks";

// The prototype's phone breakpoint: below 760px the sidebar becomes a slide-in drawer.
const PHONE = "(max-width: 759px)";

function subscribePhone(onChange: () => void) {
  const query = window.matchMedia(PHONE);
  query.addEventListener("change", onChange);
  return () => query.removeEventListener("change", onChange);
}

const usePhone = () => useSyncExternalStore(subscribePhone, () => window.matchMedia(PHONE).matches);

/** Sidebar on the right, the inset sheet beside it; on phones a top bar and a drawer. */
export function Shell(props: { children: ReactNode }) {
  const model = useModel();
  const phone = usePhone();
  const [navOpen, setNavOpen] = useState(false);
  // A link in the drawer changes the hash; the drawer closes on every route change.
  useEffect(() => {
    const close = () => setNavOpen(false);
    window.addEventListener("hashchange", close);
    return () => window.removeEventListener("hashchange", close);
  }, []);
  return (
    <PageHeadProvider>
      <div
        className={cn("min-h-screen bg-ground", !phone && "grid grid-cols-[236px_minmax(0,1fr)]")}
      >
        {phone ? (
          <>
            <header className="sticky top-0 z-20 flex h-[52px] items-center gap-2.5 border-b bg-ground ps-4 pe-3">
              <a href="#/tasks" className="flex items-center gap-2.5">
                <img src={logo} alt="" width={28} height={28} className="size-7 rounded-[7px]" />
                <b className="font-bold text-[15px] text-ink">سدد</b>
              </a>
              <button
                type="button"
                aria-label="القائمة"
                aria-expanded={navOpen}
                onClick={() => setNavOpen(true)}
                className="ms-auto grid size-8 place-items-center rounded-[var(--r-control)] text-[var(--muted)] hover:bg-hover hover:text-ink"
              >
                <Menu aria-hidden className="size-4" strokeWidth={1.75} />
              </button>
            </header>
            {/* swipeDirection names the dismiss direction: "left" puts the drawer on the RTL right edge. */}
            <Drawer open={navOpen} onOpenChange={setNavOpen} swipeDirection="left">
              <DrawerContent
                className="bg-ground"
                style={{ "--drawer-content-width": "280px" } as CSSProperties}
              >
                <DrawerTitle className="sr-only">التنقل</DrawerTitle>
                <Sidebar />
              </DrawerContent>
            </Drawer>
          </>
        ) : (
          <aside aria-label="التنقل" className="sticky top-0 h-screen">
            <Sidebar />
          </aside>
        )}
        <main className={cn("min-w-0", !phone && "py-2 pe-2")}>
          <div
            className={cn(
              "flex flex-col",
              !phone && "min-h-[calc(100vh-16px)] rounded-[10px] border bg-surface",
            )}
          >
            <SheetHeader phone={phone} />
            <div
              className={cn(
                "mx-auto flex w-full max-w-[1240px] flex-col",
                phone ? "gap-[18px] px-4 pt-4 pb-12" : "gap-[22px] px-7 pt-6 pb-14",
              )}
            >
              {canWrite(model) ? null : (
                <div className="flex items-center gap-2.5 rounded-[var(--r-control)] border bg-raised px-3.5 py-2.5 text-[var(--muted)]">
                  <Lock aria-hidden className="size-4 shrink-0 text-blue" strokeWidth={1.75} />
                  حساب الدعم الفني يرى كل شيء ولا يغيّر شيئًا. أزرار التعديل مخفية.
                </div>
              )}
              {/* Ported screens render here; App still passes a placeholder for the rest (196). */}
              {model.screen === "tasks" ? (
                <Tasks />
              ) : model.screen === "stores" ? (
                <Stores />
              ) : model.screen === "store" ? (
                <StorePage />
              ) : model.screen === "create" ? (
                <CreateStore />
              ) : (
                props.children
              )}
            </div>
          </div>
        </main>
      </div>
      <DialogHost />
      <NoticeToaster />
    </PageHeadProvider>
  );
}
