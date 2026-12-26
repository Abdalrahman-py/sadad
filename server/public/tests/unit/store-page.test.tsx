import { act, cleanup, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { DAY_MS, fullDay } from "../../src/format";
import { type Model, STORE_TABS, type StoreTab } from "../../src/model";
import { RELEASES_URL } from "../../src/versions";
import { PENDING_ID, REVOKED_ID, STORE_ID } from "../data";
import { loadedModel, renderApp } from "./support";

const APK = "https://github.com/Abdalrahman-py/sadad/releases/download/v1.4.0/sadad-1.4.0.apk";
const ACTIVE_ID = "5e6f7a8b-9c0d-4e1f-8a2b-3c4d5e6f7a8b";

function storeModel(tab: StoreTab = "overview", role: "admin" | "support" = "admin"): Model {
  const model = loadedModel(role);
  model.screen = "store";
  if (model.store) model.store.tab = tab;
  return model;
}

/** Adds an approved device, last seen two hours ago. */
function withActiveDevice(model: Model): Model {
  const store = model.store;
  if (!store?.detail) throw new Error("no store");
  store.detail.installations.push({
    installationId: ACTIVE_ID,
    storeId: STORE_ID,
    generation: 3,
    label: "Galaxy",
    staffName: "سارة",
    permissions: {},
    status: "active",
    createdAt: "2026-10-17T08:00:00Z",
    approvedAt: "2026-10-17T08:05:00Z",
    approvedBy: "admin@sadad.test",
    revokedAt: null,
    reason: null,
    lastSeenAt: new Date(Date.now() - 2 * 3_600_000).toISOString(),
  });
  return model;
}

const rowOf = (text: string) => {
  const row = screen.getByText(text).closest("tr");
  if (!row) throw new Error(`no row for ${text}`);
  return row as HTMLElement;
};

let writeText: ReturnType<typeof vi.fn>;

beforeEach(() => {
  window.location.hash = `#/stores/${STORE_ID}`;
  writeText = vi.fn(() => Promise.resolve());
  Object.defineProperty(navigator, "clipboard", { value: { writeText }, configurable: true });
});
afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  localStorage.clear();
});

describe("tabs and rare tools", () => {
  it("shows four tabs; the rare tools are routes, not tabs", () => {
    expect(STORE_TABS).toEqual([
      "overview",
      "devices",
      "subscription",
      "recovery",
      "permissions",
      "ledger",
      "activity",
    ]);
    renderApp(storeModel());
    const nav = screen.getByRole("navigation", { name: "أقسام المتجر" });
    const tabs = within(nav).getAllByRole("link");
    expect(tabs.map((tab) => tab.getAttribute("href"))).toEqual([
      "#/stores/7/overview",
      "#/stores/7/devices",
      "#/stores/7/subscription",
      "#/stores/7/recovery",
    ]);
    expect(tabs[0]?.getAttribute("aria-current")).toBe("page");
    expect(tabs[1]?.textContent).toContain("0 من 2");
  });

  it("reaches the rare tools through the ⋯ menu", async () => {
    renderApp(storeModel());
    fireEvent.click(screen.getByRole("button", { name: "أدوات أخرى" }));
    const menu = await screen.findByRole("menu");
    expect(within(menu).getByText("أدوات أخرى")).toBeTruthy();
    const items = within(menu).getAllByRole("menuitem");
    expect(items.map((item) => [item.textContent, item.getAttribute("href")])).toEqual([
      ["الصلاحيات والحدود", "#/stores/7/permissions"],
      ["قراءة الدفتر", "#/stores/7/ledger"],
      ["سجل نشاط المتجر", "#/stores/7/activity"],
    ]);
  });

  it("swaps the tabs for a way back on a rare tool", () => {
    renderApp(storeModel("activity"));
    expect(screen.queryByRole("navigation", { name: "أقسام المتجر" })).toBeNull();
    expect(screen.getByRole("link", { name: "العودة إلى المتجر" }).getAttribute("href")).toBe(
      "#/stores/7",
    );
  });
});

describe("header", () => {
  it("shows the name, status chip with its word, username with copy, and creation date", async () => {
    renderApp(storeModel());
    const title = screen.getByRole("heading", { level: 2, name: "بقالة الزاوية" });
    const head = title.parentElement as HTMLElement;
    const chip = head.querySelector("[data-tone]");
    expect(chip?.getAttribute("data-tone")).toBe("green");
    expect(chip?.textContent).toBe("نشط");
    expect(chip?.className).toContain("h-[22px]");
    expect(chip?.className).toContain("rounded-[4px]");
    expect(chip?.className).toContain("bg-green");
    expect(chip?.querySelector("[data-tone]")).toBeNull();
    expect(screen.getByText(/أُنشئ في/).textContent).toContain(fullDay("2026-10-15T09:00:00Z"));
    fireEvent.click(screen.getByRole("button", { name: "نسخ اسم المستخدم" }));
    expect(writeText).toHaveBeenCalledWith("corner-shop");
    await screen.findByRole("button", { name: "نُسخ" });
  });

  it("gives an admin extend and temporary password; support gets neither", () => {
    const { controller } = renderApp(storeModel());
    const reset = vi.spyOn(controller, "resetPassword").mockImplementation(() => undefined);
    expect(screen.getByRole("button", { name: /تمديد 30 يومًا/ })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: /كلمة مرور مؤقتة/ }));
    expect(reset).toHaveBeenCalledTimes(1);
    cleanup();

    renderApp(storeModel("overview", "support"));
    expect(screen.queryByRole("button", { name: /تمديد/ })).toBeNull();
    expect(screen.queryByRole("button", { name: /كلمة مرور مؤقتة/ })).toBeNull();
    expect(screen.getByRole("button", { name: "أدوات أخرى" })).toBeTruthy();
  });

  it("offers no extend on a permanent store", () => {
    const model = storeModel();
    const store = model.store?.detail?.store;
    if (store) store.subscriptionMode = "permanent";
    renderApp(model);
    expect(screen.queryByRole("button", { name: /تمديد 30 يومًا/ })).toBeNull();
  });
});

describe("overview", () => {
  it("labels each ledger number", () => {
    renderApp(storeModel());
    const strip = screen.getByRole("region", { name: "بيانات الدفتر" });
    const items = within(strip)
      .getAllByRole("link")
      .map((link) => link.textContent);
    expect(items).toEqual([
      "زبائن نشطون4من 4 زبونًا مسجّلًا",
      "ديون مفتوحة2لم تُسدّد بالكامل",
      "لنا عند الزبائن125 ₪مجموع ما على الزبائن",
      "علينا للزبائن0 ₪رصيد دائن للزبائن",
    ]);
  });

  it("shows dashes when the ledger numbers are not known", () => {
    const model = storeModel();
    if (model.store) model.store.summary = null;
    renderApp(model);
    const strip = screen.getByRole("region", { name: "بيانات الدفتر" });
    expect(within(strip).getAllByText("—")).toHaveLength(4);
  });

  it("merges admin actions and device events newest first, with reasons", () => {
    renderApp(storeModel());
    const feed = screen.getByRole("region", { name: "آخر النشاط" });
    const items = within(feed).getAllByRole("listitem");
    expect(items.map((item) => item.querySelector("[data-what]")?.textContent)).toEqual([
      "اعتماد هاتف بواسطة admin@sadad.test",
      "Pixel يطلب الاعتماد",
      "أُلغي بقالة الزاوية",
      "أُضيف بقالة الزاوية (بقالة الزاوية)",
      "أُنشئ الحساب",
    ]);
    expect(items[0]?.textContent).toContain("السبب: اعتماد الهاتف الجديد");
    expect(items[2]?.textContent).toContain("السبب: بقالة الزاوية");
    expect(items[1]?.textContent).not.toContain("السبب");
    expect(within(feed).getByRole("link", { name: "السجل الكامل" }).getAttribute("href")).toBe(
      "#/stores/7/activity",
    );
  });

  it("shows at most six events", () => {
    const model = storeModel();
    const audit = model.store?.audit;
    if (!audit) throw new Error("no audit");
    audit.rows = [...Array(8).keys()].map((n) => ({ ...audit.rows[0], id: n }) as never);
    renderApp(model);
    const feed = screen.getByRole("region", { name: "آخر النشاط" });
    expect(within(feed).getAllByRole("listitem")).toHaveLength(6);
  });
});

describe("sensitive actions", () => {
  const ROWS = ["تجميد المتجر", "إنهاء كل الجلسات", "إلغاء كل الأجهزة", "أرشفة المتجر"];

  for (const name of ROWS) {
    it(`${name} opens the danger dialog with the store's username`, async () => {
      renderApp(storeModel());
      const zone = screen.getByRole("region", { name: "إجراءات حساسة" });
      fireEvent.click(within(zone).getByRole("button", { name }));
      const dialog = await screen.findByRole("dialog");
      expect(within(dialog).getByText("corner-shop")).toBeTruthy();
      expect(
        within(dialog).getByRole("textbox", { name: /اكتب اسم المستخدم للتأكيد/ }),
      ).toBeTruthy();
    });
  }

  it("offers activation on a frozen store and only unarchiving on an archived one", () => {
    const model = storeModel();
    const store = model.store?.detail?.store;
    if (!store) throw new Error("no store");
    store.status = "suspended";
    renderApp(model);
    let zone = screen.getByRole("region", { name: "إجراءات حساسة" });
    expect(within(zone).getByRole("button", { name: "تفعيل المتجر" })).toBeTruthy();
    cleanup();

    store.archived = true;
    renderApp(model);
    zone = screen.getByRole("region", { name: "إجراءات حساسة" });
    expect(
      within(zone)
        .getAllByRole("button")
        .map((button) => button.textContent),
    ).toEqual(["إلغاء الأرشفة"]);
  });

  it("is absent for support", () => {
    renderApp(storeModel("overview", "support"));
    expect(screen.queryByRole("region", { name: "إجراءات حساسة" })).toBeNull();
  });
});

describe("devices", () => {
  it("calls approve, reject, revoke and reactivate with the right ids", () => {
    const { controller } = renderApp(withActiveDevice(storeModel("devices")));
    const approve = vi.spyOn(controller, "approveDevice").mockImplementation(() => undefined);
    const revoke = vi.spyOn(controller, "revokeDevice").mockImplementation(() => undefined);
    const reactivate = vi.spyOn(controller, "reactivateDevice").mockImplementation(() => undefined);

    fireEvent.click(within(rowOf("Pixel")).getByRole("button", { name: /اعتماد/ }));
    expect(approve).toHaveBeenCalledWith(PENDING_ID, STORE_ID);
    fireEvent.click(within(rowOf("Pixel")).getByRole("button", { name: "رفض" }));
    expect(revoke).toHaveBeenCalledWith(PENDING_ID, STORE_ID);
    fireEvent.click(within(rowOf("Galaxy")).getByRole("button", { name: "إلغاء الاعتماد" }));
    expect(revoke).toHaveBeenLastCalledWith(ACTIVE_ID, STORE_ID);
    const revoked = screen.getByText(REVOKED_ID).closest("tr") as HTMLElement;
    fireEvent.click(within(revoked).getByRole("button", { name: "إعادة الاعتماد" }));
    expect(reactivate).toHaveBeenCalledWith(REVOKED_ID, STORE_ID);
  });

  it("shows آخر اتصال from lastSeenAt, a dash when null, and stamps revoked rows", () => {
    renderApp(withActiveDevice(storeModel("devices")));
    expect(screen.getByRole("columnheader", { name: "آخر اتصال" })).toBeTruthy();
    const seen = within(rowOf("Galaxy")).getByText("منذ ساعتين");
    expect(seen.getAttribute("title")).toBeTruthy();
    expect(within(rowOf("Pixel")).getByText("—")).toBeTruthy();
    expect(rowOf("Galaxy").getAttribute("data-revoked")).toBeNull();
    const revoked = screen.getByText(REVOKED_ID).closest("tr");
    expect(revoked?.getAttribute("data-revoked")).toBe("true");
    expect(revoked?.querySelector("[data-tone]")?.getAttribute("data-tone")).toBe("grey");
  });
});

describe("subscription", () => {
  it("extends by the chosen days and shows the resulting date", () => {
    const { controller } = renderApp(storeModel("subscription"));
    const extend = vi.spyOn(controller, "quickExtend").mockResolvedValue(undefined);
    fireEvent.click(screen.getByRole("button", { name: "180 يومًا" }));
    expect(screen.getByRole("button", { name: "180 يومًا" }).getAttribute("aria-pressed")).toBe(
      "true",
    );
    const store = controller.model.store?.detail?.store;
    if (!store) throw new Error("no store");
    const from = Math.max(Date.now(), store.subscriptionExpiresAt ?? 0);
    expect(screen.getByText(/ينتهي بعد التمديد في/).textContent).toContain(
      fullDay(from + 180 * DAY_MS),
    );
    fireEvent.click(screen.getByRole("button", { name: "تمديد 180 يومًا" }));
    expect(extend).toHaveBeenCalledWith(store, 180);
  });

  it("shows the subscription type and remaining days like the prototype", () => {
    renderApp(storeModel("subscription"));
    const panel = screen.getByRole("region", { name: "الاشتراك الحالي" });
    const valueFor = (label: string) =>
      within(panel).getByText(label).nextElementSibling?.textContent;
    expect(valueFor("نوع الاشتراك")).toBe("بمدة");
    expect(valueFor("الأيام المتبقية")).toBe("20");
  });

  it("says دائم for a permanent subscription and explains that it needs no extension", () => {
    const model = storeModel("subscription");
    const store = model.store?.detail?.store;
    if (!store) throw new Error("no store");
    store.subscriptionMode = "permanent";
    store.subscriptionExpiresAt = null;
    store.subscriptionRemainingMs = null;
    renderApp(model);
    const panel = screen.getByRole("region", { name: "الاشتراك الحالي" });
    const valueFor = (label: string) =>
      within(panel).getByText(label).nextElementSibling?.textContent;
    expect(valueFor("نوع الاشتراك")).toBe("دائم");
    expect(valueFor("الأيام المتبقية")).toBe("دائم");
    expect(screen.getByText("الاشتراك دائم، لا يحتاج تمديدًا.")).toBeTruthy();
  });

  it("keeps a paused subscription's remaining days and says to reactivate it", () => {
    const model = storeModel("subscription");
    const store = model.store?.detail?.store;
    if (!store) throw new Error("no store");
    store.subscriptionMode = "paused";
    store.subscriptionRemainingMs = 20 * DAY_MS;
    renderApp(model);
    const panel = screen.getByRole("region", { name: "الاشتراك الحالي" });
    const valueFor = (label: string) =>
      within(panel).getByText(label).nextElementSibling?.textContent;
    expect(valueFor("نوع الاشتراك")).toBe("بمدة");
    expect(valueFor("الأيام المتبقية")).toBe("20");
    expect(screen.getByText("الاشتراك موقوف؛ أعد تفعيله أولًا.")).toBeTruthy();
  });

  it("does not offer an extension on an archived store", () => {
    const model = storeModel("subscription");
    const store = model.store?.detail?.store;
    if (!store) throw new Error("no store");
    store.archived = true;
    renderApp(model);
    expect(screen.getByText("المتجر مؤرشف؛ ألغِ الأرشفة أولًا.")).toBeTruthy();
    expect(screen.getByRole("button", { name: /تمديد 30 يومًا/ })).toHaveProperty("disabled", true);
  });

  it("keeps the mode form", () => {
    const { controller } = renderApp(storeModel("subscription"));
    const save = vi.spyOn(controller, "saveSubscription").mockResolvedValue(undefined);
    fireEvent.click(screen.getByRole("button", { name: "دائم" }));
    expect(save).toHaveBeenCalledWith("permanent");
    fireEvent.change(screen.getByLabelText("عدد أيام التفعيل"), { target: { value: "45" } });
    fireEvent.click(screen.getByRole("button", { name: "تفعيل بعدد الأيام" }));
    expect(save).toHaveBeenLastCalledWith("timed", 45);
  });
});

describe("permissions and limits", () => {
  it("posts every field saveSettings reads", () => {
    const { controller } = renderApp(storeModel("permissions"));
    const save = vi.spyOn(controller, "saveSettings").mockResolvedValue(undefined);
    fireEvent.click(screen.getByRole("button", { name: "حفظ التغييرات" }));
    expect(save).toHaveBeenCalledTimes(1);
    const form = save.mock.calls[0]?.[0] as FormData;
    expect(form.get("name")).toBe("بقالة الزاوية");
    expect(form.get("username")).toBe("corner-shop");
    expect(form.get("debtorLimit")).toBe("300");
    expect(form.get("allowedDevices")).toBe("2");
    expect(form.get("verified")).toBe("on");
    expect(form.get("autoApproveInstalls")).toBeNull();
    fireEvent.click(screen.getByLabelText("اعتماد الأجهزة الجديدة تلقائيًا"));
    fireEvent.click(screen.getByRole("button", { name: "حفظ التغييرات" }));
    const checked = save.mock.calls[1]?.[0] as FormData;
    expect(checked.get("autoApproveInstalls")).toBe("on");
    // The fixture turns off export only; every other permission stays granted.
    expect(form.getAll("perm")).toEqual([
      "contacts",
      "debts",
      "payments",
      "reports",
      "analytics",
      "whatsapp",
      "appLock",
    ]);
  });
});

describe("secret card", () => {
  function withSecret(model: Model): Model {
    model.secret = { storeId: STORE_ID, username: "corner-shop", password: "K7M2QX" };
    return model;
  }

  it("shows the code, a message without a link, and a WhatsApp link with the message", () => {
    renderApp(withSecret(storeModel()));
    const card = screen.getByRole("region", { name: /بيانات الدخول لـ/ });
    expect(within(card).getByText("K7M2QX")).toBeTruthy();
    const message = within(card).getByTestId("secret-message").textContent ?? "";
    expect(message).toContain("corner-shop");
    expect(message).toContain("K7M2QX");
    expect(message).not.toMatch(/https?:|www\./);
    const whatsapp = within(card).getByRole("link", { name: /إرسال عبر واتساب/ });
    expect(whatsapp.getAttribute("href")).toBe(
      `https://wa.me/?text=${encodeURIComponent(message)}`,
    );
    fireEvent.click(within(card).getByRole("button", { name: "نسخ كلمة المرور" }));
    expect(writeText).toHaveBeenCalledWith("K7M2QX");
  });

  it("copies the latest APK link", async () => {
    localStorage.setItem(
      "sadad.versions",
      JSON.stringify({
        at: Date.now(),
        v: { client: { version: "1.4.0", at: 1, url: APK }, team: null },
      }),
    );
    renderApp(withSecret(storeModel()));
    const button = await screen.findByRole("button", { name: /نسخ رابط التطبيق.*1\.4\.0/ });
    fireEvent.click(button);
    expect(writeText).toHaveBeenCalledWith(APK);
  });

  it("copies the releases page when the versions failed", async () => {
    renderApp(withSecret(storeModel()), () => Promise.reject(new Error("offline")));
    await act(async () => undefined);
    fireEvent.click(screen.getByRole("button", { name: /نسخ رابط التطبيق/ }));
    expect(writeText).toHaveBeenCalledWith(RELEASES_URL);
  });

  it("hides on dismissSecret", async () => {
    const { controller } = renderApp(withSecret(storeModel()));
    fireEvent.click(screen.getByRole("button", { name: "تم، إخفاء" }));
    await waitFor(() =>
      expect(screen.queryByRole("region", { name: /بيانات الدخول لـ/ })).toBeNull(),
    );
    expect(controller.model.secret).toBeNull();
  });
});

describe("support caller", () => {
  for (const tab of ["overview", "devices", "subscription"] as const) {
    it(`sees no write controls on ${tab}`, () => {
      const { container } = renderApp(withActiveDevice(storeModel(tab, "support")));
      expect(container.querySelectorAll("form")).toHaveLength(0);
      for (const name of [/^اعتماد/, /^رفض/, /إلغاء/, /^تمديد/, /^تفعيل/, /تجميد/, "دائم"]) {
        expect(screen.queryByRole("button", { name })).toBeNull();
      }
    });
  }
});
