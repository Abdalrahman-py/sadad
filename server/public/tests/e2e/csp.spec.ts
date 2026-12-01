// Runs on the production build, where the CSP meta tag is in force (playwright.config.ts).
import { expect, test } from "./fixtures";

test("the placeholder app loads on the dark tokens with self-hosted fonts", async ({
  page,
  baseURL,
}) => {
  const fonts: string[] = [];
  page.on("request", (request) => {
    if (request.resourceType() === "font") fonts.push(request.url());
  });

  await page.goto("/");
  await expect(page.getByRole("heading", { level: 1, name: "دخول لوحة إدارة سدد" })).toBeVisible();
  await page.evaluate(() => document.fonts.ready);

  const colors = await page.evaluate(() => ({
    body: getComputedStyle(document.body).backgroundColor,
    ground: getComputedStyle(document.documentElement).getPropertyValue("--ground").trim(),
  }));
  expect(colors.ground).toBe("#08090a");
  expect(colors.body).toBe("rgb(8, 9, 10)");

  const loaded = await page.evaluate(() =>
    [...document.fonts].filter((face) => face.status === "loaded").map((face) => face.family),
  );
  expect(loaded.map((family) => family.replaceAll('"', ""))).toEqual(
    expect.arrayContaining(["Inter Variable", "Tajawal"]),
  );

  const origin = new URL(baseURL as string).origin;
  expect(fonts.length).toBeGreaterThan(0);
  for (const url of fonts) expect(new URL(url).origin).toBe(origin);
});

test.describe("control", () => {
  // This test breaks the policy on purpose and reads the events itself.
  test.use({ cspGate: false });

  test("an injected <style> is reported as a style-src-elem violation", async ({ page }) => {
    await page.goto("/");
    await expect(
      page.getByRole("heading", { level: 1, name: "دخول لوحة إدارة سدد" }),
    ).toBeVisible();
    await page.evaluate(() => {
      const style = document.createElement("style");
      style.textContent = "body { color: red }";
      document.head.append(style);
    });
    await expect
      .poll(() => page.evaluate(() => window.__cspViolations ?? []))
      .toContainEqual(expect.stringMatching(/^style-src-elem /));
  });
});
