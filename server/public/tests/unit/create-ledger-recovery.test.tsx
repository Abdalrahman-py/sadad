import { act, cleanup, fireEvent, screen, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { DetailInstallation } from "../../src/api";
import { DAY_MS, day } from "../../src/format";
import { initialModel, type Model, type StoreTab } from "../../src/model";
import { REVOKED_ID, STORE_ID } from "../data";
import { ledgerState, loadedModel, renderApp } from "./support";

const ACTIVE_ID = "5e6f7a8b-9c0d-4e1f-8a2b-3c4d5e6f7a8b";

const command = {
  schemaVersion: 1,
  operationId: "b0000000-0000-4000-8000-000000000001",
  entityId: "c0000000-0000-4000-8000-000000000001",
  type: "contact.create",
  originInstallationId: REVOKED_ID,
  originGeneration: 1,
  expectedEpoch: "d0000000-0000-4000-8000-000000000001",
  createdAt: "2026-10-13T12:00:00.000+03:00",
  dependsOn: [],
  payload: { name: "عميل", phone: "" },
};
const manifest = () => JSON.stringify([command]);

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

function createModel(role: "admin" | "support" = "admin"): Model {
  const model = loadedModel(role);
  model.screen = "create";
  return model;
}

function storeModel(tab: StoreTab = "overview", role: "admin" | "support" = "admin"): Model {
  const model = loadedModel(role);
  model.screen = "store";
  if (model.store) model.store.tab = tab;
  return model;
}

/** A store with one active phone and the older revoked one, ready for recovery. */
function recoveryModel(role: "admin" | "support" = "admin"): Model {
  const model = storeModel("recovery", role);
  const detail = model.store?.detail;
  if (!model.store || !detail) throw new Error("no store");
  const revoked = detail.installations.find((phone) => phone.status === "revoked");
  if (!revoked) throw new Error("no revoked phone fixture");
  const active: DetailInstallation = {
    ...revoked,
    installationId: ACTIVE_ID,
    generation: 3,
    label: "Galaxy",
    staffName: "سارة",
    status: "active",
    revokedAt: null,
    reason: null,
    lastSeenAt: "2026-12-20T10:00:00Z",
  };
  detail.installations.push(active);
  return model;
}

const button = (name: string | RegExp) => screen.getByRole("button", { name }) as HTMLButtonElement;
const type = (label: string | RegExp, value: string) =>
  fireEvent.change(screen.getByLabelText(label), { target: { value } });

describe("create store form", () => {
  it("shows the username rule and example, then available, taken or invalid", () => {
    renderApp(createModel());
    expect(screen.getByText(/يكتبه صاحب المتجر عند الدخول، مثل amal-grocery/)).toBeTruthy();

    type("اسم المستخدم", "new-shop");
    expect(screen.getByText("متاح.")).toBeTruthy();

    type("اسم المستخدم", "corner-shop");
    expect(screen.getByText("مستخدم من متجر آخر.")).toBeTruthy();

    type("اسم المستخدم", "ab");
    expect(screen.getByText(/من 3 إلى 30/)).toBeTruthy();
  });

  it("keeps the submit button disabled until the name and username are valid", () => {
    renderApp(createModel());
    const submit = button("إنشاء المتجر");
    expect(submit.disabled).toBe(true);

    type("اسم المتجر", "بقالة");
    expect(submit.disabled).toBe(true);

    type("اسم المستخدم", "new-shop");
    expect(submit.disabled).toBe(false);

    type("اسم المتجر", " ");
    expect(submit.disabled).toBe(true);
  });

  it("shows the end date for each subscription choice", () => {
    renderApp(createModel());
    expect(screen.getByText(new RegExp(`ينتهي في ${day(Date.now() + 30 * DAY_MS)}`))).toBeTruthy();

    fireEvent.click(button("90 يومًا"));
    expect(screen.getByText(new RegExp(`ينتهي في ${day(Date.now() + 90 * DAY_MS)}`))).toBeTruthy();

    fireEvent.click(button("سنة"));
    expect(screen.getByText(new RegExp(`ينتهي في ${day(Date.now() + 365 * DAY_MS)}`))).toBeTruthy();

    fireEvent.click(button("دائم"));
    expect(screen.getByText("اشتراك دائم.")).toBeTruthy();
  });

  it("states the extras defaults and follows changed values", () => {
    renderApp(createModel());
    expect(screen.getByText(/جهازان، 300 زبون، كل الصلاحيات/)).toBeTruthy();

    fireEvent.click(screen.getByText(/إعدادات إضافية/));
    type("الأجهزة المسموحة", "5");
    type("حد الزبائن", "450");
    expect(screen.getByText(/5 أجهزة، 450 زبون، كل الصلاحيات/)).toBeTruthy();

    type("حد الزبائن", "");
    type("اسم المتجر", "بقالة");
    type("اسم المستخدم", "new-shop");
    expect(button("إنشاء المتجر").disabled).toBe(true);
  });

  it("does not say the username is available until the store list is complete", () => {
    const model = createModel();
    model.stores.complete = false;
    model.stores.loading = true;
    model.stores.rows = [];
    renderApp(model);
    type("اسم المستخدم", "new-shop");
    expect(screen.queryByText("متاح.")).toBeNull();
    expect(screen.getByText(/يتحقق من توفّر الاسم/)).toBeTruthy();
  });

  it("still submits when the store list cannot be read in full", () => {
    const model = createModel();
    model.stores.complete = false;
    model.stores.loading = false;
    renderApp(model);
    type("اسم المتجر", "بقالة");
    type("اسم المستخدم", "new-shop");
    expect(screen.queryByText("متاح.")).toBeNull();
    expect(screen.getByText(/يُفحص عند الإنشاء/)).toBeTruthy();
    expect(button("إنشاء المتجر").disabled).toBe(false);

    // A name already seen in the partial list is still refused.
    type("اسم المستخدم", "corner-shop");
    expect(screen.getByText("مستخدم من متجر آخر.")).toBeTruthy();
    expect(button("إنشاء المتجر").disabled).toBe(true);
  });

  it("submits the form on submit", () => {
    const { controller } = renderApp(createModel());
    const submit = vi.spyOn(controller, "createStore").mockResolvedValue(undefined);
    type("اسم المتجر", "بقالة");
    type("اسم المستخدم", "new-shop");
    const form = screen.getByLabelText("اسم المتجر").closest("form");
    if (!form) throw new Error("no form");
    fireEvent.submit(form);
    expect(submit).toHaveBeenCalledTimes(1);
  });

  it("shows the secret card with the code and three send actions after success", () => {
    const model = createModel();
    model.create = {
      ...initialModel().create,
      name: "بقالة الزاوية",
      username: "corner-shop",
      done: {
        storeId: STORE_ID,
        name: "بقالة الزاوية",
        username: "corner-shop",
        password: "K7M2QX",
      },
    };
    renderApp(model);
    expect(screen.getByText("K7M2QX")).toBeTruthy();
    expect(screen.getByRole("button", { name: "نسخ الرسالة" })).toBeTruthy();
    const message = screen.getByTestId("secret-message").textContent ?? "";
    expect(screen.getByRole("link", { name: /إرسال عبر واتساب/ }).getAttribute("href")).toBe(
      `https://wa.me/?text=${encodeURIComponent(message)}`,
    );
    expect(screen.getByRole("button", { name: /نسخ رابط التطبيق/ })).toBeTruthy();
    expect(screen.getByRole("link", { name: "فتح صفحة المتجر" }).getAttribute("href")).toBe(
      `#/stores/${STORE_ID}`,
    );
    expect(screen.getByRole("button", { name: "إنشاء متجر آخر" })).toBeTruthy();
  });

  it("shows a support caller no create form actions", () => {
    renderApp(createModel("support"));
    expect(screen.queryByRole("button", { name: "إنشاء المتجر" })).toBeNull();
    expect(screen.getByText(/هذا القسم للإدارة فقط/)).toBeTruthy();
  });
});

describe("ledger read", () => {
  it("keeps the ledger tables hidden until a reason of at least 4 characters is given", () => {
    const model = storeModel("ledger");
    if (!model.store) throw new Error("no store");
    model.store.ledger = null;
    const { controller } = renderApp(model);
    const open = vi.spyOn(controller, "openLedger").mockImplementation(() => undefined);

    expect(screen.queryByRole("table")).toBeNull();
    const go = button("عرض الدفتر وتسجيل القراءة");
    expect(go.disabled).toBe(true);

    type("سبب القراءة", "abc");
    expect(go.disabled).toBe(true);
    expect(screen.queryByRole("table")).toBeNull();

    type("سبب القراءة", "مراجعة");
    expect(go.disabled).toBe(false);
    fireEvent.click(go);
    expect(open).toHaveBeenCalledWith("مراجعة");
  });

  it("shows the audited reason, totals and rows once open", () => {
    const model = storeModel("ledger");
    if (!model.store) throw new Error("no store");
    model.store.ledger = ledgerState("شكوى رصيد");
    renderApp(model);
    expect(screen.getByText(/سُجّلت القراءة/).textContent).toContain("شكوى رصيد");
    expect(screen.getAllByText("مستحق للمتجر").length).toBeGreaterThan(0);
    const table = screen.getByRole("table");
    expect(within(table).getByText("سامي")).toBeTruthy();
    expect(within(table).getByRole("columnheader", { name: "الشخص" })).toBeTruthy();
  });

  it("says the ledger is not initialized yet", () => {
    const model = storeModel("ledger");
    if (model.store?.detail) model.store.detail.ledgerInitialized = false;
    renderApp(model);
    expect(screen.getByText(/لم يُهيأ الدفتر بعد/)).toBeTruthy();
  });

  it("waits for a pause before searching the ledger", () => {
    const model = storeModel("ledger");
    if (!model.store) throw new Error("no store");
    model.store.ledger = ledgerState("شكوى رصيد");
    const { controller } = renderApp(model);
    const search = vi.spyOn(controller, "searchLedger").mockImplementation(() => undefined);
    vi.useFakeTimers();
    try {
      const box = screen.getByLabelText("بحث في الدفتر");
      fireEvent.change(box, { target: { value: "سامي " } });
      fireEvent.change(box, { target: { value: "سامي" } });
      expect(search).not.toHaveBeenCalled();
      vi.advanceTimersByTime(299);
      expect(search).not.toHaveBeenCalled();
      vi.advanceTimersByTime(1);
      expect(search).toHaveBeenCalledTimes(1);
      expect(search).toHaveBeenCalledWith("سامي");
    } finally {
      vi.useRealTimers();
    }
  });
});

describe("recovery", () => {
  it("walks the three steps, goes back, and calls the recovery action", () => {
    const { controller } = renderApp(recoveryModel());
    const next = button("التالي");
    expect(next.disabled).toBe(true);

    fireEvent.change(screen.getByLabelText("الهاتف القديم"), {
      target: { value: REVOKED_ID },
    });
    fireEvent.change(screen.getByLabelText("الهاتف المعتمد الآن"), {
      target: { value: ACTIVE_ID },
    });
    expect(next.disabled).toBe(false);
    fireEvent.click(next);

    // Step 2: the manifest and its preview.
    expect(screen.queryByLabelText("الهاتف القديم")).toBeNull();
    type("أو الصق محتوى القائمة", manifest());
    expect(screen.getByText("جاهز للاعتماد.")).toBeTruthy();
    fireEvent.click(button("متابعة"));

    // Step 3: the reason and the submit.
    const approve = vi.spyOn(controller, "approveRecovery").mockImplementation(() => undefined);
    type("سبب الاسترداد", "تغيير الهاتف");
    fireEvent.click(button("اعتماد الاسترداد"));
    expect(approve).toHaveBeenCalledTimes(1);

    // Back walks from step 3 to step 2, then to step 1.
    fireEvent.click(button("رجوع"));
    expect(screen.getByLabelText("أو الصق محتوى القائمة")).toBeTruthy();
    fireEvent.click(button("رجوع"));
    expect(screen.getByLabelText("الهاتف القديم")).toBeTruthy();
  });

  it("counts Offsets beside the other entries", () => {
    renderApp(recoveryModel());
    fireEvent.change(screen.getByLabelText("الهاتف القديم"), { target: { value: REVOKED_ID } });
    fireEvent.change(screen.getByLabelText("الهاتف المعتمد الآن"), {
      target: { value: ACTIVE_ID },
    });
    fireEvent.click(button("التالي"));
    const offset = {
      ...JSON.parse(manifest())[0],
      type: "debt.offset",
      payload: { receivableDebtId: "d1", payableDebtId: "d2", amountCents: 200 },
    };
    type("أو الصق محتوى القائمة", JSON.stringify([offset]));
    expect(screen.getByText("خصم من الرصيد").nextElementSibling?.textContent).toBe("1");
  });

  it("does not approve a recovery before the last step", () => {
    const { controller } = renderApp(recoveryModel());
    const approve = vi.spyOn(controller, "approveRecovery").mockImplementation(() => undefined);
    const form = screen.getByLabelText("الهاتف القديم").closest("form");
    if (!form) throw new Error("no form");
    fireEvent.submit(form);
    expect(approve).not.toHaveBeenCalled();
  });

  it("shows the permit result after approval", () => {
    const model = recoveryModel();
    if (model.store) {
      model.store.recovery.permit = {
        permitId: "permit-1",
        expiresAt: "2026-12-22T10:00:00Z",
      };
    }
    renderApp(model);
    expect(screen.getByText("تم اعتماد الاسترداد")).toBeTruthy();
    expect(screen.getByText("permit-1")).toBeTruthy();
  });

  it("returns to step 1 after approval", () => {
    const { controller } = renderApp(recoveryModel());
    fireEvent.change(screen.getByLabelText("الهاتف القديم"), { target: { value: REVOKED_ID } });
    fireEvent.change(screen.getByLabelText("الهاتف المعتمد الآن"), {
      target: { value: ACTIVE_ID },
    });
    fireEvent.click(button("التالي"));
    type("أو الصق محتوى القائمة", manifest());
    fireEvent.click(button("متابعة"));

    // The same model patch a successful approval makes.
    const permit = { permitId: "permit-1", expiresAt: "2026-12-22T10:00:00Z" };
    act(() => controller["patchRecovery"]({ permit }));

    expect(screen.getByLabelText("الهاتف القديم")).toBeTruthy();
    expect(screen.getByText("permit-1")).toBeTruthy();
  });

  it("shows a support caller no recovery submit", () => {
    renderApp(recoveryModel("support"));
    expect(screen.queryByRole("button", { name: "اعتماد الاسترداد" })).toBeNull();
    expect(screen.getByText("اعتماد الاسترداد للإدارة فقط.")).toBeTruthy();
  });
});
