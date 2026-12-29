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
  for (const guidance of ["Fix a mistake", "separate reread", "Completed", "Finished", "Dropped"])
    await expect(dialog).toContainText(guidance);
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
    assets.filter((x) => /star-atlas|living-gallery|lantern-hall|reading-nook|silk-bookmark|wisteria-bridge/.test(x)),
  ).toHaveLength(0);
  await page.route("**/*lantern-hall*.webp", (r) => r.abort());
  await page.getByText("Replay welcome tour").click();
  await expect(dialog).toBeVisible();
  await page.keyboard.press("Escape");
  await expect(dialog).toHaveCount(0);
  expect(writes).toBe(saved);
  await page.goto("/picks");
  await expect(page.getByText("What do you love to read?")).toBeVisible();
});

test("existing readers can always revisit the latest tour without changing account state", async ({
  page,
}) => {
  const writes: string[] = [];
  await page.route("**/api/**", async (r) => {
    const path = new URL(r.request().url()).pathname.slice(5);
    if (path === "me/welcome") writes.push(path);
    const data: Record<string, unknown> = {
      session: { authenticated: true, csrf: "fixture" },
      me: { role: "READER", username: "Aster", welcome_step: null },
      "account/time-zone":
        r.request().method() === "GET"
          ? ["Asia/Kolkata"]
          : { zone: "Asia/Kolkata" },
      "access/options": {},
      notices: { items: [] },
      inbox: [],
    };
    return path in data
      ? r.fulfill({ json: data[path] })
      : r.fulfill({ status: 404, json: {} });
  });
  await page.goto("/settings");
  const dialog = page.locator(".atlas");
  for (const width of [375, 1280]) {
    await page.setViewportSize({ width, height: 810 });
    await expect(page.getByText("Replay welcome tour")).toBeVisible();
    await page
      .getByRole("button", { name: "Welcome tour", exact: true })
      .click();
    await expect(dialog).toHaveCount(0);
    await page.getByText("Replay welcome tour").click();
    await expect(dialog).toContainText("Every page leaves a trail");
    await expect(dialog).toContainText("manga, webtoons and novels");
    await expect(dialog.locator(".atlasSky")).toHaveAttribute("src",/lantern-hall/);
    for (let i = 0; i <= 5; i++) {
      if (i) await dialog.getByText("Next", { exact: true }).click();
      {
        await expect(dialog.locator(".atlasSky")).toHaveAttribute(
          "src",
          [/lantern-hall/,/reading-nook/,/silk-bookmark/,/star-atlas/,/wisteria-bridge/,/living-gallery/][i],
        );
        await expect
          .poll(() =>
            dialog
              .locator(".atlasSky")
              .evaluate((el) => (el as HTMLImageElement).naturalWidth),
          )
          .toBeGreaterThan(width > 720 ? 1500 : 500);
        if(width<=720)expect(await dialog.locator(".atlasSky").evaluate(el=>(el as HTMLImageElement).naturalWidth)).toBeLessThan(800);
      }
    }
    await dialog.getByRole("button", { name: "Done" }).click();
    await expect(dialog).toHaveCount(0);
    await expect(page).toHaveURL(/settings$/);
    await page.reload();
  }
  expect(writes).toEqual([]);
});

test("new reader inbox notification opens Admin with Readers selected", async ({
  page,
}) => {
  await page.route("**/api/**", async (r) => {
    const path = new URL(r.request().url()).pathname.slice(5);
    const data: Record<string, unknown> = {
      session: { authenticated: true, csrf: "fixture" },
      me: { role: "ADMIN", username: "admin", welcome_step: null },
      "account/time-zone": ["Asia/Kolkata"],
      "access/options": {},
      inbox: [],
      notices: {
        tab: "general",
        items: [
          "A new reader joined.",
          "A reader connected a Telegram chat.",
          "Monthly backup verified.",
          "A comment needs review.",
          "Gmail disconnected.",
        ].map((message, id) => ({
          id: id + 1,
          created: "2026-12-20T00:00:00Z",
          message,
          opened: 0,
          topic: 0,
        })),
      },
      library: { rows: [], total: 0 },
      "admin/readers": [
        {
          id: 2,
          username: "Aster",
          role: "READER",
          titles: 0,
          posts: 0,
          joined_via: "manual",
        },
      ],
    };
    return path in data
      ? r.fulfill({ json: data[path] })
      : r.fulfill({ status: 404, json: {} });
  });
  await page.goto("/");
  await page.getByRole("button", { name: /Release inbox/ }).click();
  const links = page.locator(".inboxItems a");
  await expect(links).toHaveCount(5);
  expect(
    await links.evaluateAll((els) => els.map((el) => el.getAttribute("href"))),
  ).toEqual([
    "/admin?tab=readers",
    "/admin?tab=telegram",
    "/backup#database",
    "/admin#moderation",
    "/settings#gmail",
  ]);
  await links.first().click();
  await expect(page).toHaveURL(/admin\?tab=readers$/);
  await expect(page.locator(".adminTabs [aria-current=page]")).toHaveText(
    "Readers",
  );
  await expect(page.locator(".readerCard").first()).toContainText("Aster");
});
