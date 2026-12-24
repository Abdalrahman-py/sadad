import { API_BASE, SUPABASE_URL } from "../../src/config";
import { auditEvent, jwtFor, overview, storeRow } from "../data";
import { expect, test } from "./fixtures";

for (const width of [1440, 390]) {
  test(`palette and audit under the CSP at ${width}`, async ({ page }) => {
    await page.setViewportSize({ width, height: 800 });
    await page.route(`${SUPABASE_URL}/auth/v1/**`, (route) =>
      route.fulfill({
        json: {
          access_token: jwtFor("admin"),
          token_type: "bearer",
          expires_in: 3600,
          expires_at: Math.floor(Date.now() / 1000) + 3600,
          refresh_token: "r",
          user: {
            id: "6c1f0e4a-0000-4000-8000-000000000001",
            aud: "authenticated",
            app_metadata: { role: "admin" },
            user_metadata: {},
            created_at: "",
          },
        },
      }),
    );
    await page.route("https://api.github.com/**", (route) =>
      route.fulfill({
        json: { tag_name: "v1.4.0", published_at: "2026-10-15T09:00:00Z", body: null, assets: [] },
      }),
    );
    await page.route(`${API_BASE}/**`, (route) => {
      const path = new URL(route.request().url()).pathname;
      const json = path.endsWith("/session")
        ? { ok: true, claimed: true }
        : path.endsWith("/overview")
          ? { ok: true, overview }
          : path.endsWith("/stores")
            ? { ok: true, stores: [storeRow()], nextCursor: null }
            : path.endsWith("/audit")
              ? { ok: true, events: [auditEvent()], nextCursor: null }
              : { ok: true, installations: [], nextCursor: null };
      return route.fulfill({ json });
    });
    await page.goto("/");
    await page.getByLabel("البريد الإلكتروني").fill("admin@sadad.test");
    await page.getByLabel("كلمة المرور", { exact: true }).fill("correct horse battery");
    await page.getByRole("button", { name: "دخول", exact: true }).click();
    await expect(page.getByRole("heading", { level: 1, name: "المهام" })).toBeVisible();
    const box = page.getByRole("dialog", { name: "بحث وأوامر" });
    await page.keyboard.press("Control+k");
    await expect(box.getByRole("combobox")).toBeFocused();
    await page.keyboard.type("corner");
    await expect(box.getByRole("option").first()).toContainText("corner-shop");
    await page.keyboard.press("Escape");
    await expect(box).toHaveCount(0);
    if (width === 390) {
      await page.getByRole("button", { name: "القائمة" }).click();
      await page.getByRole("dialog").getByRole("button", { name: "بحث" }).click();
      await expect(box.getByRole("combobox")).toBeFocused();
      await page.waitForTimeout(600);
      await expect(box.getByRole("combobox")).toBeFocused();
      await page.keyboard.press("Escape");
      await expect(box).toHaveCount(0);
    }
    await page.keyboard.press("g");
    await page.keyboard.press("a");
    await expect(page.getByRole("heading", { level: 1, name: "سجل الإدارة" })).toBeVisible();
    await expect(page.getByText("اعتماد هاتف")).toBeVisible();
    await page.getByRole("button", { name: /النوع/ }).click();
    await page.getByRole("menuitemradio", { name: "قراءات الدفتر" }).click();
    await expect(page.getByRole("button", { name: /قراءات الدفتر/ })).toBeVisible();
    await expect(page.getByRole("menu")).toHaveCount(0);
    const overflow = await page.evaluate(() => document.documentElement.scrollWidth - innerWidth);
    expect(overflow).toBeLessThanOrEqual(0);
    await page.keyboard.press("/");
    await expect(box).toBeVisible();
  });
}
