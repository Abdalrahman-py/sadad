import { cleanup, screen, within } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import type { Screen, StoreTab } from "../../src/model";
import { loadedModel, renderApp } from "./support";

afterEach(cleanup);

const BANNER = "حساب الدعم الفني يرى كل شيء ولا يغيّر شيئًا. أزرار التعديل مخفية.";
const SCREENS: Screen[] = ["tasks", "stores", "store", "create", "audit"];

function renderShell(role: "admin" | "support", name: Screen) {
  const model = loadedModel(role);
  model.screen = name;
  return renderApp(model);
}

describe("role-aware shell", () => {
  for (const name of SCREENS) {
    it(`shows an admin the create-store link and no banner (${name})`, () => {
      renderShell("admin", name);
      expect(screen.getAllByRole("link", { name: "إنشاء متجر" }).length).toBeGreaterThan(0);
      expect(screen.queryByText(BANNER)).toBeNull();
    });

    it(`shows a support user the read-only banner and no write control (${name})`, () => {
      const { container } = renderShell("support", name);
      expect(screen.getByText(BANNER)).toBeTruthy();
      expect(screen.queryByRole("link", { name: "إنشاء متجر" })).toBeNull();
      expect(container.querySelector('a[href="#/create"]')).toBeNull();
      expect(container.querySelectorAll('button[type="submit"], form')).toHaveLength(0);
    });
  }
});

function renderTab(role: "admin" | "support", tab: StoreTab) {
  const model = loadedModel(role);
  model.screen = "store";
  if (model.store) model.store.tab = tab;
  return renderApp(model);
}

// Each screen's write controls come back as real tests when its ticket ports it to React.
describe("role-aware screens", () => {
  it("المهام: admin approves and rejects devices, support sees neither", () => {
    renderShell("admin", "tasks");
    const pending = screen.getByRole("region", { name: "أجهزة تنتظر الاعتماد" });
    expect(within(pending).getByRole("button", { name: "اعتماد" })).toBeTruthy();
    expect(within(pending).getByRole("button", { name: "رفض" })).toBeTruthy();
    cleanup();

    renderShell("support", "tasks");
    const readOnly = screen.getByRole("region", { name: "أجهزة تنتظر الاعتماد" });
    expect(within(readOnly).getByText("بقالة الزاوية")).toBeTruthy();
    expect(within(readOnly).queryByRole("button", { name: "اعتماد" })).toBeNull();
    expect(within(readOnly).queryByRole("button", { name: "رفض" })).toBeNull();
  });
  it("المتاجر: admin sees إنشاء متجر and each row's menu, support sees neither", () => {
    renderShell("admin", "stores");
    const head = screen.getByRole("heading", { level: 1, name: "المتاجر" }).closest("header");
    if (!head) throw new Error("no sheet header");
    expect(within(head).getByRole("link", { name: "إنشاء متجر" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "إجراءات بقالة الزاوية" })).toBeTruthy();
    cleanup();

    renderShell("support", "stores");
    expect(screen.getByRole("link", { name: "بقالة الزاوية" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: "إجراءات بقالة الزاوية" })).toBeNull();
  });
  it("الأجهزة: admin approves and rejects, support does not", () => {
    renderTab("admin", "devices");
    const table = screen.getByRole("table");
    expect(within(table).getByRole("button", { name: "اعتماد" })).toBeTruthy();
    expect(within(table).getByRole("button", { name: "رفض" })).toBeTruthy();
    cleanup();

    renderTab("support", "devices");
    const readOnly = screen.getByRole("table");
    expect(within(readOnly).getByText("Pixel")).toBeTruthy();
    expect(within(readOnly).queryAllByRole("button")).toHaveLength(0);
  });
  it("الإعدادات: admin edits, support reads a disabled form with no account actions", () => {
    renderTab("admin", "permissions");
    expect(screen.getByRole("button", { name: "حفظ التغييرات" })).toBeTruthy();
    expect((screen.getByLabelText("اسم المتجر") as HTMLInputElement).disabled).toBe(false);
    cleanup();

    renderTab("support", "permissions");
    expect((screen.getByLabelText("اسم المتجر") as HTMLInputElement).disabled).toBe(true);
    expect(screen.queryByRole("button", { name: "حفظ التغييرات" })).toBeNull();
    expect(screen.queryByRole("region", { name: "إجراءات حساسة" })).toBeNull();
  });
  it("الاشتراك: admin activates by days, support does not", () => {
    renderTab("admin", "subscription");
    expect(screen.getByRole("button", { name: "تفعيل بعدد الأيام" })).toBeTruthy();
    cleanup();

    renderTab("support", "subscription");
    expect(screen.queryByRole("button", { name: "تفعيل بعدد الأيام" })).toBeNull();
    expect(screen.getByText("تعديل الاشتراك للإدارة فقط.")).toBeTruthy();
  });
  it("الاسترداد: admin sees the form, support reads there is nothing to submit", () => {
    renderTab("admin", "recovery");
    expect(screen.getByLabelText("الهاتف القديم")).toBeTruthy();
    expect(screen.getByRole("button", { name: "التالي" })).toBeTruthy();
    cleanup();

    renderTab("support", "recovery");
    expect(screen.queryByLabelText("الهاتف القديم")).toBeNull();
    expect(screen.queryByRole("button", { name: "التالي" })).toBeNull();
    expect(screen.getByText("اعتماد الاسترداد للإدارة فقط.")).toBeTruthy();
  });
  it("سجل الإدارة: admin and support read the same log", () => {
    for (const role of ["admin", "support"] as const) {
      renderShell(role, "audit");
      expect(within(screen.getByRole("table")).getByText("اعتماد هاتف")).toBeTruthy();
      cleanup();
    }
  });
  it("إنشاء متجر: admin gets the form, support never reaches it", () => {
    const admin = loadedModel("admin");
    admin.screen = "create";
    renderApp(admin);
    expect(screen.getByRole("button", { name: "إنشاء المتجر" })).toBeTruthy();
    cleanup();

    const support = loadedModel("support");
    support.screen = "create";
    renderApp(support);
    expect(screen.queryByRole("button", { name: "إنشاء المتجر" })).toBeNull();
    expect(screen.getByText(/هذا القسم للإدارة فقط/)).toBeTruthy();
  });
});
