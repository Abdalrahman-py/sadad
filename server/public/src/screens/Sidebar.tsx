import {
  ListChecks,
  LogOut,
  type LucideIcon,
  Plus,
  ScrollText,
  Search,
  SquarePen,
  Store,
} from "lucide-react";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import logo from "../assets/logo.svg";
import { canWrite, taskCount } from "../model";
import { useActions, useModel } from "../react/controller-context";
import { KEY_HINTS, type SectionHref } from "../react/shortcuts";

function NavItem(props: {
  href: SectionHref;
  icon: LucideIcon;
  label: string;
  current: boolean;
  count?: number;
}) {
  const Icon = props.icon;
  return (
    <a
      href={props.href}
      title={`${props.label} · ${KEY_HINTS[props.href]}`}
      aria-current={props.current ? "page" : undefined}
      className="flex h-[30px] items-center gap-2.5 rounded-[var(--r-control)] px-2.5 font-medium text-[var(--muted)] hover:bg-hover hover:text-ink aria-[current=page]:bg-accent aria-[current=page]:text-ink"
    >
      <Icon
        aria-hidden
        className={props.current ? "size-4 text-ink" : "size-4 text-faint"}
        strokeWidth={1.75}
      />
      <span>{props.label}</span>
      {props.count ? (
        <span className="ms-auto h-5 min-w-[22px] rounded-[10px] bg-amber px-1.5 text-center font-semibold text-[#1a1205] text-xs leading-5">
          <span aria-hidden>{props.count}</span>
          <span className="sr-only">{props.count} تنتظر</span>
        </span>
      ) : null}
    </a>
  );
}

/** Logo, the sections, the أدوات أخرى group and the user row with its upward menu. */
export function Sidebar(props: { onSearch: () => void }) {
  const model = useModel();
  const actions = useActions();
  const write = canWrite(model);
  const email = model.caller?.email ?? "";
  const screen = model.screen;
  return (
    <div className="flex h-full flex-col gap-0.5 bg-ground px-2.5 pt-3 pb-2.5">
      <div className="flex items-center gap-0.5 pb-3.5">
        <a href="#/tasks" className="flex min-w-0 flex-1 items-center gap-2.5 px-1.5 py-1">
          <img src={logo} alt="" width={28} height={28} className="size-7 rounded-[7px]" />
          <b className="font-bold text-[15px] text-ink leading-none">سدد</b>
          <span className="ms-auto text-faint text-xs">الإدارة</span>
        </a>
        <button
          type="button"
          aria-label="بحث"
          title="بحث · /"
          onClick={props.onSearch}
          className="grid size-7 cursor-pointer place-items-center rounded-[var(--r-control)] text-faint hover:bg-hover hover:text-ink"
        >
          <Search aria-hidden className="size-4" strokeWidth={1.75} />
        </button>
        {write ? (
          <a
            href="#/create"
            aria-label="إنشاء متجر"
            title="إنشاء متجر"
            className="grid size-7 place-items-center rounded-[var(--r-control)] text-faint hover:bg-hover hover:text-ink"
          >
            <SquarePen aria-hidden className="size-4" strokeWidth={1.75} />
          </a>
        ) : null}
      </div>
      <nav aria-label="أقسام اللوحة" className="flex flex-col gap-0.5">
        <NavItem
          href="#/tasks"
          icon={ListChecks}
          label="المهام"
          current={screen === "tasks"}
          count={taskCount(model)}
        />
        <NavItem
          href="#/stores"
          icon={Store}
          label="المتاجر"
          current={screen === "stores" || screen === "store"}
        />
        {write ? (
          <NavItem href="#/create" icon={Plus} label="إنشاء متجر" current={screen === "create"} />
        ) : null}
      </nav>
      <div className="px-2.5 pt-5 pb-1.5 text-faint text-xs">أدوات أخرى</div>
      <nav aria-label="أدوات أخرى" className="flex flex-col gap-0.5">
        <NavItem
          href="#/audit"
          icon={ScrollText}
          label="سجل الإدارة"
          current={screen === "audit"}
        />
      </nav>
      <div className="mt-auto">
        <DropdownMenu>
          <DropdownMenuTrigger className="flex w-full cursor-pointer items-center gap-2.5 rounded-[var(--r-control)] px-2.5 py-2 text-start hover:bg-hover">
            <span
              aria-hidden
              className="grid size-7 shrink-0 place-items-center rounded-full border border-border-strong bg-raised text-xs uppercase"
            >
              {email.charAt(0)}
            </span>
            <span className="flex min-w-0 flex-col leading-[1.3]">
              <span className="truncate text-ink" dir="ltr">
                {email}
              </span>
              <small className="text-faint text-xs">
                {write ? "مسؤول: يقرأ ويعدّل" : "دعم فني: قراءة فقط"}
              </small>
            </span>
          </DropdownMenuTrigger>
          <DropdownMenuContent side="top" sideOffset={6} dir="rtl">
            <DropdownMenuItem onClick={() => actions.signOut()}>
              <LogOut aria-hidden strokeWidth={1.75} />
              تسجيل الخروج
            </DropdownMenuItem>
          </DropdownMenuContent>
        </DropdownMenu>
      </div>
    </div>
  );
}
