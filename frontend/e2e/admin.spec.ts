import { test, expect, type Page } from "@playwright/test";
import { randomUUID } from "node:crypto";

test("reader moderation, staff badges, Discover bans and lettered releases", async ({
  page,
  browser,
}) => {
  test.skip(
    process.env.TEST_DISPOSABLE !== "yes" || process.env.TEST_ADMIN !== "yes",
    "Requires its own empty test installation",
  );
  const user = "reader" + Date.now(),
    password = "A1!"+randomUUID();
  const button = (p: Page, name: string) =>
    p.getByRole("button", { name, exact: true });
  const login = async (p: Page, path: string, name: string, pw: string) => {
    await p.goto(path);
    await p.getByLabel("Username").fill(name);
    await p.getByLabel("Password", { exact: true }).fill(pw);
    await button(p, "Sign in").click();
  };
  const widths = async (p: Page) => {
    for (const width of [320, 360, 390, 768, 1280]) {
      await p.setViewportSize({ width, height: 800 });
      await expect
        .poll(() => p.evaluate(() => document.documentElement.scrollWidth))
        .toBeLessThanOrEqual(width);
    }
    await p.setViewportSize({ width: 360, height: 800 });
  };
  page.on("dialog", (d) => d.accept());
  await login(page, "/backup", "admin", process.env.ADMIN_PASSWORD!);
  const title = "Lily Field";
  const fixture = {
    version: 4,
    entries: [
      {
        id: 1,
        title,
        manga: 812345,
        source_title: title,
        source_format: "manhwa",
        source_summary: "Journey",
        source_genres: "Fantasy",
        source_tags: "Magic",
        chapter: "40.1",
        status: "Reading",
        added: "2026-01-03",
        modified: "2026-01-03",
        manual_json: JSON.stringify(
          ["2", "25", "42a", "42e", "42b-c", "42d"].map((label) => ({ label })),
        ),
      },
    ],
    history: [],
    chapters: [],
  };
  await page.getByLabel("Backup file").setInputFiles({
    name: "test.json",
    mimeType: "application/json",
    buffer: Buffer.from(JSON.stringify(fixture)),
  });
  await button(page, "Restore library").click();
  await expect(page.getByRole("status").filter({hasText:"Library restored"})).toBeVisible();
  await page.goto("/title/1");
  await expect(page.locator(".latestBadge")).toContainText("42e");
  await expect(page.locator(".releaseRow").nth(2)).toContainText("42b-c");
  await expect(page.locator(".sourceWarning")).toHaveCount(0);
  await page.getByLabel("Comment", { exact: true }).fill("Hello");
  await button(page, "Post comment").click();
  await expect(page.locator(".comment .staff")).toHaveText("Admin");
  await page.getByLabel("Account menu").click();
  await page.locator(".account").getByText("Admin panel").click();
  await page.getByText("Add reader", { exact: true }).click();
  await page.getByLabel("Username").fill(user);
  await page.getByLabel("Initial password", { exact: true }).fill(password);
  await button(page, "Create reader").click();
  await page.locator(".readerCard").first().click();
  await page.getByLabel("Custom badges").fill("Early reader, Collector");
  await page.getByLabel("Display name").fill("Lily");
  await button(page, "Save reader").click();
  await expect(page.getByRole("status")).toHaveText("Reader updated");
  await widths(page);
  const feed = "/discover/manhwa?q=Lily";
  await page.goto(feed);
  await page.locator(".banTitle").click();
  await expect(page.locator(".discoveryTile")).toHaveCount(0);
  await page.goto("/admin?tab=bans");
  await expect(page.getByText(title, { exact: true })).toBeVisible();
  await widths(page);
  await button(page, "Unban").click();
  await expect(page.getByRole("status")).toHaveText("Restored to Discover");
  await page.goto(feed);
  await expect(page.locator(".discoveryTile")).toHaveCount(1);
  await widths(page);
  const guest = await browser.newPage({
    baseURL: process.env.TEST_URL,
    viewport: { width: 360, height: 800 },
  });
  try {
    await login(guest, "/admin", user, password);
    await guest.getByRole("button",{name:"Skip",exact:true}).click();
    await expect.poll(async()=> (await (await guest.request.get("/api/me")).json()).welcome_step).toBe(6);
    await expect(
      guest.getByRole("heading", { name: "Dashboard" }),
    ).toBeVisible();
    await expect(guest.getByText("Admin panel")).toHaveCount(0);
    await guest.goto("/profile");
    await expect(guest.locator(".rank").first()).toBeVisible();
    await widths(guest);
    const { csrf } = await (await guest.request.get("/api/session")).json();
    const linked = await guest.request.post("/api/library", {
      headers: { "X-CSRF-TOKEN": csrf },
      data: { title, manga: 812345, chapter: "4" },
    });
    expect(linked.ok()).toBeTruthy();
    await guest.goto(feed);
    await expect(guest.locator(".discoveryTile")).toHaveCount(1);
    await expect(guest.locator(".banTitle")).toHaveCount(0);
    await guest.locator(".coverLink").click();
    await guest.getByLabel("Comment", { exact: true }).fill("Thanks");
    await button(guest, "Post comment").click();
    await expect(guest.locator(".comment .rank").first()).toHaveText(
      "Collector",
    );
    await page.goto("/admin");
    await page.locator(".readerCard").first().click();
    await page.getByLabel("Activity type").selectOption("comments");
    await expect(page.getByText("Thanks")).toBeVisible();
    await button(page, "Ban reader").click();
    await expect(button(page, "Unban reader")).toBeVisible();
    await guest.reload();
    await expect(button(guest, "Sign in")).toBeVisible();
    await button(page, "Unban reader").click();
    await expect(button(page, "Ban reader")).toBeVisible();
  } finally {
    await guest.close();
  }
});
