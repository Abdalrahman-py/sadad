import { cleanup, screen, within } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import type { Screen } from "../../src/model";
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
  it.todo("الأجهزة: admin approves and rejects, support does not (ticket 194)");
  it.todo(
    "الإعدادات: admin edits, support reads a disabled form with no account actions (ticket 194)",
  );
  it.todo("الاشتراك: admin activates by days, support does not (ticket 194)");
  it.todo("الاسترداد: admin approves a recovery, support does not (ticket 195)");
  it.todo("إنشاء متجر: admin submits the form, support never reaches it (ticket 195)");
});
