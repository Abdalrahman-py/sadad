import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Api } from "../../src/api";
import { DialogHost } from "../../src/components/DialogHost";
import { NoticeToaster } from "../../src/components/NoticeToaster";
import { Controller } from "../../src/controller";
import type { Dialog, Model } from "../../src/model";
import { ControllerProvider } from "../../src/react/controller-context";
import type { SessionPort } from "../../src/session";
import { loadedModel } from "./support";

afterEach(cleanup);

const session: SessionPort = {
  current: async () => null,
  signIn: async () => {
    throw new Error("not used");
  },
  signOut: async () => undefined,
};

function mount(change: (model: Model) => void) {
  const controller = new Controller(session, {} as Api);
  const model = loadedModel("admin");
  change(model);
  controller.model = model;
  render(
    <ControllerProvider controller={controller}>
      <DialogHost />
      <NoticeToaster />
    </ControllerProvider>,
  );
  return controller;
}

const run = async () => undefined;

const reason = (extra: Partial<Dialog> = {}): Dialog =>
  ({
    kind: "reason",
    title: "اعتماد الجهاز",
    description: "يبدأ الهاتف العمل فورًا.",
    confirm: "اعتماد",
    danger: false,
    value: "",
    error: "",
    busy: false,
    run,
    ...extra,
  }) as Dialog;

const danger = (extra: Partial<Dialog> = {}): Dialog =>
  ({
    kind: "danger",
    title: "تجميد الحساب",
    description: "هذا الإجراء يؤثر على صاحب المتجر مباشرة.",
    confirm: "تجميد",
    username: "shop1",
    typed: "",
    needsReason: true,
    reason: "",
    error: "",
    busy: false,
    run,
    ...extra,
  }) as Dialog;

const confirmDialog = (extra: Partial<Dialog> = {}): Dialog =>
  ({
    kind: "confirm",
    title: "إلغاء الجهاز؟",
    description: "يخرج الهاتف فورًا.",
    confirm: "إلغاء الجهاز",
    error: "",
    busy: false,
    run,
    ...extra,
  }) as Dialog;

const button = (name: string) => screen.getByRole("button", { name }) as HTMLButtonElement;
const type = (label: RegExp, value: string) =>
  fireEvent.change(screen.getByLabelText(label), { target: { value } });

describe("dialog host", () => {
  it.each([
    ["reason", reason()],
    ["danger", danger()],
    ["confirm", confirmDialog()],
  ])("renders the %s dialog's title, description and confirm label", (_, dialog) => {
    mount((model) => {
      model.dialog = dialog;
    });
    const shown = screen.getByRole("dialog");
    expect(shown.textContent).toContain(dialog.title);
    expect(shown.textContent).toContain(dialog.description);
    expect(button(dialog.confirm)).toBeTruthy();
  });

  it("keeps a reason dialog's confirm disabled until a reason is written", () => {
    mount((model) => {
      model.dialog = reason();
    });
    expect(button("اعتماد").disabled).toBe(true);
    type(/السبب/, "   ");
    expect(button("اعتماد").disabled).toBe(true);
    type(/السبب/, "طلب المالك");
    expect(button("اعتماد").disabled).toBe(false);
  });

  it("keeps the danger confirm disabled until the username matches exactly and a reason exists", () => {
    mount((model) => {
      model.dialog = danger();
    });
    type(/السبب/, "تأخر الدفع");
    expect(button("تجميد").disabled).toBe(true);
    type(/اسم المستخدم/, "Shop1");
    expect(button("تجميد").disabled).toBe(true);
    type(/اسم المستخدم/, "shop1");
    expect(button("تجميد").disabled).toBe(false);
    type(/السبب/, "");
    expect(button("تجميد").disabled).toBe(true);
  });

  it("needs only the username when the danger dialog records no reason", () => {
    mount((model) => {
      model.dialog = danger({ needsReason: false });
    });
    expect(screen.queryByLabelText(/السبب/)).toBeNull();
    type(/اسم المستخدم/, "shop1");
    expect(button("تجميد").disabled).toBe(false);
  });

  it("paints the danger confirm white on red-fill", () => {
    mount((model) => {
      model.dialog = danger();
    });
    expect(button("تجميد").className).toMatch(/\bbg-red-fill\b/);
    expect(button("تجميد").className).toMatch(/\btext-white\b/);
  });

  it("submits through submitDialog, which runs with the reason", async () => {
    const work = vi.fn(async (_reason: string) => undefined);
    const controller = mount((model) => {
      model.dialog = reason({ run: work });
    });
    const submit = vi.spyOn(controller, "submitDialog");
    type(/السبب/, "طلب المالك");
    await act(async () => {
      fireEvent.click(button("اعتماد"));
    });
    expect(submit).toHaveBeenCalledOnce();
    expect(work).toHaveBeenCalledWith("طلب المالك");
    expect(controller.model.dialog).toBeNull();
  });

  it("closes through closeDialog on Escape", async () => {
    const controller = mount((model) => {
      model.dialog = confirmDialog();
    });
    const close = vi.spyOn(controller, "closeDialog");
    await act(async () => {
      fireEvent.keyDown(screen.getByRole("dialog"), { key: "Escape" });
    });
    expect(close).toHaveBeenCalled();
    expect(controller.model.dialog).toBeNull();
  });

  it("stays open on a backdrop press", async () => {
    const controller = mount((model) => {
      model.dialog = danger();
    });
    const backdrop = document.querySelector("[data-slot=dialog-overlay]");
    if (!backdrop) throw new Error("no backdrop");
    await act(async () => {
      fireEvent.pointerDown(backdrop);
      fireEvent.mouseDown(backdrop);
      fireEvent.click(backdrop);
    });
    expect(controller.model.dialog).not.toBeNull();
  });

  it("disables both buttons while busy", () => {
    mount((model) => {
      model.dialog = confirmDialog({ busy: true });
    });
    expect(button("إلغاء الجهاز").disabled).toBe(true);
    expect(button("إلغاء").disabled).toBe(true);
  });

  it("shows an error under the fields", () => {
    mount((model) => {
      model.dialog = danger({ error: "اكتب اسم الدخول كما هو للتأكيد." });
    });
    const alert = screen.getByRole("alert");
    expect(alert.textContent).toBe("اكتب اسم الدخول كما هو للتأكيد.");
    const typed = screen.getByLabelText(/اسم المستخدم/);
    expect(typed.compareDocumentPosition(alert) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
  });
});

describe("notice toaster", () => {
  const toast = async (text: string) => {
    // A high-priority toast also writes its text into a hidden live region; take the toast.
    const titles = await screen.findAllByText(text);
    const shown = titles.map((title) => title.closest("[data-slot=toast]")).find(Boolean);
    if (!shown) throw new Error(`no toast shows ${text}`);
    return shown as HTMLElement;
  };

  it("renders a notice as a toast with its text", async () => {
    mount((model) => {
      model.notice = { text: "حُفظ.", error: false, id: 1 };
    });
    const shown = await toast("حُفظ.");
    expect(shown.getAttribute("data-type")).not.toBe("error");
    expect(screen.queryByRole("link")).toBeNull();
  });

  it("uses the error style for an error notice", async () => {
    mount((model) => {
      model.notice = { text: "تعذّر الحفظ.", error: true, id: 1 };
    });
    const shown = await toast("تعذّر الحفظ.");
    expect(shown.getAttribute("data-type")).toBe("error");
    expect(shown.className).toMatch(/data-\[type=error\]:bg-red-fill/);
  });

  it("renders the notice's link", async () => {
    mount((model) => {
      model.notice = {
        text: "اعتُمد الجهاز.",
        error: false,
        id: 1,
        link: { href: "#/stores/1/devices", label: "عرض الأجهزة" },
      };
    });
    await toast("اعتُمد الجهاز.");
    const link = screen.getByRole("link", { name: "عرض الأجهزة" });
    expect(link.getAttribute("href")).toBe("#/stores/1/devices");
  });

  it("removes the toast when the notice clears", async () => {
    const controller = mount((model) => {
      model.notice = { text: "حُفظ.", error: false, id: 1 };
    });
    await toast("حُفظ.");
    act(() => controller.dismissNotice());
    await vi.waitFor(() => expect(screen.queryByText("حُفظ.")).toBeNull());
  });
});
