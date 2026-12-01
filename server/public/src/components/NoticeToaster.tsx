import { Check } from "lucide-react";
import { useEffect, useState } from "react";
import {
  createToastManager,
  Toast,
  ToastContent,
  ToastPortal,
  ToastProvider,
  ToastTitle,
  ToastViewport,
  useToastManager,
} from "@/components/ui/toast";
import type { Model } from "../model";
import { useActions, useModel } from "../react/controller-context";

type Link = NonNullable<Model["notice"]>["link"];

/** Shows `model.notice` as a toast. The controller owns its timing, so the toast never times out alone. */
export function NoticeToaster() {
  const notice = useModel().notice;
  const controller = useActions();
  const [manager] = useState(createToastManager);
  useEffect(() => {
    manager.close();
    if (!notice) return;
    manager.add({
      id: `notice-${notice.id}`,
      title: notice.text,
      type: notice.error ? "error" : "success",
      priority: notice.error ? "high" : "low",
      timeout: 0,
      data: { link: notice.link },
      // A swipe dismisses the notice; closing an older toast leaves a newer notice alone.
      onClose: () => {
        if (controller.model.notice?.id === notice.id) controller.dismissNotice();
      },
    });
  }, [notice, manager, controller]);
  return (
    <ToastProvider toastManager={manager}>
      <ToastPortal>
        <ToastViewport className="inset-x-4 bottom-6 mx-auto max-w-[min(480px,calc(100vw-32px))] sm:start-4 sm:end-4 sm:mx-auto sm:w-auto">
          <Notices />
        </ToastViewport>
      </ToastPortal>
    </ToastProvider>
  );
}

function Notices() {
  const { toasts } = useToastManager<{ link: Link }>();
  return toasts.map((item) => (
    <Toast
      key={item.id}
      toast={item}
      className="rounded-[8px] border-0 bg-ink text-ground shadow-[0_12px_32px_#00000080] data-[type=error]:bg-red-fill data-[type=error]:text-white"
    >
      <ToastContent className="justify-center gap-2.5 px-4 py-2.5 font-medium">
        {item.type === "error" ? null : (
          <Check aria-hidden className="size-4 shrink-0" strokeWidth={1.75} />
        )}
        <ToastTitle className="font-medium" />
        {item.data?.link ? (
          <a
            href={item.data.link.href}
            className="ms-1.5 shrink-0 font-semibold underline underline-offset-3"
          >
            {item.data.link.label}
          </a>
        ) : null}
      </ToastContent>
    </Toast>
  ));
}
