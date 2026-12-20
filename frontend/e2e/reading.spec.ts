import { expect, test } from "@playwright/test";

test("public pages work signed out without JavaScript", async ({
  browser,
  baseURL,
}) => {
  const context = await browser.newContext({
    javaScriptEnabled: false,
    baseURL,
    viewport: { width: 320, height: 740 },
  });
  const p = await context.newPage();
  await p.goto("/about.html");
  await expect(p.locator("h1")).toHaveText("Glypharyn");
  await p
    .getByRole("link", { name: "Privacy Policy", exact: true })
    .first()
    .click();
  await expect(p).toHaveURL(/\/privacy\.html$/);
  await expect(p.locator("main")).toContainText("gmail.send");
  await expect(p.locator("main")).toContainText("deletion");
  await p.locator('footer a[href="/terms.html"]').click();
  await expect(p.locator("h1")).toContainText("Glypharyn");
  expect(await p.evaluate(() => document.documentElement.scrollWidth)).toBe(
    320,
  );
  await context.close();
});

test.use({ hasTouch: true });

test("slow saves, status confirmation, filter links and independent notification switches", async ({
  page,
}) => {
  await page.emulateMedia({ reducedMotion: "reduce" });
  await page.setViewportSize({ width: 320, height: 760 });
  let entry = {
    id: 7,
    title: "Winter Moon",
    favorite: false,
    bookmark: false,
    revision: 0,
    chapter: "0",
    status: "Reading",
    rating: 4,
    format: "manhwa",
    publication: "completed",
    sync_state: "matched",
    manga: 8,
  };
  const writes: number[] = [];
  const topics = { mail_topics: 0, chat_topics: 0 };
  let release!: () => void;
  const wait = new Promise<void>((resolve) => {
    release = resolve;
  });
  let fail = false;
  await page.route("**/api/**", async (r) => {
    const url = new URL(r.request().url()),
      path = url.pathname.slice(5);
    const json = (value: unknown) => r.fulfill({ json: value });
    if (path === "library/7/quick") {
      const change = r.request().postDataJSON();
      writes.push(change.revision);
      await wait;
      if (fail || change.revision !== entry.revision)
        return r.fulfill({
          status: 409,
          json: { message: "Changed elsewhere" },
        });
      entry = {
        ...entry,
        ...change,
        revision: entry.revision + ("bookmark" in change ? 0 : 1),
      };
      return json(entry);
    }
    if (path === "account/topics") {
      if (r.request().method() === "POST") {
        const { channel, bit, enabled } = r.request().postDataJSON();
        const k = channel === "mail" ? "mail_topics" : "chat_topics";
        topics[k] = enabled ? topics[k] | bit : topics[k] & ~bit;
        return r.fulfill({ status: 204 });
      }
      return json(topics);
    }
    const visible =
      !(
        url.searchParams.get("manageable") === "true" &&
        ["Completed", "Dropped"].includes(entry.status)
      ) &&
      (!url.searchParams.get("status") ||
        url.searchParams.get("status") === entry.status);
    const data: Record<string, unknown> = {
      session: { authenticated: true, csrf: "fixture" },
      "account/time-zone":
        r.request().method() === "GET"
          ? ["Asia/Kolkata"]
          : { zone: "Asia/Kolkata" },
      me: {
        role: "READER",
        username: "Test",
        verified_email: "reader@example.org",
        email_chapters: "off",
      },
      "access/options": { email: true },
      inbox: [],
      notices: { items: [] },
      "library/7": entry,
      "library/7/chapters": [],
      history: [],
      labels: { genres: [], tags: [] },
      analytics: {
        total: 1,
        reading: 1,
        completed: 0,
        average: 4,
        ratings: [],
        statuses: [],
        collections: [],
      },
      library: { rows: visible ? [entry] : [], total: visible ? 1 : 0 },
    };
    if (path in data) return json(data[path]);
    return r.fulfill({ status: 404, json: {} });
  });
  await page.goto("/title/7");
  const buttons = page.locator(".detailName .readingActions>button");
  await expect(buttons).toHaveCount(4);
  for (const width of [320, 360, 390, 768, 1280]) {
    await page.setViewportSize({ width, height: 760 });
    const sizes = await buttons.evaluateAll((b) =>
      b.map((el) => el.getBoundingClientRect().width),
    );
    expect(sizes).toEqual([44, 44, 44, 44]);
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth),
    ).toBeLessThanOrEqual(width);
  }
  // Wide keyboard interaction and narrow touch interaction use the same component.
  await buttons.last().press("Enter");
  await expect(page.getByRole("dialog")).toBeVisible();
  await page.keyboard.press("Escape");
  await expect(buttons.last()).toBeFocused();
  await page.setViewportSize({ width: 360, height: 760 });
  await buttons.nth(2).tap();
  await buttons.nth(0).click();
  await buttons.nth(1).click();
  for (const index of [0, 1, 2])
    await expect(buttons.nth(index)).toHaveAttribute("aria-pressed", "true");
  await expect.poll(() => writes.length).toBe(1);
  release();
  await expect(page.getByText("Save details", { exact: true })).toBeEnabled();
  expect(writes).toEqual([0, 1, 1]);
  expect(entry.status).toBe("Completed");
  await buttons.last().tap();
  page.once("dialog", (d) => d.dismiss());
  const drop = page.getByRole("button", { name: "Dropped", exact: true });
  await drop.tap();
  expect(writes).toHaveLength(3);
  page.once("dialog", (d) => d.accept());
  await drop.tap();
  await expect(page.locator(".freezeNote")).toBeVisible();
  await expect(
    page.getByLabel("Current chapter for Winter Moon"),
  ).toBeDisabled();
  await expect(page.getByText("Save details", { exact: true })).toBeEnabled();
  await page.goto("/chapters");
  await expect(page.getByText("No titles found.")).toBeVisible();
  await page.goto("/title/7");
  await buttons.last().tap();
  await drop.tap();
  await expect(
    page.getByLabel("Current chapter for Winter Moon"),
  ).toBeEnabled();
  await expect(page.locator(".readerTag")).toHaveText("Reading");
  fail = true;
  await buttons.nth(2).click();
  await expect(page.getByText("Changed elsewhere")).toBeVisible();
  await expect(buttons.nth(2)).toHaveAttribute("aria-pressed", "false");
  await page.goto("/");
  const links = page.locator(".totals>a");
  await expect(links).toHaveCount(3);
  await expect(links.nth(0)).toHaveAttribute("href", "/library");
  await expect(links.nth(1)).toHaveAttribute("href", "/library?status=Reading");
  await links.nth(2).click();
  await expect(page.getByLabel("All statuses")).toHaveValue("Completed");
  await expect(page.getByText("No titles found.")).toBeVisible();
  await page.addInitScript(() => (localStorage.theme = "light"));
  await page.goto("/settings");
  const switches = page.locator(".topicMatrix input");
  await expect(switches).toHaveCount(14);
  expect(
    await switches.evaluateAll((items) =>
      items.every((el) => el.clientWidth === 42 && el.clientHeight === 24),
    ),
  ).toBe(true);
  await expect(page.locator("html")).toHaveAttribute("data-theme", "light");
  await switches.nth(0).press("Space");
  await switches.nth(3).tap();
  await expect(switches.nth(3)).toBeEnabled();
  await page.reload();
  await expect(switches.nth(0)).toBeChecked();
  await expect(switches.nth(1)).not.toBeChecked();
  await expect(switches.nth(3)).toBeChecked();
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto("/title/7");
  await buttons.last().click();
  const dial = page.getByRole("dialog");
  await expect(dial).toBeVisible();
  const box = await dial.boundingBox();
  expect(box!.x + box!.width).toBeLessThanOrEqual(1440);
  expect(box!.y + box!.height).toBeLessThanOrEqual(900);
  await page.keyboard.press("Escape");
  await page.goto("/library");
  await expect(page.locator(".readerTag")).toHaveText("Reading");
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(
    1440,
  );
});
