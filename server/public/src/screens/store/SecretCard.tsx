import { Check, Copy, Link, MessageCircle, X } from "lucide-react";
import { type ReactNode, useEffect, useState } from "react";
import { copyText } from "@/components/CopyButton";
import { Button, buttonVariants } from "@/components/ui/button";
import type { Model } from "../../model";
import { useActions } from "../../react/controller-context";
import { loadVersions, RELEASES_URL, type Version } from "../../versions";
import { Panel } from "./ActivityFeed";

type Secret = NonNullable<Model["secret"]>;

/** The ready message for the store owner; no link inside (ticket 194). */
export const secretMessage = (name: string, secret: Secret) =>
  `السلام عليكم، حساب «${name}» في تطبيق سدد جاهز.
اسم المستخدم: ${secret.username}
كلمة المرور المؤقتة: ${secret.password}
سيطلب منك التطبيق كلمة مرور جديدة عند أول دخول.`;

/** A copy button that says on itself whether the copy worked. */
function CopyAction(props: {
  text: string;
  label: string;
  primary?: boolean;
  children: ReactNode;
}) {
  const [state, setState] = useState<"idle" | "done" | "failed">("idle");
  useEffect(() => {
    if (state === "idle") return;
    const timer = setTimeout(() => setState("idle"), 2200);
    return () => clearTimeout(timer);
  }, [state]);
  const Icon = state === "done" ? Check : state === "failed" ? X : Copy;
  return (
    <Button
      variant={props.primary ? "default" : "outline"}
      size="sm"
      className="h-[30px]"
      aria-label={state === "done" ? "نُسخ" : state === "failed" ? "تعذّر النسخ" : props.label}
      onClick={() => void copyText(props.text).then((ok) => setState(ok ? "done" : "failed"))}
    >
      <Icon aria-hidden strokeWidth={1.75} />
      {props.children}
    </Button>
  );
}

/** The latest customer release, asked for only while the card shows. */
function useClientVersion(): Version | null {
  const [client, setClient] = useState<Version | null>(null);
  useEffect(() => {
    let live = true;
    loadVersions().then(
      (versions) => live && setClient(versions.client),
      () => undefined, // The releases page stays the link.
    );
    return () => {
      live = false;
    };
  }, []);
  return client;
}

/** A temporary password, shown once: username and code to copy, a message, WhatsApp, app link. */
export function SecretCard(props: { secret: Secret; storeName: string; dismissible?: boolean }) {
  const actions = useActions();
  const { secret } = props;
  const client = useClientVersion();
  const appLink = client?.url ?? RELEASES_URL;
  const message = secretMessage(props.storeName, secret);
  const row = "flex items-center gap-3.5 border-b px-[18px] py-3.5 last:border-b-0";
  return (
    <Panel
      id="secret-h"
      title={`بيانات الدخول لـ ${props.storeName}`}
      tail={
        props.dismissible === false ? undefined : (
          <Button variant="ghost" size="sm" className="h-[30px]" onClick={actions.dismissSecret}>
            تم، إخفاء
          </Button>
        )
      }
    >
      <div className="flex flex-col gap-4 px-[18px] py-4">
        <div className="rounded-[var(--r-panel)] border border-[var(--border-strong)] bg-ground">
          <div className={row}>
            <span className="w-[120px] shrink-0 text-[var(--muted)]">اسم المستخدم</span>
            <span dir="ltr" className="font-medium text-base">
              {secret.username}
            </span>
            <span className="ms-auto">
              <CopyAction text={secret.username} label="نسخ اسم المستخدم">
                نسخ
              </CopyAction>
            </span>
          </div>
          <div className={row}>
            <span className="w-[120px] shrink-0 text-[var(--muted)]">كلمة المرور المؤقتة</span>
            <span dir="ltr" className="font-semibold text-[28px] tracking-[.14em]">
              {secret.password}
            </span>
            <span className="ms-auto">
              <CopyAction text={secret.password} label="نسخ كلمة المرور">
                نسخ
              </CopyAction>
            </span>
          </div>
        </div>
        <div className="flex flex-col gap-1.5">
          <span className="text-[var(--muted)]">رسالة جاهزة لصاحب المتجر</span>
          <div
            data-testid="secret-message"
            className="whitespace-pre-wrap rounded-[var(--r-control)] bg-raised px-3.5 py-3 text-[13.5px] text-ink leading-[1.7]"
          >
            {message}
          </div>
        </div>
        <div className="flex flex-wrap gap-2">
          <CopyAction text={message} label="نسخ الرسالة" primary>
            نسخ الرسالة
          </CopyAction>
          <a
            href={`https://wa.me/?text=${encodeURIComponent(message)}`}
            target="_blank"
            rel="noopener noreferrer"
            className={buttonVariants({ variant: "outline", size: "sm", className: "h-[30px]" })}
          >
            <MessageCircle aria-hidden strokeWidth={1.75} />
            إرسال عبر واتساب
          </a>
          <CopyAction
            text={appLink}
            label={`نسخ رابط التطبيق${client ? ` ${client.version}` : ""}`}
          >
            <Link aria-hidden strokeWidth={1.75} />
            نسخ رابط التطبيق
            {client ? (
              <span dir="ltr" className="text-faint">
                {client.version}
              </span>
            ) : null}
          </CopyAction>
        </div>
        <span className="text-[12.5px] text-faint">
          تظهر كلمة المرور مرة واحدة فقط. يغيّرها صاحب المتجر عند أول دخول، وأول هاتف يدخل بها يصبح
          معتمدًا.
        </span>
      </div>
    </Panel>
  );
}
