import { test, expect } from "@playwright/test";
import { randomUUID } from "node:crypto";

test("reader validation, duplicate errors and last sign-in wins", async ({page, browser}) => {
  test.skip(process.env.TEST_DISPOSABLE !== "yes", "Disposable installation only");
  const user = "reader_" + Date.now(), password = randomUUID();
  await page.goto("/admin");
  await page.getByLabel("Username").fill("admin");
  await page.getByLabel("Password").fill(process.env.ADMIN_PASSWORD!);
  await page.getByRole("button", {name:"Sign in"}).click();
  await page.getByText("Add reader", {exact:true}).click();
  const form = page.locator(".readerCreate");
  const submit = form.getByRole("button", {name:"Create reader"});
  await form.getByLabel("Username").fill("Reader K");
  await form.getByLabel("Initial password").fill("short");
  await submit.click();
  await expect(form.getByRole("alert")).toContainText("username");
  await form.getByText("Use reader_k").click();
  await submit.click();
  await expect(form.getByRole("alert")).toContainText("9 more");
  await form.getByLabel("Username").fill(user);
  await form.getByLabel("Initial password").fill(password);
  await submit.click();
  await expect(form).toContainText("@" + user + " created");
  await form.getByLabel("Username").fill(user);
  await form.getByLabel("Initial password").fill(password);
  await submit.click();
  await expect(form.getByRole("alert")).toContainText("already taken");
  const first = await browser.newContext({baseURL:process.env.TEST_URL});
  const last = await browser.newContext({baseURL:process.env.TEST_URL});
  try {
    for (const ctx of [first, last]) {
      const {csrf} = await (await ctx.request.get("/api/session")).json();
      expect((await ctx.request.post("/api/login", {
        form: {username:user, password}, headers:{"X-CSRF-TOKEN":csrf}
      })).status()).toBe(204);
      expect((await ctx.request.get("/api/me")).status()).toBe(200);
    }
    expect((await first.request.get("/api/me")).status()).toBe(401);
    expect((await last.request.get("/api/me")).status()).toBe(200);
    expect((await page.request.get("/api/admin/readers")).status()).toBe(200);
    const {csrf} = await (await page.request.get("/api/session")).json();
    for (const manual of ["20", "45a", "48-50", "51"]) {
      const res = await page.request.post("/api/titles", {
        headers: {"X-CSRF-TOKEN":csrf}, data: {title:user + " " + manual, manual, chapter:"3"}
      });
      expect(res.ok()).toBeTruthy();
    }
    await page.setViewportSize({width:360,height:760});
    await page.getByLabel("Search library").fill(user);
    await page.getByRole("button",{name:"Search filters"}).click();
    await page.getByLabel("Minimum published chapters").fill("45");
    await page.getByLabel("Maximum published chapters").fill("50");
    await page.getByRole("button",{name:"Search",exact:true}).click();
    await expect(page.locator(".book")).toHaveCount(2);
    await expect(page.getByLabel("Newest")).toHaveValue("Published chapters");
    await page.getByLabel("Minimum published chapters").fill("");
    await page.getByLabel("Maximum published chapters").fill("20");
    await expect(page.locator(".book")).toHaveCount(1);
    await expect(page.locator(".book").first()).toContainText(user + " 20");
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(360);
  } finally {
    await first.close();
    await last.close();
  }
});
