import { act, cleanup, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { StoreRow } from "../../src/api";
import { DAY_MS } from "../../src/format";
import type { Model } from "../../src/model";
import { detail, storeRow } from "../data";
import { loadedModel, renderApp } from "./support";

/** A store `left` days from its end (negative: already ended), with `contacts` customers. */
const timed = (id: number, name: string, left: number, contacts = 1): StoreRow => {
  const base = storeRow(name);
  return {
    ...base,
    id,
    username: `shop-${id}`,
    subscriptionRemainingMs: left * DAY_MS,
    subscriptionExpiresAt: Date.now() + left * DAY_MS,
    pendingDevices: 0,
    summary: { ...base.summary, storeId: id, activeContacts: contacts },
  };
};

const ROWS: StoreRow[] = [
  timed(1, "متجر نشط", 40, 3),
  timed(2, "متجر ينتهي قريبًا", 3, 9),
  timed(3, "متجر منتهٍ", -2, 1),
  { ...timed(4, "متجر مجمّد", 30, 2), status: "suspended" },
  { ...timed(5, "متجر مؤرشف", 50, 0), archived: true },
  {
    ...timed(6, "متجر دائم", 0, 5),
    subscriptionMode: "permanent",
    subscriptionRemainingMs: null,
    subscriptionExpiresAt: null,
  },
];

function storesModel(role: "admin" | "support" = "admin"): Model {
  const model = loadedModel(role);
  model.screen = "stores";
  model.stores = { ...model.stores, rows: ROWS };
  return model;
}

const table = () => screen.getByRole("table");
/** Store names in table order. */
const names = () =>
  within(table())
    .getAllByRole("row")
    .slice(1)
    .map((row) => within(row).getAllByRole("link")[0]?.textContent);

let writeText: ReturnType<typeof vi.fn>;

beforeEach(() => {
  window.location.hash = "#/stores";
  writeText = vi.fn(() => Promise.resolve());
  Object.defineProperty(navigator, "clipboard", { value: { writeText }, configurable: true });
});
afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

describe("status filter", () => {
  it("lists the six filters with counts and shows the current one on its button", async () => {
    const model = storesModel();
    model.stores.filter = "soon";
    const { controller } = renderApp(model);
    const button = screen.getByRole("button", { name: /الحالة: تنتهي قريبًا/ });
    expect(button.textContent).toContain("1");
    fireEvent.click(button);
    const items = await screen.findAllByRole("menuitemradio");
    expect(items.map((item) => item.textContent)).toEqual([
      "الكل5",
      "نشطة4",
      "تنتهي قريبًا1",
      "منتهية1",
      "مجمّدة1",
      "مؤرشفة1",
    ]);
    expect(items[2]?.getAttribute("aria-checked")).toBe("true");
    fireEvent.click(screen.getByRole("menuitemradio", { name: /مؤرشفة/ }));
    expect(controller.model.stores.filter).toBe("archived");
    expect(await screen.findByRole("button", { name: /الحالة: مؤرشفة/ })).toBeTruthy();
  });

  it("shows the visible count and only the filtered rows", () => {
    const model = storesModel();
    model.stores.filter = "archived";
    renderApp(model);
    expect(screen.getByText("متجر واحد")).toBeTruthy();
    expect(names()).toEqual(["متجر مؤرشف"]);
  });

  it("says when a filter has no stores", () => {
    const model = storesModel();
    model.stores = { ...model.stores, rows: [timed(1, "متجر نشط", 40)], filter: "suspended" };
    renderApp(model);
    expect(screen.getByText("لا متاجر بهذه الحالة")).toBeTruthy();
    expect(screen.queryByRole("table")).toBeNull();
  });
});

describe("status marks", () => {
  it("gives each status its dot colour and word", () => {
    const model = storesModel();
    model.stores.rows = [...ROWS, { ...timed(7, "متجر موقوف", 10), subscriptionMode: "paused" }];
    renderApp(model);
    const mark = (name: string) => {
      const row = within(table()).getByRole("link", { name }).closest("tr") as HTMLElement;
      const dot = row.querySelector("[data-tone]");
      return [dot?.getAttribute("data-tone"), dot?.parentElement?.textContent];
    };
    expect(mark("متجر نشط")).toEqual(["green", "نشط"]);
    expect(mark("متجر دائم")).toEqual(["green", "نشط، دائم"]);
    expect(mark("متجر ينتهي قريبًا")).toEqual(["amber", "ينتهي قريبًا"]);
    expect(mark("متجر منتهٍ")).toEqual(["red", "منتهي"]);
    expect(mark("متجر مجمّد")).toEqual(["blue", "مجمّد"]);
    expect(mark("متجر موقوف")).toEqual(["grey", "موقوف"]);
  });

  it("stamps an archived row in the مؤرشفة filter", () => {
    const model = storesModel();
    model.stores.filter = "archived";
    renderApp(model);
    const row = within(table()).getByRole("link", { name: "متجر مؤرشف" }).closest("tr");
    expect(row?.getAttribute("data-archived")).toBe("true");
    expect(row?.querySelector("[data-tone]")?.getAttribute("data-tone")).toBe("grey");
  });
});

describe("sorting", () => {
  it("sorts by days left ascending with permanent last, then descending", () => {
    renderApp(storesModel());
    const header = () => screen.getByRole("columnheader", { name: /الأيام المتبقية/ });
    expect(header().getAttribute("aria-sort")).toBe("none");
    fireEvent.click(within(header()).getByRole("button"));
    expect(header().getAttribute("aria-sort")).toBe("ascending");
    expect(names()).toEqual([
      "متجر منتهٍ",
      "متجر ينتهي قريبًا",
      "متجر مجمّد",
      "متجر نشط",
      "متجر دائم",
    ]);
    fireEvent.click(within(header()).getByRole("button"));
    expect(header().getAttribute("aria-sort")).toBe("descending");
    expect(names()).toEqual([
      "متجر دائم",
      "متجر نشط",
      "متجر مجمّد",
      "متجر ينتهي قريبًا",
      "متجر منتهٍ",
    ]);
  });

  it("sorts by customers and moves aria-sort to the new column", () => {
    renderApp(storesModel());
    const days = screen.getByRole("columnheader", { name: /الأيام المتبقية/ });
    fireEvent.click(within(days).getByRole("button"));
    const customers = screen.getByRole("columnheader", { name: "الزبائن" });
    fireEvent.click(within(customers).getByRole("button"));
    expect(customers.getAttribute("aria-sort")).toBe("ascending");
    expect(days.getAttribute("aria-sort")).toBe("none");
    expect(names()[0]).toBe("متجر منتهٍ");
  });
});

describe("row menu", () => {
  const openMenu = async (name: string) => {
    fireEvent.click(screen.getByRole("button", { name: `إجراءات ${name}` }));
    return screen.findByRole("menu");
  };

  it("extends 30 days without opening the row", async () => {
    const { controller } = renderApp(storesModel());
    const extend = vi.spyOn(controller, "quickExtend").mockImplementation(async () => undefined);
    const menu = await openMenu("متجر ينتهي قريبًا");
    fireEvent.click(within(menu).getByRole("menuitem", { name: /تمديد 30 يومًا/ }));
    expect(extend).toHaveBeenCalledWith(ROWS[1], 30);
    expect(window.location.hash).toBe("#/stores");
  });

  it("offers no extension on a permanent store", async () => {
    renderApp(storesModel());
    const menu = await openMenu("متجر دائم");
    expect(within(menu).queryByRole("menuitem", { name: /تمديد/ })).toBeNull();
  });

  it("opens the store route", async () => {
    renderApp(storesModel());
    const menu = await openMenu("متجر نشط");
    fireEvent.click(within(menu).getByRole("menuitem", { name: /فتح المتجر/ }));
    expect(window.location.hash).toBe("#/stores/1");
  });

  it("copies the username", async () => {
    renderApp(storesModel());
    const menu = await openMenu("متجر نشط");
    fireEvent.click(within(menu).getByRole("menuitem", { name: /نسخ اسم المستخدم/ }));
    expect(writeText).toHaveBeenCalledWith("shop-1");
    expect(window.location.hash).toBe("#/stores");
  });

  it("asks for a temporary password once the store page has loaded", async () => {
    const { controller } = renderApp(storesModel());
    const reset = vi.spyOn(controller, "resetPassword").mockImplementation(() => undefined);
    const menu = await openMenu("متجر نشط");
    fireEvent.click(within(menu).getByRole("menuitem", { name: /كلمة مرور مؤقتة/ }));
    expect(window.location.hash).toBe("#/stores/1");
    const loaded = detail("متجر نشط");
    act(() => {
      controller.model = {
        ...controller.model,
        screen: "store",
        store: controller.model.store && {
          ...controller.model.store,
          id: 1,
          loading: true,
          detail: null,
        },
      };
      // biome-ignore lint/suspicious/noExplicitAny: the test publishes a model like the controller's set.
      (controller as any).set({});
    });
    expect(reset).not.toHaveBeenCalled();
    act(() => {
      // biome-ignore lint/suspicious/noExplicitAny: as above.
      (controller as any).set({
        store: {
          ...controller.model.store,
          id: 1,
          loading: false,
          detail: { ...loaded, store: { ...loaded.store, id: 1 } },
        },
      });
    });
    expect(reset).toHaveBeenCalledTimes(1);
  });

  it("is absent for a support caller, with no write items", () => {
    renderApp(storesModel("support"));
    expect(screen.queryByRole("button", { name: /^إجراءات/ })).toBeNull();
    expect(screen.queryByRole("link", { name: "إنشاء متجر" })).toBeNull();
  });
});

describe("copy button", () => {
  it("writes the username to the clipboard without opening the row", async () => {
    renderApp(storesModel());
    fireEvent.click(screen.getByRole("button", { name: "نسخ اسم المستخدم shop-1" }));
    expect(writeText).toHaveBeenCalledWith("shop-1");
    expect(window.location.hash).toBe("#/stores");
    await screen.findByRole("button", { name: "نُسخ" });
  });

  it("survives a rejected clipboard", async () => {
    writeText.mockImplementation(() => Promise.reject(new Error("denied")));
    renderApp(storesModel());
    fireEvent.click(screen.getByRole("button", { name: "نسخ اسم المستخدم shop-1" }));
    await screen.findByRole("button", { name: "تعذّر النسخ" });
    expect(screen.getByRole("table")).toBeTruthy();
  });
});

describe("row", () => {
  it("opens the store page when clicked", () => {
    renderApp(storesModel());
    const row = within(table()).getByRole("link", { name: "متجر نشط" }).closest("tr");
    if (!row) throw new Error("no row");
    fireEvent.click(row);
    expect(window.location.hash).toBe("#/stores/1");
  });
});

describe("data states", () => {
  it("shows the skeleton on the first load", () => {
    const model = storesModel();
    model.stores = { ...model.stores, rows: [], loading: true };
    renderApp(model);
    expect(screen.getByRole("status", { name: "جارٍ التحميل" })).toBeTruthy();
  });

  it("shows the error line with retry", async () => {
    const model = storesModel();
    model.stores = { ...model.stores, rows: [], error: "تعذّر" };
    const { controller } = renderApp(model);
    const refresh = vi.spyOn(controller, "refresh").mockImplementation(() => undefined);
    const block = screen.getByRole("alert");
    fireEvent.click(within(block).getByRole("button", { name: "إعادة المحاولة" }));
    await waitFor(() => expect(refresh).toHaveBeenCalled());
  });
});
