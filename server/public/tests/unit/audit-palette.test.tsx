import { cleanup, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { Model } from "../../src/model";
import { auditEvent, storeRow } from "../data";
import { loadedModel, renderApp } from "./support";

beforeEach(() => {
  window.location.hash = "#/tasks";
});
afterEach(() => {
  cleanup();
  vi.useRealTimers();
});

function auditModel(): Model {
  const model = loadedModel("admin");
  model.screen = "audit";
  return model;
}

/** The text of each cell in the log's first row. */
const firstRow = () =>
  within(screen.getAllByRole("row")[1] as HTMLElement)
    .getAllByRole("cell")
    .map((cell) => cell.textContent);

describe("admin log", () => {
  it("names the store and says who did what, when and why", () => {
    const model = auditModel();
    const at = new Date(Date.now() - 2 * 3_600_000).toISOString();
    model.audit.rows = [{ ...auditEvent("اعتماد الهاتف الجديد"), createdAt: at }];
    renderApp(model);
    expect(screen.getAllByRole("columnheader").map((head) => head.textContent)).toEqual([
      "الوقت",
      "من",
      "الإجراء",
      "المتجر",
      "السبب",
    ]);
    const cells = firstRow();
    expect(cells[0]).toBe("منذ ساعتين");
    expect(screen.getByText("منذ ساعتين").getAttribute("title")).toBeTruthy();
    expect(cells[1]).toBe("admin@sadad.test");
    expect(cells[2]).toContain("اعتماد هاتف");
    expect(cells[3]).toContain("بقالة الزاوية");
    expect(cells[4]).toContain("اعتماد الهاتف الجديد");
  });

  it("shows a dash for an empty reason and the number of a store that is not loaded", () => {
    const model = auditModel();
    model.audit.rows = [{ ...auditEvent(""), storeId: 99 }];
    renderApp(model);
    const cells = firstRow();
    expect(cells[3]).toContain("99");
    expect(cells[4]).toContain("—");
  });

  it("switches the source from the type filter, which counts what is loaded", async () => {
    const model = auditModel();
    model.audit.next = "more";
    const { controller } = renderApp(model);
    const setSource = vi.spyOn(controller, "setAuditSource").mockImplementation(() => undefined);
    const filter = screen.getByRole("button", { name: /النوع: تعديلات/ });
    // One row is loaded and the server has more: a floor, never a false total.
    expect(filter.textContent).toContain("1+");
    fireEvent.click(filter);
    fireEvent.click(await screen.findByRole("menuitemradio", { name: "قراءات الدفتر" }));
    expect(setSource).toHaveBeenCalledWith("access");
    await waitFor(() => expect(screen.queryByRole("menu")).toBeNull());
  });

  it("shows no count on a later page, where it would be only that page's", () => {
    const model = auditModel();
    model.audit.cursors = [undefined, "page-2"];
    renderApp(model);
    expect(screen.getByRole("button", { name: "النوع: تعديلات" })).toBeTruthy();
  });

  it("retries the page that failed, not the first one", () => {
    const model = auditModel();
    model.audit = { ...model.audit, cursors: [undefined, "page-2"], rows: [], error: "تعذّر" };
    const { controller } = renderApp(model);
    const refresh = vi.spyOn(controller, "refresh").mockImplementation(() => undefined);
    fireEvent.click(screen.getByRole("button", { name: "إعادة المحاولة" }));
    expect(refresh).toHaveBeenCalled();
  });

  it("pages through older events", () => {
    const model = auditModel();
    model.audit.next = "more";
    const { controller } = renderApp(model);
    const page = vi.spyOn(controller, "pageAudit").mockImplementation(() => undefined);
    fireEvent.click(screen.getByRole("button", { name: "التالي" }));
    expect(page).toHaveBeenCalledWith("next");
    expect((screen.getByRole("button", { name: "السابق" }) as HTMLButtonElement).disabled).toBe(
      true,
    );
  });
});

const HOSTILE = '<img src=x onerror="globalThis.__xss = true">';

function shopsModel(role: "admin" | "support" = "admin"): Model {
  const model = loadedModel(role);
  model.stores.rows = [
    { ...storeRow("بقالة الأمل"), id: 1, username: "amal-grocery" },
    { ...storeRow("مخبز النور"), id: 2, username: "noor-bakery", status: "suspended" },
  ];
  return model;
}

const palette = () => screen.queryByRole("dialog", { name: "بحث وأوامر" });
const input = () => screen.getByRole("combobox");
const options = () => within(screen.getByRole("listbox")).queryAllByRole("option");
const selected = () =>
  options().find((option) => option.getAttribute("aria-selected") === "true")?.textContent;

async function openPalette() {
  fireEvent.click(screen.getByRole("button", { name: /ابحث عن متجر أو انتقل/ }));
  await screen.findByRole("dialog", { name: "بحث وأوامر" });
}

describe("command palette", () => {
  it("opens from the header button and from the sidebar icon", async () => {
    renderApp(shopsModel());
    await openPalette();
    fireEvent.keyDown(input(), { key: "Escape" });
    await waitFor(() => expect(palette()).toBeNull());
    fireEvent.click(screen.getByRole("button", { name: "بحث" }));
    expect(await screen.findByRole("dialog", { name: "بحث وأوامر" })).toBeTruthy();
  });

  it("lists the pages first, without create for support", async () => {
    renderApp(shopsModel("support"));
    await openPalette();
    expect(options().map((option) => option.textContent)).toEqual([
      "المهامG ثم T",
      "المتاجرG ثم S",
      "سجل الإدارةG ثم A",
      "المتاجر التي تنتهي قريبًا",
      "المتاجر المنتهية",
    ]);
  });

  it("finds a store by name or username, with its status", async () => {
    renderApp(shopsModel());
    await openPalette();
    fireEvent.change(input(), { target: { value: "النور" } });
    expect(options().map((option) => option.textContent)).toEqual(["مخبز النورnoor-bakeryمجمّد"]);
    fireEvent.change(input(), { target: { value: "AMAL" } });
    expect(options()[0]?.textContent).toContain("بقالة الأمل");
    fireEvent.change(input(), { target: { value: "سجل" } });
    expect(options()[0]?.textContent).toContain("سجل الإدارة");
    fireEvent.change(input(), { target: { value: "zzz" } });
    expect(options()).toHaveLength(0);
    expect(screen.getByText("لا نتائج")).toBeTruthy();
  });

  it("finds a username typed with capitals", async () => {
    const model = shopsModel();
    model.stores.rows = [{ ...storeRow("بقالة الأمل"), username: "Amal-Shop" }];
    renderApp(model);
    await openPalette();
    fireEvent.change(input(), { target: { value: "amal-shop" } });
    expect(options()[0]?.textContent).toContain("Amal-Shop");
  });

  it.each([
    [{ loading: true }, "المتاجر قيد التحميل"],
    [{ complete: false }, "لم تُحمَّل كل المتاجر"],
  ])("does not claim a store is missing when the list is not whole (%o)", async (state, text) => {
    const model = shopsModel();
    model.stores = { ...model.stores, rows: [], ...state };
    renderApp(model);
    await openPalette();
    fireEvent.change(input(), { target: { value: "زاوية" } });
    expect(screen.getByText(text)).toBeTruthy();
    expect(screen.queryByText("لا نتائج")).toBeNull();
  });

  it("moves with the arrows, opens with Enter and closes", async () => {
    renderApp(shopsModel());
    await openPalette();
    await waitFor(() => expect(selected()).toContain("المهام"));
    fireEvent.keyDown(input(), { key: "ArrowDown" });
    fireEvent.keyDown(input(), { key: "ArrowDown" });
    expect(selected()).toContain("إنشاء متجر");
    fireEvent.keyDown(input(), { key: "ArrowUp" });
    expect(selected()).toContain("المتاجر");
    fireEvent.keyDown(input(), { key: "Enter" });
    expect(window.location.hash).toBe("#/stores");
    await waitFor(() => expect(palette()).toBeNull());
  });

  it("opens the stores that end soon through the store filter", async () => {
    const { controller } = renderApp(shopsModel());
    await openPalette();
    fireEvent.click(screen.getByRole("option", { name: /تنتهي قريبًا/ }));
    expect(controller.model.stores.filter).toBe("soon");
    expect(window.location.hash).toBe("#/stores");
  });

  it("keeps a hostile store name as text", async () => {
    const model = shopsModel();
    model.stores.rows = [storeRow(HOSTILE)];
    renderApp(model);
    await openPalette();
    fireEvent.change(input(), { target: { value: "corner" } });
    expect(options()[0]?.textContent).toContain(HOSTILE);
    expect(document.querySelector("[onerror]")).toBeNull();
  });
});

describe("shortcuts", () => {
  const press = (key: string, init: KeyboardEventInit = {}, target: Element = document.body) =>
    fireEvent.keyDown(target, { key, ...init });

  it.each([
    ["Ctrl+K", "k", { ctrlKey: true }],
    ["Cmd+K", "k", { metaKey: true }],
    ["/", "/", {}],
    ["Ctrl+K on an Arabic keyboard", "ن", { code: "KeyK", ctrlKey: true }],
  ])("%s opens the palette", async (_name, key, init) => {
    renderApp(shopsModel());
    press(key, init);
    expect(await screen.findByRole("dialog", { name: "بحث وأوامر" })).toBeTruthy();
  });

  it("leaves / and the letters to a field that is being typed in, but not Ctrl+K", async () => {
    const model = shopsModel();
    model.screen = "create";
    renderApp(model);
    const field = screen.getByLabelText("اسم المتجر");
    press("/", {}, field);
    press("c", {}, field);
    press("g", {}, field);
    press("s", {}, field);
    expect(palette()).toBeNull();
    expect(window.location.hash).toBe("#/tasks");
    press("k", { ctrlKey: true }, field);
    expect(await screen.findByRole("dialog", { name: "بحث وأوامر" })).toBeTruthy();
  });

  it("goes to a section with G then its letter, within 1.2 seconds only", () => {
    vi.useFakeTimers({ toFake: ["Date"] });
    renderApp(shopsModel());
    press("g");
    vi.setSystemTime(Date.now() + 1_100);
    press("s");
    expect(window.location.hash).toBe("#/stores");
    press("g");
    vi.setSystemTime(Date.now() + 1_300);
    press("a");
    expect(window.location.hash).toBe("#/stores");
    press("ل", { code: "KeyG" });
    press("ش", { code: "KeyA" });
    expect(window.location.hash).toBe("#/audit");
  });

  it("creates with C for an admin only", () => {
    renderApp(shopsModel("support"));
    press("c");
    expect(window.location.hash).toBe("#/tasks");
    cleanup();
    renderApp(shopsModel());
    press("c", { ctrlKey: true });
    expect(window.location.hash).toBe("#/tasks");
    press("c");
    expect(window.location.hash).toBe("#/create");
  });

  it("does not leave a password that is shown once", async () => {
    const model = shopsModel();
    model.screen = "store";
    model.secret = { storeId: 7, username: "corner-shop", password: "K7M2QX" };
    renderApp(model);
    press("c");
    press("g");
    press("t");
    press("g");
    press("a");
    expect(window.location.hash).toBe("#/tasks");
    // Enter in the palette would leave the page too.
    press("/");
    press("k", { ctrlKey: true });
    await new Promise((resolve) => setTimeout(resolve, 100));
    expect(palette()).toBeNull();
    cleanup();

    const created = shopsModel();
    created.screen = "create";
    created.create.done = { storeId: 7, name: "بقالة", username: "corner", password: "K7M2QX" };
    renderApp(created);
    press("g");
    press("a");
    expect(window.location.hash).toBe("#/tasks");
  });

  it("works again on the next screen after a store was created", () => {
    const model = shopsModel();
    model.create.done = { storeId: 7, name: "بقالة", username: "corner", password: "K7M2QX" };
    renderApp(model);
    press("g");
    press("s");
    expect(window.location.hash).toBe("#/stores");
  });

  it("does nothing while a dialog is open", () => {
    const model = shopsModel();
    model.dialog = {
      kind: "confirm",
      title: "تأكيد",
      description: "",
      confirm: "تأكيد",
      error: "",
      busy: false,
      run: async () => undefined,
    };
    renderApp(model);
    // fireEvent returns false when the default was prevented: the browser must not take Ctrl+K.
    expect(press("k", { ctrlKey: true })).toBe(false);
    press("/");
    press("c");
    press("g");
    press("s");
    expect(palette()).toBeNull();
    expect(window.location.hash).toBe("#/tasks");
  });

  it("still works while a notice is showing", () => {
    const model = shopsModel();
    model.notice = { text: "تم.", error: false, id: 1 };
    renderApp(model);
    press("c");
    expect(window.location.hash).toBe("#/create");
  });

  it("shows each section's keys in its tooltip", () => {
    renderApp(shopsModel());
    const title = (name: RegExp) =>
      screen.getAllByRole("link", { name }).map((link) => link.getAttribute("title"));
    expect(title(/^المهام/)).toContain("المهام · G ثم T");
    expect(title(/^المتاجر$/)).toContain("المتاجر · G ثم S");
    expect(title(/^إنشاء متجر$/)).toContain("إنشاء متجر · C");
    expect(title(/^سجل الإدارة$/)).toContain("سجل الإدارة · G ثم A");
  });
});
