// Every e2e test imports `test` from here: it fails at teardown when the page broke the CSP or
// logged a console error. A test that provokes a violation on purpose sets `cspGate: false`.
import { test as base } from "@playwright/test";

export { expect } from "@playwright/test";

declare global {
  interface Window {
    __cspViolations?: string[];
  }
}

/** Records every securitypolicyviolation event on the page, from the first script on. */
export const recordViolations = () => {
  window.__cspViolations = [];
  document.addEventListener("securitypolicyviolation", (event) => {
    window.__cspViolations?.push(
      `${event.effectiveDirective} ${event.blockedURI} ${(event.sample || "").slice(0, 80)}`,
    );
  });
};

export const test = base.extend<{ cspGate: boolean; gate: undefined }>({
  cspGate: [true, { option: true }],
  gate: [
    async ({ page, cspGate }, use) => {
      const errors: string[] = [];
      await page.addInitScript(recordViolations);
      page.on("console", (message) => {
        if (message.type() === "error") errors.push(message.text());
      });
      page.on("pageerror", (error) => errors.push(String(error)));
      await use(undefined);
      if (!cspGate) return;
      const violations = page.isClosed()
        ? []
        : await page.evaluate(() => window.__cspViolations ?? []).catch(() => []);
      if (violations.length || errors.length) {
        throw new Error(
          `CSP violations: ${JSON.stringify(violations)}\nConsole errors: ${JSON.stringify(errors)}`,
        );
      }
    },
    { auto: true },
  ],
});
