import { Dialog as DialogPrimitive } from "@base-ui/react/dialog";
import { type FormEvent, useId } from "react";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogDescription,
  DialogOverlay,
  DialogPortal,
  DialogTitle,
} from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Textarea } from "@/components/ui/textarea";
import { cn } from "@/lib/utils";
import type { Dialog as DialogModel } from "../model";
import { useActions, useModel } from "../react/controller-context";

/** The model's one open dialog (reason, danger or confirm); Escape and إلغاء close it. */
export function DialogHost() {
  const dialog = useModel().dialog;
  const actions = useActions();
  return (
    // No dismissal on a backdrop press: a misclick would drop a typed reason, as with the old <dialog>.
    <Dialog
      disablePointerDismissal
      open={dialog !== null}
      onOpenChange={(open) => {
        if (!open) actions.closeDialog();
      }}
    >
      {dialog ? (
        <DialogPortal>
          <DialogOverlay className="bg-black/70 supports-backdrop-filter:backdrop-blur-none" />
          <DialogPrimitive.Popup
            data-slot="dialog-content"
            className="fixed start-1/2 top-1/2 z-50 w-[min(460px,calc(100vw-32px))] -translate-x-1/2 -translate-y-1/2 rounded-[10px] border border-border-strong bg-surface text-ink shadow-[0_24px_64px_#000000b3] outline-none duration-100 data-closed:animate-out data-open:animate-in data-closed:fade-out-0 data-open:fade-in-0 data-closed:zoom-out-95 data-open:zoom-in-95 rtl:translate-x-1/2"
          >
            <DialogForm dialog={dialog} />
          </DialogPrimitive.Popup>
        </DialogPortal>
      ) : null}
    </Dialog>
  );
}

function DialogForm({ dialog }: { dialog: DialogModel }) {
  const actions = useActions();
  const id = useId();
  const onSubmit = (event: FormEvent) => {
    event.preventDefault();
    void actions.submitDialog();
  };
  const reasonField = (value: string, rows: number) => (
    <div className="flex flex-col gap-1.5">
      <Label htmlFor={`${id}-reason`}>السبب</Label>
      <Textarea
        id={`${id}-reason`}
        rows={rows}
        maxLength={2000}
        required
        autoFocus
        placeholder="يُسجَّل في سجل الإدارة"
        value={value}
        onChange={(event) => actions.dialogReason(event.currentTarget.value)}
      />
    </div>
  );

  let fields = null;
  let destructive = true;
  let disabled = false;
  if (dialog.kind === "reason") {
    fields = reasonField(dialog.value, 3);
    destructive = dialog.danger;
    disabled = dialog.value.trim() === "";
  } else if (dialog.kind === "danger") {
    fields = (
      <>
        {dialog.needsReason ? reasonField(dialog.reason, 2) : null}
        <div className="flex flex-col gap-1.5">
          <Label htmlFor={`${id}-typed`} className="inline">
            اكتب اسم المستخدم للتأكيد:{" "}
            <b dir="ltr" className="font-semibold">
              {dialog.username}
            </b>
          </Label>
          <Input
            id={`${id}-typed`}
            dir="ltr"
            autoComplete="off"
            required
            autoFocus={!dialog.needsReason}
            value={dialog.typed}
            onChange={(event) => actions.dialogTyped(event.currentTarget.value)}
          />
        </div>
      </>
    );
    disabled =
      dialog.typed.trim() !== dialog.username ||
      (dialog.needsReason && dialog.reason.trim() === "");
  }

  return (
    <form className="flex flex-col gap-4 p-[22px]" onSubmit={onSubmit}>
      <DialogTitle className="font-bold text-[17px] leading-[1.3]">{dialog.title}</DialogTitle>
      <DialogDescription className="text-[var(--muted)]">{dialog.description}</DialogDescription>
      {fields}
      {dialog.error ? (
        <p role="alert" className="text-red text-sm">
          {dialog.error}
        </p>
      ) : null}
      <div className="flex justify-end gap-2">
        <Button
          type="button"
          variant="outline"
          disabled={dialog.busy}
          onClick={() => actions.closeDialog()}
        >
          إلغاء
        </Button>
        <Button
          type="submit"
          disabled={dialog.busy || disabled}
          className={cn(destructive && "bg-red-fill text-white hover:bg-red-fill/90")}
        >
          {dialog.confirm}
        </Button>
      </div>
    </form>
  );
}
