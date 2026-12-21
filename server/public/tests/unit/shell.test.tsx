import { act, cleanup, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { initialModel } from "../../src/model";
import { loadedModel, renderApp } from "./support";

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

/** Makes matchMedia report a phone (or not) for the shell's breakpoint query. */
function viewport(phone: boolean) {
  vi.stubGlobal("matchMedia", (query: string) => ({
    matches: phone && query.includes("max-width"),
    media: query,
    addEventListener: () => undefined,
    removeEventListener: () => undefined,
  }));
}

const nav = () => screen.getByRole("navigation", { name: "أقسام اللوحة" });

describe("sidebar", () => {
  it("shows the waiting count on المهام only when above zero", () => {
    const model = loadedModel("admin");
    renderApp(model);
    const tasks = within(nav()).getByRole("link", { name: /المهام/ });
    expect(within(tasks).getByText("1")).toBeTruthy();
    cleanup();

    const empty = loadedModel("admin");
    empty.pending = { ...empty.pending, rows: [] };
    empty.stores = { ...empty.stores, rows: [] };
    renderApp(empty);
    const quiet = within(nav()).getByRole("link", { name: /المهام/ });
    expect(quiet.textContent).toBe("المهام");
  });

  it("marks the current screen with aria-current=page", () => {
    const model = loadedModel("admin");
    model.screen = "store";
    renderApp(model);
    expect(within(nav()).getByRole("link", { name: "المتاجر" }).getAttribute("aria-current")).toBe(
      "page",
    );
    expect(
      within(nav())
        .getByRole("link", { name: /المهام/ })
        .getAttribute("aria-current"),
    ).toBeNull();
  });

  it("hides إنشاء متجر from a support caller", () => {
    renderApp(loadedModel("support"));
    expect(screen.queryByRole("link", { name: "إنشاء متجر" })).toBeNull();
  });

  it("opens the user menu above its button, with sign-out", async () => {
    const { controller } = renderApp(loadedModel("admin"));
    const signOut = vi.spyOn(controller, "signOut").mockResolvedValue(undefined);
    const trigger = screen.getByRole("button", { name: /admin@sadad\.test/ });
    expect(screen.getByText("مسؤول: يقرأ ويعدّل")).toBeTruthy();

    fireEvent.click(trigger);
    const item = await screen.findByRole("menuitem", { name: "تسجيل الخروج" });
    expect(item.closest("[data-side]")?.getAttribute("data-side")).toBe("top");

    fireEvent.click(item);
    expect(signOut).toHaveBeenCalledOnce();
  });
});

describe("sheet", () => {
  it("shows the read-only banner to a support caller", () => {
    renderApp(loadedModel("support"));
    expect(screen.getByText(/حساب الدعم الفني يرى كل شيء/)).toBeTruthy();
    expect(screen.getByText("دعم فني: قراءة فقط")).toBeTruthy();
  });

  it("shows a screen's page title as the header h1", async () => {
    const model = loadedModel("admin");
    model.screen = "audit";
    renderApp(model);
    expect((await screen.findByRole("heading", { level: 1 })).textContent).toBe("سجل الإدارة");
  });

  it("shows breadcrumbs instead of a title on the store screen", () => {
    const model = loadedModel("admin");
    model.screen = "store";
    renderApp(model);
    expect(screen.queryByRole("heading", { level: 1 })).toBeNull();
    const crumbs = screen.getByRole("navigation", { name: "المسار" });
    expect(within(crumbs).getByRole("link", { name: "المتاجر" }).getAttribute("href")).toBe(
      "#/stores",
    );
    expect(within(crumbs).getByText("بقالة الزاوية")).toBeTruthy();
  });
});

describe("phone", () => {
  it("hides the sidebar until the menu button opens it; Escape closes it", async () => {
    viewport(true);
    renderApp(loadedModel("admin"));
    expect(screen.queryByRole("navigation", { name: "أقسام اللوحة" })).toBeNull();

    fireEvent.click(screen.getByRole("button", { name: "القائمة" }));
    expect(await screen.findByRole("navigation", { name: "أقسام اللوحة" })).toBeTruthy();

    act(() => {
      fireEvent.keyDown(document.activeElement ?? document.body, { key: "Escape" });
    });
    await waitFor(() =>
      expect(screen.queryByRole("navigation", { name: "أقسام اللوحة" })).toBeNull(),
    );
  });

  it("shows the sidebar inline on a wide screen", () => {
    viewport(false);
    renderApp(loadedModel("admin"));
    expect(nav()).toBeTruthy();
    expect(screen.queryByRole("button", { name: "القائمة" })).toBeNull();
  });
});

describe("sign-in", () => {
  function signedOut() {
    const model = initialModel();
    model.booting = false;
    return model;
  }

  it("submits the email and password to the session action", () => {
    const { controller } = renderApp(signedOut());
    const signIn = vi.spyOn(controller, "signIn").mockResolvedValue(undefined);
    expect(screen.getByRole("heading", { level: 1, name: "دخول لوحة إدارة سدد" })).toBeTruthy();

    fireEvent.change(screen.getByLabelText("البريد الإلكتروني"), {
      target: { value: "  admin@sadad.test " },
    });
    fireEvent.change(screen.getByLabelText("كلمة المرور"), { target: { value: "secret pw" } });
    fireEvent.submit(
      screen.getByRole("button", { name: "دخول" }).closest("form") as HTMLFormElement,
    );

    expect(signIn).toHaveBeenCalledWith("admin@sadad.test", "secret pw");
  });

  it("toggles the password field with the show-password button", () => {
    renderApp(signedOut());
    const field = screen.getByLabelText("كلمة المرور") as HTMLInputElement;
    const toggle = screen.getByRole("button", { name: "إظهار كلمة المرور" });
    expect(field.type).toBe("password");
    expect(toggle.getAttribute("aria-pressed")).toBe("false");

    fireEvent.click(toggle);
    expect(field.type).toBe("text");
    expect(toggle.getAttribute("aria-pressed")).toBe("true");
  });

  it("shows the session error under the form", () => {
    const model = signedOut();
    model.signIn = { busy: false, error: "هذا الحساب ليس حساب إدارة." };
    renderApp(model);
    expect(screen.getByRole("alert").textContent).toBe("هذا الحساب ليس حساب إدارة.");
  });
});
