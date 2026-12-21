import { expect, test } from "@playwright/test";

test.use({ hasTouch: true });
test("tour resumes, plays locally and stays dismissed across sessions", async ({
  page,
}) => {
  let step = 0,
    writes = 0;
  const assets: string[] = [];
  page.on("request", (r) => {
    if (r.url().includes(".webp")) assets.push(r.url());
  });
  await page.route("**/api/**", async (r) => {
    const path = new URL(r.request().url()).pathname.slice(5);
    if (path === "me/welcome") {
      step = r.request().postDataJSON().step;
      writes++;
      return r.fulfill({ status: 204 });
    }
    const data: Record<string, unknown> = {
      session: { authenticated: true, csrf: "fixture" },
      me: { role: "READER", username: "Aster", welcome_step: step },
      "account/time-zone":
        r.request().method() === "GET"
          ? ["Asia/Kolkata"]
          : { zone: "Asia/Kolkata" },
      "access/options": {},
      inbox: [],
      notices: { items: [] },
      library: { rows: [], total: 0 },
      "recommendations/more": {
        items: [],
        more: false,
        needsPreferences: true,
      },
    };
    return path in data
      ? r.fulfill({ json: data[path] })
      : r.fulfill({ status: 404, json: {} });
  });
  await page.setViewportSize({ width: 360, height: 780 });
  await page.goto("/settings");
  const dialog = page.locator(".atlas");
  await expect(dialog).toContainText("Welcome, Aster");
  const next = dialog.getByRole("button", { name: "Next" });
  await next.tap();
  await dialog.getByText("Add Aster Tide", { exact: false }).tap();
  await expect.poll(() => step).toBe(1);
  await page.reload();
  await expect(dialog).toContainText("Give a story a home");
  await page.keyboard.press("ArrowRight");
  await expect(dialog).toContainText("Keep your place");
  await dialog.locator(".atlasTry").tap();
  await expect(dialog).toContainText("Ch. 13");
  await page.emulateMedia({ reducedMotion: "reduce" });
  for (const width of [320, 390, 768, 1280]) {
    await page.setViewportSize({ width, height: width === 320 ? 625 : 810 });
    expect(
      await dialog.evaluate((el) => el.scrollWidth <= el.clientWidth),
    ).toBe(true);
  }
  await next.click();
  await next.click();
  await expect(dialog).toContainText("A note from Lily");
  await next.click();
  await dialog.getByRole("button", { name: "Open my library" }).click();
  await expect.poll(() => step).toBe(6);
  await expect(page).toHaveURL(/library$/);
  const saved = writes;
  assets.length = 0;
  await page.goto("/settings");
  await expect(page.getByText("Replay welcome tour")).toBeVisible();
  await expect(dialog).toHaveCount(0);
  expect(
    assets.filter((x) => /star-atlas|living-gallery|lantern-hall/.test(x)),
  ).toHaveLength(0);
  await page.route("**/*star-atlas*.webp", (r) => r.abort());
  await page.getByText("Replay welcome tour").click();
  await expect(dialog).toBeVisible();
  await page.keyboard.press("Escape");
  await expect(dialog).toHaveCount(0);
  expect(writes).toBe(saved);
  await page.goto("/picks");
  await expect(page.getByText("What do you love to read?")).toBeVisible();
});
