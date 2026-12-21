// Everything the views read. Views are pure functions of (Model, Actions); controller.ts owns the
// Model. Screens follow the design's Admin boards: tasks (landing) · stores · store page · create ·
// audit.
import type {
  AuditEvent,
  AuditSource,
  LedgerKind,
  LedgerPage,
  Overview,
  PendingInstallation,
  Store,
  StoreAction,
  StoreDetail,
  StoreRow,
} from "./api";
import type { Caller } from "./session";
import { needsDecision } from "./subscription";

export type Screen = "tasks" | "stores" | "store" | "create" | "audit";

/**
 * The store page's routes: the four tabs in the order the design shows them, then the rare tools
 * the ⋯ menu opens (owner decision 2026-11-14), which are routes but not tabs.
 */
export const STORE_TABS = [
  "overview",
  "devices",
  "subscription",
  "recovery",
  "permissions",
  "ledger",
  "activity",
] as const;

export type StoreTab = (typeof STORE_TABS)[number];

export const STORE_TAB_LABELS: Record<StoreTab, string> = {
  overview: "نظرة عامة",
  devices: "الأجهزة",
  subscription: "الاشتراك",
  recovery: "الاسترداد",
  permissions: "الصلاحيات والحدود",
  ledger: "قراءة الدفتر",
  activity: "سجل نشاط المتجر",
};

/** Chips above the store table. `over` is a timed subscription that already ran out. */
export type StoreFilter = "all" | "active" | "soon" | "over" | "suspended" | "archived";

export const STORE_FILTERS: [StoreFilter, string][] = [
  ["all", "الكل"],
  ["active", "نشطة"],
  ["soon", "تنتهي قريبًا"],
  ["over", "منتهية"],
  ["suspended", "مجمّدة"],
  ["archived", "مؤرشفة"],
];

export interface Paged<T> {
  rows: T[];
  /** Cursors of the pages before this one; the last entry is this page's own cursor. */
  cursors: (string | undefined)[];
  next: string | null;
  loading: boolean;
  error: string;
}

export const emptyPage = <T>(): Paged<T> => ({
  rows: [],
  cursors: [undefined],
  next: null,
  loading: false,
  error: "",
});

/**
 * The store list is loaded whole — every page, up to a cap — because the tasks queue and the
 * filter chips need the full set, and the api can only filter by name. Cursors are not kept: the
 * view paginates nothing.
 */
export interface StoreList {
  rows: StoreRow[];
  q: string;
  filter: StoreFilter;
  loading: boolean;
  error: string;
  /** False when the cap was reached with more pages waiting on the server. */
  complete: boolean;
}

export interface LedgerState {
  kind: LedgerKind;
  q: string;
  reason: string;
  page: Omit<LedgerPage, "nextCursor"> | null;
  cursors: (string | undefined)[];
  next: string | null;
  loading: boolean;
  error: string;
}

export interface RecoveryState {
  oldId: string;
  newId: string;
  manifest: string;
  reason: string;
  error: string;
  busy: boolean;
  permit: { permitId: string; expiresAt: string } | null;
}

export interface StoreState {
  id: number;
  detail: StoreDetail | null;
  /** The list row's counters, so the overview tab needs no extra call when it has them. */
  summary: StoreRow["summary"] | null;
  loading: boolean;
  error: string;
  tab: StoreTab;
  ledger: LedgerState | null;
  audit: Paged<AuditEvent> & { source: AuditSource };
  recovery: RecoveryState;
}

export type Dialog =
  /** A short reason is required and recorded in the audit trail. */
  | {
      kind: "reason";
      title: string;
      description: string;
      confirm: string;
      danger: boolean;
      value: string;
      error: string;
      busy: boolean;
      run: (reason: string) => Promise<void>;
    }
  /**
   * A dangerous account action: the reason is required and the admin types the username, as the
   * design asks. Two fields, one submit.
   */
  | {
      kind: "danger";
      title: string;
      description: string;
      confirm: string;
      username: string;
      typed: string;
      /** False for actions whose api call records no reason (freezing, activating). */
      needsReason: boolean;
      reason: string;
      error: string;
      busy: boolean;
      run: (reason: string) => Promise<void>;
    }
  | {
      kind: "confirm";
      title: string;
      description: string;
      confirm: string;
      error: string;
      busy: boolean;
      run: () => Promise<void>;
    };

export type CreatePlan = 30 | 90 | 365 | "permanent";

export interface CreateState {
  name: string;
  username: string;
  plan: CreatePlan;
  paused: boolean;
  /** Kept as typed so a cleared field is refused instead of silently becoming 0. */
  allowedDevices: string;
  debtorLimit: string;
  busy: boolean;
  error: string;
  /** Set once the store exists: the temporary password is shown once and never fetched again. */
  done: { storeId: number; name: string; username: string; password: string } | null;
}

export interface Model {
  booting: boolean;
  caller: Caller | null;
  signIn: { error: string; busy: boolean };
  notice: {
    text: string;
    error: boolean;
    id: number;
    /** One link the toast carries, for example to the store's devices. */
    link?: { href: string; label: string };
  } | null;
  screen: Screen;
  overview: Overview | null;
  stores: StoreList;
  pending: { rows: PendingInstallation[]; loading: boolean; error: string; complete: boolean };
  audit: Paged<AuditEvent> & { source: AuditSource; q: string };
  store: StoreState | null;
  create: CreateState;
  dialog: Dialog | null;
  /** A temporary password, shown once. */
  secret: { storeId: number; username: string; password: string } | null;
}

export function initialModel(): Model {
  return {
    booting: true,
    caller: null,
    signIn: { error: "", busy: false },
    notice: null,
    screen: "tasks",
    overview: null,
    stores: { rows: [], q: "", filter: "all", loading: false, error: "", complete: true },
    pending: { rows: [], loading: false, error: "", complete: true },
    audit: { ...emptyPage(), source: "control", q: "" },
    store: null,
    create: {
      name: "",
      username: "",
      plan: 30,
      paused: false,
      allowedDevices: "2",
      debtorLimit: "300",
      busy: false,
      error: "",
      done: null,
    },
    dialog: null,
    secret: null,
  };
}

export const canWrite = (model: Model): boolean => model.caller?.role === "admin";

/** Pending devices plus subscriptions ending within a week: what the queue would show. */
export function taskCount(model: Model): number {
  if (!model.pending.complete || !model.stores.complete) return 0;
  return model.pending.rows.length + model.stores.rows.filter(needsDecision).length;
}

export type PageStep = "next" | "prev";

// What the views can ask for, one interface per view so a view cannot reach a handler it does not
// render. controller.ts implements all of them; tests pass an object literal of the few they need.

export interface SignInActions {
  signIn(email: string, password: string): void;
}

export interface ShellActions {
  signOut(): void;
  refresh(): void;
  dismissNotice(): void;
}

export interface StoresActions {
  setStoreFilter(filter: StoreFilter): void;
  searchStores(q: string): void;
}

export interface QueueActions {
  /** One tap from the queue: approve or reject with the dashboard's standard reason. */
  quickApprove(device: PendingInstallation): void;
  quickReject(device: PendingInstallation): void;
  /** Raises the store's device limit by one and then approves — one decision, two calls. */
  raiseLimitAndApprove(device: PendingInstallation, store: Store): void;
  /** Adds days and reactivates a timed subscription; used by the queue and by the store page. */
  quickExtend(store: Store, days: number): void;
}

/** The store page's header and its devices, subscription and settings tabs. */
export interface StoreActions extends Pick<QueueActions, "quickExtend"> {
  approveDevice(installationId: string, storeId: number): void;
  revokeDevice(installationId: string, storeId: number): void;
  reactivateDevice(installationId: string, storeId: number): void;

  saveSettings(form: FormData): void;
  setStatus(status: "active" | "suspended"): void;
  storeAction(action: StoreAction): void;
  resetPassword(): void;
  saveSubscription(mode: "permanent" | "timed" | "paused", days?: number): void;
  dismissSecret(): void;
}

export interface CreateActions {
  setName(value: string): void;
  setUsername(value: string): void;
  setPlan(plan: CreatePlan): void;
  setPaused(paused: boolean): void;
  setAllowedDevices(value: string): void;
  setDebtorLimit(value: string): void;
  createStore(): void;
  restartCreate(): void;
}

export interface RecoveryActions {
  setRecovery(patch: Partial<Pick<RecoveryState, "oldId" | "newId" | "manifest" | "reason">>): void;
  loadManifestFile(file: File): void;
  approveRecovery(): void;
}

export interface LedgerActions {
  openLedger(reason: string): void;
  setLedgerKind(kind: LedgerKind): void;
  searchLedger(q: string): void;
  pageLedger(step: PageStep): void;
  downloadLedger(): void;
}

export interface AuditActions {
  searchAudit(q: string): void;
  setAuditSource(source: AuditSource): void;
  pageAudit(step: PageStep): void;
}

export interface StoreAuditActions {
  setStoreAuditSource(source: AuditSource): void;
  pageStoreAudit(step: PageStep): void;
}

/** The store page's tabs that read a list or a form of their own. */
export type StoreTabActions = LedgerActions & RecoveryActions & StoreAuditActions;

export interface DialogActions {
  dialogReason(value: string): void;
  dialogTyped(value: string): void;
  submitDialog(): void;
  closeDialog(): void;
}

/** Everything the controller implements; only app.ts, the root of the views, takes all of it. */
export type Actions = SignInActions &
  ShellActions &
  StoresActions &
  QueueActions &
  StoreActions &
  CreateActions &
  StoreTabActions &
  AuditActions &
  DialogActions;
