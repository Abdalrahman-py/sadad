import { ArrowRight, BookOpen, Ellipsis, History, KeyRound, SlidersHorizontal } from "lucide-react";
import { CopyButton } from "@/components/CopyButton";
import { ExtendButton } from "@/components/ExtendButton";
import { StateBlock } from "@/components/StateBlock";
import { storeStatus } from "@/components/StatusMark";
import { Button } from "@/components/ui/button";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuGroup,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import { cn } from "@/lib/utils";
import type { StoreDetail } from "../api";
import { fmt, fullDay } from "../format";
import { canWrite, STORE_TAB_LABELS, STORE_TABS, type StoreState, type StoreTab } from "../model";
import { useActions, useModel } from "../react/controller-context";
import { usePageHead } from "../react/page-head";
import { Activity } from "./store/Activity";
import { Devices } from "./store/Devices";
import { Ledger } from "./store/Ledger";
import { Overview } from "./store/Overview";
import { Recovery } from "./store/Recovery";
import { SecretCard } from "./store/SecretCard";
import { Settings } from "./store/Settings";
import { Subscription } from "./store/Subscription";

/** The four tabs; the routes after them are the rare tools in the ⋯ menu. */
const TABS = STORE_TABS.slice(0, 4);
const RARE: [StoreTab, typeof History][] = [
  ["permissions", SlidersHorizontal],
  ["ledger", BookOpen],
  ["activity", History],
];

function RareMenu(props: { storeId: number }) {
  return (
    <DropdownMenu>
      <DropdownMenuTrigger
        render={
          <Button
            variant="outline"
            size="icon-sm"
            aria-label="أدوات أخرى"
            className="size-[30px]"
          />
        }
      >
        <Ellipsis aria-hidden strokeWidth={1.75} />
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end" sideOffset={6} dir="rtl" className="min-w-[220px]">
        <DropdownMenuGroup>
          <DropdownMenuLabel>أدوات أخرى</DropdownMenuLabel>
          {RARE.map(([tab, Icon]) => (
            <DropdownMenuItem
              key={tab}
              className="h-[34px] gap-2.5"
              render={<a href={`#/stores/${props.storeId}/${tab}`} />}
            >
              <Icon aria-hidden strokeWidth={1.75} />
              {STORE_TAB_LABELS[tab]}
            </DropdownMenuItem>
          ))}
        </DropdownMenuGroup>
      </DropdownMenuContent>
    </DropdownMenu>
  );
}

const CHIP_TONE: Record<string, string> = {
  green: "bg-green text-[#04140f]",
  amber: "bg-amber text-[#1a1205]",
  red: "bg-red-fill text-white",
  blue: "bg-blue text-[#04101f]",
  grey: "bg-[#ffffff14] text-ink",
};

function Head(props: { detail: StoreDetail; write: boolean }) {
  const actions = useActions();
  const store = props.detail.store;
  const status = storeStatus(store);
  return (
    <div className="flex min-h-10 flex-wrap items-center gap-3">
      {/* h2: the sheet header's breadcrumbs stand for the page title (shell test). */}
      <h2 className="m-0 font-bold text-[20px] leading-[1.25] max-[760px]:text-lg">{store.name}</h2>
      <span
        data-tone={status.tone}
        className={`inline-flex h-[22px] items-center gap-1.5 whitespace-nowrap rounded-[4px] px-2 font-medium text-[12px] ${CHIP_TONE[status.tone] ?? CHIP_TONE.grey}`}
      >
        {status.text}
      </span>
      <div className="ms-auto flex flex-wrap items-center gap-2">
        {props.write ? (
          <>
            {/* quickExtend makes the subscription timed: only timed stores get it. */}
            {store.subscriptionMode === "timed" && !store.archived ? (
              <ExtendButton store={store} onExtend={(days) => actions.quickExtend(store, days)} />
            ) : null}
            <Button
              variant="outline"
              size="sm"
              className="h-[30px]"
              disabled={store.archived}
              onClick={() => actions.resetPassword()}
            >
              <KeyRound aria-hidden strokeWidth={1.75} />
              كلمة مرور مؤقتة
            </Button>
          </>
        ) : null}
        <RareMenu storeId={store.id} />
      </div>
      <p className="group -mt-1.5 m-0 flex w-full items-center gap-1.5 text-[var(--muted)]">
        <span dir="ltr">{store.username}</span>
        <CopyButton text={store.username} label="نسخ اسم المستخدم" />
        <span aria-hidden>·</span>
        <span>أُنشئ في {fullDay(store.createdAt)}</span>
      </p>
    </div>
  );
}

function Tabs(props: { detail: StoreDetail; current: StoreTab }) {
  const store = props.detail.store;
  return (
    <nav
      aria-label="أقسام المتجر"
      className="flex gap-0.5 overflow-x-auto border-b [scrollbar-width:none]"
    >
      {TABS.map((tab) => (
        <a
          key={tab}
          href={`#/stores/${store.id}/${tab}`}
          aria-current={props.current === tab ? "page" : undefined}
          className={cn(
            "-mb-px inline-flex items-center gap-2 whitespace-nowrap border-transparent border-b-2 px-3 py-2.5 text-[var(--muted)] hover:text-ink",
            props.current === tab && "border-ink text-ink",
          )}
        >
          {STORE_TAB_LABELS[tab]}
          {tab === "devices" ? (
            <span className="text-faint">
              {fmt(store.activeDevices)} من {fmt(store.allowedDevices)}
            </span>
          ) : null}
        </a>
      ))}
    </nav>
  );
}

function Body(props: { detail: StoreDetail; state: StoreState; write: boolean }) {
  const { detail, state, write } = props;
  switch (state.tab) {
    case "overview":
      return <Overview detail={detail} state={state} write={write} />;
    case "devices":
      return <Devices detail={detail} write={write} />;
    case "subscription":
      return <Subscription store={detail.store} write={write} />;
    case "recovery":
      return <Recovery detail={detail} state={state.recovery} write={write} />;
    case "permissions":
      return <Settings store={detail.store} write={write} />;
    case "ledger":
      return <Ledger detail={detail} state={state.ledger} />;
    case "activity":
      return <Activity audit={state.audit} />;
  }
}

/** صفحة المتجر: header, secret card, four tabs or a rare tool's way back, then the tab. */
export function StorePage() {
  usePageHead("");
  const model = useModel();
  const actions = useActions();
  const state = model.store;
  const detail = state?.detail;
  if (!state || !detail) {
    return (
      <StateBlock
        loading={!state?.error}
        error={state?.error ?? ""}
        empty={false}
        emptyTitle=""
        emptyText=""
        onRetry={() => actions.refresh()}
      />
    );
  }
  const write = canWrite(model);
  const secret = model.secret?.storeId === detail.store.id ? model.secret : null;
  const rare = !(TABS as readonly StoreTab[]).includes(state.tab);
  return (
    <>
      <Head detail={detail} write={write} />
      {secret ? <SecretCard secret={secret} storeName={detail.store.name} /> : null}
      {rare ? (
        <a
          href={`#/stores/${detail.store.id}`}
          className="inline-flex items-center gap-1.5 self-start text-[12.5px] text-[var(--muted)] hover:text-ink"
        >
          <ArrowRight aria-hidden className="size-3.5" strokeWidth={1.75} />
          العودة إلى المتجر
        </a>
      ) : (
        <Tabs detail={detail} current={state.tab} />
      )}
      {state.error ? (
        <p role="alert" className="m-0 text-red">
          {state.error}
        </p>
      ) : null}
      <Body detail={detail} state={state} write={write} />
    </>
  );
}
