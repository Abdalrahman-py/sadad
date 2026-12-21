import { Eye, EyeOff } from "lucide-react";
import { type FormEvent, useId, useState } from "react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import logo from "../assets/logo.svg";
import { useActions, useModel } from "../react/controller-context";

/** The centred sign-in card for admin and support accounts. */
export function SignIn() {
  const model = useModel();
  const actions = useActions();
  const [shown, setShown] = useState(false);
  const id = useId();

  // form-action 'none' blocks a native submit, so the form never leaves the page.
  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    actions.signIn(String(form.get("email") ?? "").trim(), String(form.get("password") ?? ""));
  };

  return (
    <main className="grid min-h-screen place-items-center bg-ground p-4">
      <div className="flex w-full max-w-[380px] flex-col gap-5">
        <img src={logo} alt="" width={44} height={44} className="size-11 rounded-[10px]" />
        <div>
          <h1 className="mb-1 font-bold text-ink text-xl leading-[1.3]">دخول لوحة إدارة سدد</h1>
          <p className="text-[var(--muted)]">للمسؤولين والدعم الفني فقط.</p>
        </div>
        <form
          onSubmit={submit}
          className="flex flex-col gap-4 rounded-[var(--r-panel)] border bg-surface p-5"
        >
          <div className="flex flex-col gap-2">
            <Label htmlFor={`${id}-email`}>البريد الإلكتروني</Label>
            <Input
              id={`${id}-email`}
              name="email"
              type="email"
              dir="ltr"
              autoComplete="username"
              placeholder="name@sadad.app"
              required
            />
          </div>
          <div className="flex flex-col gap-2">
            <Label htmlFor={`${id}-password`}>كلمة المرور</Label>
            <div className="relative">
              {/* The field is dir=ltr, so the toggle sits on its physical left. */}
              <Input
                id={`${id}-password`}
                name="password"
                type={shown ? "text" : "password"}
                dir="ltr"
                autoComplete="current-password"
                required
                className="pl-10"
              />
              <Button
                type="button"
                variant="ghost"
                size="icon-sm"
                aria-label="إظهار كلمة المرور"
                aria-pressed={shown}
                onClick={() => setShown(!shown)}
                className="absolute top-0.5 left-0.5"
              >
                {shown ? <EyeOff aria-hidden /> : <Eye aria-hidden />}
              </Button>
            </div>
          </div>
          <Button type="submit" size="lg" className="w-full" disabled={model.signIn.busy}>
            دخول
          </Button>
        </form>
        <p role="alert" className="min-h-[1lh] text-red">
          {model.signIn.error}
        </p>
      </div>
    </main>
  );
}
