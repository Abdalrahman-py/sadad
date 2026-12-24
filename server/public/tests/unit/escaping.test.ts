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
  it("صفحة المتجر renders a store name with markup as text", () => {
    const model: Model = loadedModel("admin", HOSTILE);
    model.screen = "store";
    model.secret = { storeId: 7, username: "corner-shop", password: "K7M2QX" };
    const { container } = renderApp(model);
    expect(container.querySelector("h2")?.textContent).toBe(HOSTILE);
    // The revoked device's reason carries the text into the activity feed.
    expect(container.textContent).toContain(`السبب: ${HOSTILE}`);
    expectInert(container);
  });
  it("الأجهزة renders a device label with markup as text", () => {
    const model: Model = loadedModel("admin", HOSTILE);
    model.screen = "store";
    if (model.store) model.store.tab = "devices";
    const { container } = renderApp(model);
    const label = [...container.querySelectorAll("table td")].find((cell) =>
      cell.textContent?.startsWith(HOSTILE),
    );
    expect(label).toBeTruthy();
    expectInert(container);
  });
  it("سجل الإدارة renders an audit reason with markup as text", () => {
    const model: Model = loadedModel("admin", HOSTILE);
    model.screen = "audit";
    const { container } = renderApp(model);
    // The store's name, then the reason.
    const cells = [...container.querySelectorAll("table td")].map((cell) => cell.textContent);
    expect(cells.filter((text) => text?.includes(HOSTILE))).toHaveLength(2);
    expectInert(container);
  });
});
