import type { Screen } from "./model";
import { useModel } from "./react/controller-context";
import { Placeholder } from "./screens/Placeholder";
import { Shell } from "./screens/Shell";
import { SignIn } from "./screens/SignIn";

// Screens stay placeholders until their tickets port them (192-196). The store page has no
// title: its sheet header shows breadcrumbs.
const TITLES: Record<Screen, string> = {
  tasks: "المهام",
  stores: "المتاجر",
  store: "",
  create: "إنشاء متجر",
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
  if (!model.caller) return <SignIn />;
  return (
    <Shell>
      <Placeholder key={model.screen} title={TITLES[model.screen]} />
    </Shell>
  );
}
