import type { Screen } from "./model";
import { useModel } from "./react/controller-context";

// Every screen is a placeholder until its ticket ports it (190-196).
const TITLES: Record<Screen | "signIn", string> = {
  signIn: "تسجيل الدخول",
  tasks: "المهام",
  stores: "المتاجر",
  store: "صفحة المتجر",
  create: "متجر جديد",
  audit: "سجل الإدارة",
};

export function App() {
  const model = useModel();
  if (model.booting) {
    return (
      <main className="grid min-h-screen place-items-center text-faint">
        <p role="status">جارٍ التحميل…</p>
      </main>
    );
  }
  const title = TITLES[model.caller ? model.screen : "signIn"];
  return (
    <main className="grid min-h-screen place-items-center bg-background text-foreground">
      <section className="flex flex-col items-center gap-2 text-center">
        <h1 className="text-xl font-bold">{title}</h1>
        <p className="text-muted-foreground">قيد النقل</p>
        <p className="text-sm text-faint" dir="ltr">
          Sadad Admin
        </p>
      </section>
    </main>
  );
}
