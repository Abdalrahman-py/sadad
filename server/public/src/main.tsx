import "@fontsource-variable/inter";
import "@fontsource/tajawal/400.css";
import "@fontsource/tajawal/500.css";
import "@fontsource/tajawal/700.css";
import "./index.css";
import { CSPProvider } from "@base-ui/react/csp-provider";
import { DirectionProvider } from "@base-ui/react/direction-provider";
import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { App } from "./App";
import { createApi } from "./api";
import { Controller } from "./controller";
import { ControllerProvider } from "./react/controller-context";
import { initSentry } from "./scrub";
import { supabaseSession } from "./session";

// Crash reporting starts only when the build carried a DSN (a GitHub Pages variable);
// otherwise nothing is sent.
initSentry(import.meta.env.VITE_SENTRY_DSN);

const root = document.getElementById("app") as HTMLElement;

// GitHub Pages cannot send frame-ancestors (docs/adr/003-dashboard-hosting.md), so a framed copy
// refuses to run instead of offering its buttons to a clickjacking page.
if (window.top !== window.self) {
  root.textContent = "افتح لوحة سدد في نافذة مستقلة.";
} else {
  const session = supabaseSession();
  let controller: Controller | undefined;
  const api = createApi({
    jwt: async () => (await session.current())?.jwt ?? null,
    onUnauthorized: () => controller?.unauthorized(),
  });
  controller = new Controller(session, api);
  // style-src 'self' with no nonce: Base UI must not write <style> elements (docs/dashboard-react.md).
  createRoot(root).render(
    <StrictMode>
      <CSPProvider disableStyleElements>
        <DirectionProvider direction="rtl">
          <ControllerProvider controller={controller}>
            <App />
          </ControllerProvider>
        </DirectionProvider>
      </CSPProvider>
    </StrictMode>,
  );
  void controller.start();
}
