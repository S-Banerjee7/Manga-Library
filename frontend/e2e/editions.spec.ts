import { test, expect } from "@playwright/test";
test("correct an edition on mobile, undo, discuss and inspect activity", async ({
  page,
}) => {
  test.skip(
    process.env.TEST_DISPOSABLE !== "yes",
    "Requires an empty disposable server",
  );
  page.on("dialog", (d) => d.accept());
  const button = (name: string) =>
    page.getByRole("button", { name, exact: true });
  await page.goto("/backup");
  await expect(page.getByLabel("Username")).toHaveValue("");
  await page.getByLabel("Username").fill("admin");
  await page.getByLabel("Password", { exact: true }).fill(process.env.ADMIN_PASSWORD!);
  await button("Sign in").click();
  const record = {
    id: 1,
    title: "Orchid Novel",
    manga: 91870,
    source_title: "Orchid Review",
    source_summary: "A journey",
    source_format: "novel",
    source_genres: "Action",
    source_tags: "Adventure",
    chapter: "85.5",
    status: "Reading",
    added: "2026-01-03",
    modified: "2026-01-03",
    sync_state: "review",
    manual_json: JSON.stringify([{ label: "73-75" }]),
    reading_url: "https://example.org/test",
  };
  await page.getByLabel("Backup file").setInputFiles({
    name: "test.json",
    mimeType: "application/json",
    buffer: Buffer.from(
      JSON.stringify({
        version: 4,
        chapters: [],
        history: [],
        entries: [record],
      }),
    ),
  });
  await button("Restore library").click();
  await expect(page.getByRole("status")).toHaveText("Library restored");
  await page.setViewportSize({ width: 360, height: 800 });
  await page.goto("/review");
  await button("Later").click();
  await button("Undo match change").click();
  await button("Confirm").click();
  await expect(page.getByRole("status")).toHaveText("Match confirmed");
  await page.getByLabel("Review queue").selectOption("matched");
  await page.locator(".reviewSummary h3 a").first().click();
  await expect(page.locator(".sourceWarning")).toContainText("ahead");
  await expect(page.locator(".latestBadge")).toContainText("75");
  await button("Review match").click();
  await page.getByLabel("Edition", { exact: true }).selectOption("manhwa");
  await button("Unlink match").click();
  await button("Confirm unlink").click();
  await expect(page.locator(".detail")).toContainText("manhwa");
  await expect(page.getByLabel(/Current chapter for/)).toHaveValue("85.5");
  await button("Undo match change").click();
  await expect(page.locator(".detail")).toContainText("novel");
  await expect(page.locator(".releaseRow")).toContainText("73-75");
  await button("Review match").click();
  await page
    .getByLabel("Search for a title")
    .fill("https://mangabaka.org/novel/91870");
  await Promise.all([
    page.waitForResponse((r) => r.url().includes("explore?q=https") && r.ok()),
    page.getByLabel("Search for a title").press("Enter"),
  ]);
  await button("Use match").click();
  await expect(page.getByRole("status")).toHaveText("Match saved");
  await page.getByLabel("Comment", { exact: true }).fill("The orchid blooms");
  await page.getByLabel("Spoiler", { exact: true }).check();
  await button("Post comment").click();
  await page.getByText("Show spoiler").click();
  await expect(page.getByText("The orchid blooms")).toBeVisible();
  await expect
    .poll(() => page.evaluate(() => document.documentElement.scrollWidth))
    .toBeLessThanOrEqual(360);
  const titleURL = page.url();
  await button("+1").click();
  await expect(page.getByLabel(/Current chapter for/)).toHaveValue("86.5");
  await page.goto("/analytics");
  for (const name of ["Reading activity", "All-time reading activity"])
    await expect(page.getByRole("heading", { name, exact: true })).toBeVisible();
  await expect(page.getByText(/1 progress update/)).toBeVisible();
  await page.getByLabel("Activity period").selectOption("7");
  await expect(page.getByText(/1 progress update/)).toBeVisible();
  await page.locator("a.metricBar").filter({ hasText: "novel" }).click();
  await expect(page.getByLabel("All formats")).toHaveValue("novel");
  await expect(page.locator(".book")).toHaveCount(1);
  await page.goto(titleURL);
  await button("Remove").click();
  await expect(page.getByRole("heading", { name: "My Library" })).toBeVisible();
});
