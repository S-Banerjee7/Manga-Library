import { test, expect } from "@playwright/test";
test("personal genres, tags, filters, rename, removal and source reset", async ({
  page,
}) => {
  test.skip(process.env.TEST_DISPOSABLE !== "yes", "Use a disposable database");
  await page.goto("/genres");
  await expect(page.getByLabel("Username")).toHaveValue("");
  await page.getByLabel("Username").fill("admin");
  await page.getByLabel("Password", { exact: true }).fill(process.env.ADMIN_PASSWORD!);
  const button = (name: string) =>
    page.getByRole("button", { name, exact: true });
  await button("Sign in").click();
  const title = "Test Shelf " + Date.now();
  await button("Add title").click();
  await page.getByRole("dialog").getByLabel("Title").fill(title);
  await button("Add to library").click();
  await button("Edit genres").click();
  await page.getByLabel("New genre").fill("Fantasy");
  await button("Save genres").click();
  await expect(
    page.locator(".term-editor").first().locator(".chip"),
  ).toHaveCount(1);
  await button("Edit tags").click();
  await page.getByLabel("New tag").fill("Time Travel");
  await button("Save tags").click();
  await page.getByRole("link", { name: "Browse all" }).click();
  await expect(button("Edit Fantasy")).toBeVisible();
  await button("Edit Fantasy").click();
  await page.getByLabel("New name").fill("Epic Fantasy");
  page.on("dialog", (d) => d.accept());
  await button("Rename").click();
  await expect(button("Edit Epic Fantasy")).toBeVisible();
  await page
    .getByRole("link", { name: /Epic Fantasy/ })
    .first()
    .click();
  await expect(page.getByRole("heading", { name: title })).toBeVisible();
  await expect(page.getByLabel("All genres")).toHaveValue("Epic Fantasy");
  await page.getByLabel("All tags").selectOption("Time Travel");
  await page.getByRole("heading", { name: title }).click();
  await button("Edit tags").click();
  await button("Remove Time Travel").click();
  await button("Save tags").click();
  await expect(page.getByText("No tags assigned.")).toBeVisible();
  await button("Reset tags to source").click();
  await expect(button("Reset tags to source")).toHaveCount(0);
  await page.setViewportSize({ width: 390, height: 844 });
  await page.getByRole("link", { name: "Browse all" }).click();
  await expect(button("Edit Epic Fantasy")).toBeVisible();
  expect(
    await page.evaluate(() => document.documentElement.scrollWidth),
  ).toBeLessThanOrEqual(390);
  await button("Edit Epic Fantasy").click();
  await button("Remove from all").click();
  await expect(button("Edit Epic Fantasy")).toHaveCount(0);
  await page.reload();
  await expect(button("Edit Epic Fantasy")).toHaveCount(0);
  await button("Add to title").click();
  await expect(page.getByRole("dialog").getByText(title)).toBeVisible();
  await page.getByRole("dialog").getByText(title).click();
  await button("Remove").click();
  await expect(page.getByRole("heading", { name: "My Library" })).toBeVisible();
});
