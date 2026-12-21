import { cleanup, fireEvent, screen, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { StoreRow } from "../../src/api";
import { DAY_MS } from "../../src/format";
import type { Model } from "../../src/model";
import { PENDING_ID, STORE_ID, storeRow } from "../data";
import { loadedModel, renderApp } from "./support";

beforeEach(() => localStorage.clear());
afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

/** A timed store `left` days from its end (negative: already ended). */
const timed = (id: number, name: string, left: number): StoreRow => ({
  ...storeRow(name),
  id,
  username: `shop-${id}`,
  subscriptionRemainingMs: left * DAY_MS,
  subscriptionExpiresAt: Date.now() + left * DAY_MS,
  pendingDevices: 0,
});

/** The fixture store (20 days left) plus one ending in 2 days and one that ended 3 days ago. */
function tasksModel(role: "admin" | "support" = "admin"): Model {
  const model = loadedModel(role);
  model.screen = "tasks";
  model.stores = {
    ...model.stores,
    rows: [storeRow(), timed(8, "متجر ينتهي قريبًا", 2), timed(9, "متجر انتهى", -3)],
  };
  return model;
}

const region = (name: string) => screen.getByRole("region", { name });
const PENDING = "أجهزة تنتظر الاعتماد";
const ENDING = "اشتراكات تنتهي أو انتهت";

describe("KPI strip", () => {
  it("shows the four labelled numbers, each a link", () => {
    renderApp(tasksModel());
    const strip = screen.getByRole("region", { name: "أرقام اليوم" });
    const kpi = (label: RegExp) => within(strip).getByRole("link", { name: label });
    expect(kpi(/أجهزة تنتظر الاعتماد/).textContent).toContain("1");
    expect(kpi(/تنتهي خلال 7 أيام/).textContent).toContain("1");
    expect(kpi(/اشتراكات منتهية/).textContent).toContain("1");
    expect(kpi(/متاجر نشطة/).textContent).toMatch(/3\s*من 3/);
    expect(kpi(/تنتهي خلال 7 أيام/).getAttribute("href")).toBe("#/stores");
  });

  it("states how many devices wait", () => {
    renderApp(tasksModel());
    expect(screen.getByText(/جهاز واحد ينتظر اعتمادك، أقدمها/)).toBeTruthy();
  });
});

describe("pending devices", () => {
  it("approves and rejects the row's device", () => {
    const { controller } = renderApp(tasksModel());
    const approve = vi.spyOn(controller, "quickApprove").mockResolvedValue(undefined);
    const reject = vi.spyOn(controller, "quickReject").mockResolvedValue(undefined);
    const table = region(PENDING);
    fireEvent.click(within(table).getByRole("button", { name: "اعتماد" }));
    fireEvent.click(within(table).getByRole("button", { name: "رفض" }));
    expect(approve.mock.calls[0]?.[0].installationId).toBe(PENDING_ID);
    expect(reject.mock.calls[0]?.[0].installationId).toBe(PENDING_ID);
  });

  it("offers to raise the limit when the store is full", () => {
    const model = tasksModel();
    model.stores.rows[0] = { ...storeRow(), activeDevices: 2, allowedDevices: 2 };
    const { controller } = renderApp(model);
    const raise = vi.spyOn(controller, "raiseLimitAndApprove").mockResolvedValue(undefined);
    fireEvent.click(
      within(region(PENDING)).getByRole("button", { name: "رفع الحد إلى 3 واعتماد" }),
    );
    expect(raise).toHaveBeenCalledOnce();
    expect(raise.mock.calls[0]?.[1].id).toBe(STORE_ID);
    expect(within(region(PENDING)).queryByRole("button", { name: "اعتماد" })).toBeNull();
  });
});

describe("ending subscriptions", () => {
  it("lists ending and ended stores, most urgent first", () => {
    renderApp(tasksModel());
    const names = within(region(ENDING))
      .getAllByRole("link")
      .map((link) => link.textContent)
      .filter((text) => text?.startsWith("متجر"));
    expect(names).toEqual(["متجر انتهى", "متجر ينتهي قريبًا"]);
    expect(within(region(ENDING)).queryByText("بقالة الزاوية")).toBeNull();
  });

  it("extends 30 days in one tap, or a longer period from the chevron", async () => {
    const { controller } = renderApp(tasksModel());
    const extend = vi.spyOn(controller, "quickExtend").mockResolvedValue(undefined);
    const [first] = within(region(ENDING)).getAllByRole("button", { name: "تمديد 30 يومًا" });
    if (!first) throw new Error("no extend button");
    fireEvent.click(first);
    expect(extend).toHaveBeenLastCalledWith(expect.objectContaining({ id: 9 }), 30);

    const [chevron] = within(region(ENDING)).getAllByRole("button", { name: "مدة أخرى" });
    if (!chevron) throw new Error("no chevron");
    fireEvent.click(chevron);
    fireEvent.click(await screen.findByRole("menuitem", { name: /180 يومًا/ }));
    expect(extend).toHaveBeenLastCalledWith(expect.objectContaining({ id: 9 }), 180);
    expect(screen.getByRole("menuitem", { name: /90 يومًا/ }).textContent).toMatch(/حتى/);
    expect(screen.getByRole("menuitem", { name: /365 يومًا/ })).toBeTruthy();
  });
});

describe("data states", () => {
  it("shows a busy skeleton while each block loads", () => {
    const model = tasksModel();
    model.pending = { ...model.pending, rows: [], loading: true };
    model.stores = { ...model.stores, rows: [], loading: true };
    renderApp(model);
    expect(region(PENDING).querySelector('[aria-busy="true"]')).not.toBeNull();
    expect(region(ENDING).querySelector('[aria-busy="true"]')).not.toBeNull();
    expect(
      screen.getByRole("region", { name: "أرقام اليوم" }).querySelector('[aria-busy="true"]'),
    ).not.toBeNull();
  });

  it("says what will appear when a list is empty", () => {
    const model = tasksModel();
    model.pending = { ...model.pending, rows: [] };
    model.stores = { ...model.stores, rows: [storeRow()] };
    renderApp(model);
    expect(within(region(PENDING)).getByText("لا أجهزة تنتظر")).toBeTruthy();
    expect(within(region(ENDING)).getByText("لا اشتراكات تنتهي هذا الأسبوع")).toBeTruthy();
    expect(screen.getByText("لا شيء ينتظرك الآن.")).toBeTruthy();
  });

  it("shows a dash, never a zero, for numbers whose load failed", () => {
    const model = tasksModel();
    model.pending = { ...model.pending, rows: [], error: "تعذّر الاتصال" };
    model.stores = { ...model.stores, rows: [], error: "تعذّر الاتصال" };
    renderApp(model);
    const strip = screen.getByRole("region", { name: "أرقام اليوم" });
    for (const link of within(strip).getAllByRole("link")) {
      expect(link.textContent).toContain("—");
      expect(link.textContent).not.toContain("0");
    }
    expect(region(PENDING).querySelector("h2 + span")?.textContent).toBe("");
    expect(region(ENDING).querySelector("h2 + span")?.textContent).toBe("");
  });

  it("shows an error with retry", () => {
    const model = tasksModel();
    model.pending = { ...model.pending, rows: [], error: "تعذّر الاتصال" };
    const { controller } = renderApp(model);
    const refresh = vi.spyOn(controller, "refresh").mockImplementation(() => undefined);
    const block = region(PENDING);
    expect(within(block).getByRole("alert")).toBeTruthy();
    fireEvent.click(within(block).getByRole("button", { name: "إعادة المحاولة" }));
    expect(refresh).toHaveBeenCalledOnce();
  });
});

describe("support caller", () => {
  it("sees every row and no action buttons", () => {
    renderApp(tasksModel("support"));
    expect(within(region(PENDING)).getByText("بقالة الزاوية")).toBeTruthy();
    expect(within(region(ENDING)).getByText("متجر انتهى")).toBeTruthy();
    expect(within(region(ENDING)).getByText("متجر ينتهي قريبًا")).toBeTruthy();
    expect(within(region(PENDING)).queryAllByRole("button")).toHaveLength(0);
    expect(within(region(ENDING)).queryAllByRole("button")).toHaveLength(0);
  });
});

describe("versions panel", () => {
  it("shows both channels from a fresh cache, each with its APK link", async () => {
    const at = Date.parse("2026-11-20T10:00:00Z");
    localStorage.setItem(
      "sadad.versions",
      JSON.stringify({
        at: Date.now(),
        v: {
          client: { version: "1.4.2", at, url: "https://example.test/client.apk" },
          team: { version: "dev-136-04562fe", at, url: "https://example.test/team.apk" },
        },
      }),
    );
    renderApp(tasksModel());
    const panel = region("آخر نسخة من التطبيق");
    await within(panel).findByText("1.4.2");
    await within(panel).findByText("dev-136-04562fe");
    const links = within(panel).getAllByRole("link", { name: /تنزيل APK/ });
    expect(links.map((link) => link.getAttribute("href"))).toEqual([
      "https://example.test/client.apk",
      "https://example.test/team.apk",
    ]);
  });
});
