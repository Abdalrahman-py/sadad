import { cleanup } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import type { Model } from "../../src/model";
import { storeRow } from "../data";
import { loadedModel, renderApp } from "./support";

const HOSTILE = '<img src=x onerror="globalThis.__xss = true">';

afterEach(() => {
  cleanup();
  delete (globalThis as { __xss?: boolean }).__xss;
});

function expectInert(root: HTMLElement) {
  // Only the brand logo is an image; the hostile text made none.
  for (const img of root.querySelectorAll("img")) expect(img.getAttribute("src")).not.toBe("x");
  expect(root.querySelectorAll("[onerror]")).toHaveLength(0);
  expect(root.textContent).toContain(HOSTILE);
  expect((globalThis as { __xss?: boolean }).__xss).toBeUndefined();
}

describe("untrusted text in the shell", () => {
  it("renders a caller email with markup as text in the user row", () => {
    const model = loadedModel("admin");
    if (model.caller) model.caller = { ...model.caller, email: HOSTILE };
    const { container } = renderApp(model);
    expectInert(container);
  });

  it("renders a store name with markup as text in the breadcrumbs", () => {
    const model: Model = loadedModel("admin", HOSTILE);
    model.screen = "store";
    const { container } = renderApp(model);
    const crumbs = container.querySelector('nav[aria-label="المسار"]');
    expect(crumbs?.textContent).toContain(HOSTILE);
    expectInert(container);
  });
});

// Each screen's untrusted text comes back as a real test when its ticket ports it to React.
describe("untrusted text on screens", () => {
  it("المهام renders a store name with markup as text", () => {
    const model: Model = loadedModel("admin", HOSTILE);
    model.screen = "tasks";
    const ended = { ...storeRow(HOSTILE), id: 8, subscriptionRemainingMs: -86_400_000 };
    model.stores = { ...model.stores, rows: [...model.stores.rows, ended] };
    const { container } = renderApp(model);
    expect(container.querySelector('a[href="#/stores/8/subscription"]')?.textContent).toBe(HOSTILE);
    expectInert(container);
  });
  it("المتاجر renders a store name with markup as text", () => {
    const model: Model = loadedModel("admin", HOSTILE);
    model.screen = "stores";
    const { container } = renderApp(model);
    expect(container.querySelector('table a[href="#/stores/7"]')?.textContent).toBe(HOSTILE);
    expectInert(container);
  });
  it.todo("صفحة المتجر renders a store name with markup as text (ticket 194)");
  it.todo("الأجهزة renders a device label with markup as text (ticket 194)");
  it.todo("سجل الإدارة renders an audit reason with markup as text (ticket 196)");
});
