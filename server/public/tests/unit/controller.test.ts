import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { Api, AuditEvent } from "../../src/api";
import { Controller } from "../../src/controller";
import type { SessionPort } from "../../src/session";
import { auditEvent, STORE_ID } from "../data";
import { ledgerState, loadedModel } from "./support";

const session: SessionPort = {
  current: async () => null,
  signIn: async () => {
    throw new Error("not used");
  },
  signOut: async () => undefined,
};

/** A controller over the loaded admin model. */
function setup(api: Partial<Api>) {
  const controller = new Controller(session, api as Api);
  controller.model = loadedModel("admin");
  return { controller };
}

type AuditQuery = Parameters<Api["audit"]>[0];
interface Pending {
  query: AuditQuery;
  signal: AbortSignal;
  resolve(events: AuditEvent[], nextCursor?: string | null): void;
}

/** An audit call that stays open until the test settles it, and fails like fetch when aborted. */
function openAudit() {
  const calls: Pending[] = [];
  const audit = vi.fn(
    (query: AuditQuery, signal?: AbortSignal) =>
      new Promise((resolve, reject) => {
        const signalOrThrow = signal as AbortSignal;
        signalOrThrow.addEventListener("abort", () =>
          reject(new DOMException("aborted", "AbortError")),
        );
        calls.push({
          query,
          signal: signalOrThrow,
          resolve: (events, nextCursor = null) => resolve({ events, nextCursor }),
        });
      }),
  );
  return { audit: audit as unknown as Api["audit"], calls };
}

const settled = () => new Promise((resolve) => setTimeout(resolve));

afterEach(() => {
  document.body.replaceChildren();
  vi.useRealTimers();
  vi.restoreAllMocks();
});

describe("controller: one action mutates and publishes", () => {
  it("filters the store list and tells each listener once", () => {
    const { controller } = setup({});
    const listener = vi.fn();
    controller.subscribe(listener);

    controller.setStoreFilter("suspended");

    expect(controller.getSnapshot().stores.filter).toBe("suspended");
    expect(listener).toHaveBeenCalledTimes(1);
  });
});

describe("controller: subscribe and getSnapshot", () => {
  it("calls every listener once per set, and never after unsubscribe", () => {
    const { controller } = setup({});
    const first = vi.fn();
    const second = vi.fn();
    const unsubscribe = controller.subscribe(first);
    controller.subscribe(second);

    controller.dismissNotice();
    expect(first).toHaveBeenCalledTimes(1);
    expect(second).toHaveBeenCalledTimes(1);

    expect(typeof unsubscribe).toBe("function");
    unsubscribe();
    controller.dismissNotice();
    expect(first).toHaveBeenCalledTimes(1);
    expect(second).toHaveBeenCalledTimes(2);
  });

  it("hands out a new snapshot after each set and the same one when nothing changed", () => {
    const { controller } = setup({});
    const before = controller.getSnapshot();
    expect(controller.getSnapshot()).toBe(before);

    controller.setStoreFilter("suspended");
    const after = controller.getSnapshot();
    expect(after).not.toBe(before);
    expect(controller.getSnapshot()).toBe(after);

    controller.setStoreFilter("all");
    expect(controller.getSnapshot()).not.toBe(after);
  });
});

describe("controller: paging", () => {
  beforeEach(() => vi.useRealTimers());

  it("walks the cursor stack forward and back, and stops at both ends", async () => {
    const { audit, calls } = openAudit();
    const { controller } = setup({ audit });

    controller.searchAudit("x");
    calls[0]?.resolve([auditEvent()], "c2");
    await settled();
    expect(calls[0]?.query).toMatchObject({ q: "x", cursor: undefined });
    expect(controller.model.audit.cursors).toEqual([undefined]);
    expect(controller.model.audit.next).toBe("c2");

    controller.pageAudit("next");
    expect(calls[1]?.query.cursor).toBe("c2");
    expect(controller.model.audit.cursors).toEqual([undefined, "c2"]);
    calls[1]?.resolve([auditEvent()], null);
    await settled();

    controller.pageAudit("next"); // no next cursor: nothing to ask for
    expect(audit).toHaveBeenCalledTimes(2);

    controller.pageAudit("prev");
    expect(calls[2]?.query.cursor).toBeUndefined();
    expect(controller.model.audit.cursors).toEqual([undefined]);
    calls[2]?.resolve([auditEvent()], "c2");
    await settled();

    controller.pageAudit("prev"); // already on the first page
    expect(audit).toHaveBeenCalledTimes(3);
  });

  it("reads every page of a ledger download with the audited reason", async () => {
    const page = ledgerState().page;
    const ledger = vi.fn(async (_id: number, _kind: string, query: { cursor?: string }) => ({
      ...page,
      nextCursor: query.cursor ? null : "p2",
    }));
    const { controller } = setup({ ledger } as unknown as Partial<Api>);
    URL.createObjectURL = vi.fn(() => "blob:csv");
    URL.revokeObjectURL = vi.fn();
    const click = vi
      .spyOn(HTMLAnchorElement.prototype, "click")
      .mockImplementation(() => undefined);

    await controller.downloadLedger();

    expect(ledger.mock.calls.map(([, , query]) => query.cursor)).toEqual([undefined, "p2"]);
    expect(
      ledger.mock.calls.every(([, , query]) => (query as { limit?: number }).limit === 200),
    ).toBe(true);
    expect(click).toHaveBeenCalledOnce();
    expect(controller.model.notice?.error).toBe(false);
  });
});

describe("controller: abort and the race guard", () => {
  it("aborts the earlier request of a channel and ignores its answer", async () => {
    const { audit, calls } = openAudit();
    const { controller } = setup({ audit });

    controller.searchAudit("a");
    controller.searchAudit("ab");
    expect(calls[0]?.signal.aborted).toBe(true);
    expect(calls[1]?.signal.aborted).toBe(false);

    calls[1]?.resolve([auditEvent("second")]);
    await settled();

    expect(controller.model.audit.rows.map((row) => row.reason)).toEqual(["second"]);
    expect(controller.model.audit.loading).toBe(false);
    expect(controller.model.audit.error).toBe("");
    expect(controller.model.notice).toBeNull();
  });

  it("drops a store's audit page that arrives after another store was opened", async () => {
    const { audit, calls } = openAudit();
    const { controller } = setup({ audit });
    const opened = controller.model.store;
    if (!opened) throw new Error("the loaded model has a store open");

    controller.setStoreAuditSource("access");
    expect(calls[0]?.query).toMatchObject({ source: "access", storeId: STORE_ID });

    controller.model.store = { ...opened, id: STORE_ID + 1, audit: { ...opened.audit, rows: [] } };
    calls[0]?.resolve([auditEvent("late")]);
    await settled();

    expect(controller.model.store?.id).toBe(STORE_ID + 1);
    expect(controller.model.store?.audit.rows).toEqual([]);
  });
});

describe("controller: the notice timer", () => {
  it("clears its own notice only, not a newer one", () => {
    vi.useFakeTimers();
    const { controller } = setup({});

    controller.openLedger(" "); // no reason: an error notice
    const first = controller.model.notice;
    vi.advanceTimersByTime(4000);
    controller.openLedger(" ");
    const second = controller.model.notice;
    expect(second?.id).toBe((first?.id ?? 0) + 1);

    vi.advanceTimersByTime(2000); // the first timer fires here
    expect(controller.model.notice).toBe(second);
    vi.advanceTimersByTime(4000);
    expect(controller.model.notice).toBeNull();
  });
});

describe("controller: notify with a link", () => {
  afterEach(() => vi.useRealTimers());

  type Notify = (text: string, error?: boolean, link?: { href: string; label: string }) => void;
  const notifyOf = (controller: Controller) =>
    (controller as unknown as { notify: Notify }).notify.bind(controller);

  it("stores the link and clears the notice after 6000 ms", () => {
    vi.useFakeTimers();
    const { controller } = setup({});
    const link = { href: "#/stores/1/devices", label: "عرض الأجهزة" };

    notifyOf(controller)("اعتُمد الجهاز.", false, link);
    expect(controller.model.notice).toMatchObject({ text: "اعتُمد الجهاز.", error: false, link });

    vi.advanceTimersByTime(5999);
    expect(controller.model.notice).not.toBeNull();
    vi.advanceTimersByTime(1);
    expect(controller.model.notice).toBeNull();
  });

  it("without a link stores none and clears after NOTICE_MS", () => {
    vi.useFakeTimers();
    const { controller } = setup({});

    notifyOf(controller)("حُفظ.");
    expect(controller.model.notice?.link).toBeUndefined();

    vi.advanceTimersByTime(5999); // NOTICE_MS is 6000 today
    expect(controller.model.notice).not.toBeNull();
    vi.advanceTimersByTime(1);
    expect(controller.model.notice).toBeNull();
  });
});

describe("controller: create store request", () => {
  const allPermissions = {
    contacts: true,
    debts: true,
    payments: true,
    reports: true,
    analytics: true,
    export: true,
    whatsapp: true,
    appLock: true,
  };

  async function create(change: (controller: Controller) => void) {
    const createStore = vi.fn(async (body: Record<string, unknown>) => ({
      ok: true as const,
      storeId: STORE_ID,
      username: String(body.username),
      temporaryPassword: "K7M2QX",
    }));
    const { controller } = setup({
      createStore,
      overview: vi.fn(async () => ({
        stores: 0,
        active: 0,
        suspended: 0,
        archived: 0,
        verified: 0,
        pendingDevices: 0,
      })),
      stores: vi.fn(async () => ({ stores: [], nextCursor: null })),
    } as unknown as Partial<Api>);
    controller.model.screen = "create";
    controller.setName("بقالة الأمل");
    controller.setUsername("amal-grocery");
    change(controller);
    await controller.createStore();
    expect(createStore).toHaveBeenCalledTimes(1);
    return createStore.mock.calls[0]?.[0];
  }

  it("sends timed 30/90/365 days and the chosen limits, with every permission on", async () => {
    expect(
      await create((controller) => {
        controller.setPlan(90);
        controller.setAllowedDevices("4");
        controller.setDebtorLimit("450");
      }),
    ).toEqual({
      name: "بقالة الأمل",
      username: "amal-grocery",
      subscriptionMode: "timed",
      subscriptionDays: 90,
      allowedDevices: 4,
      debtorLimit: 450,
      permissions: allPermissions,
    });
    expect(
      await create((controller) => {
        controller.setPlan(30);
      }),
    ).toMatchObject({ subscriptionMode: "timed", subscriptionDays: 30 });
    expect(
      await create((controller) => {
        controller.setPlan(365);
      }),
    ).toMatchObject({ subscriptionMode: "timed", subscriptionDays: 365 });
  });

  it("sends permanent without subscriptionDays", async () => {
    const body = await create((controller) => controller.setPlan("permanent"));
    expect(body).toMatchObject({ subscriptionMode: "permanent" });
    expect(body).not.toHaveProperty("subscriptionDays");
  });

  it("paused overrides the chosen plan", async () => {
    const body = await create((controller) => {
      controller.setPlan(90);
      controller.setPaused(true);
    });
    expect(body).toMatchObject({ subscriptionMode: "paused" });
    expect(body).not.toHaveProperty("subscriptionDays");
  });

  it("refuses a cleared customer limit instead of sending 0", async () => {
    const createStore = vi.fn();
    const { controller } = setup({ createStore } as unknown as Partial<Api>);
    controller.setName("بقالة الأمل");
    controller.setUsername("amal-grocery");
    controller.setDebtorLimit("");
    await controller.createStore();
    expect(createStore).not.toHaveBeenCalled();
    expect(controller.model.create.error).toContain("أدخل عددًا صحيحًا");
  });
});
