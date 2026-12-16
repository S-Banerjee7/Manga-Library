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
  } finally {
    await first.close();
    await last.close();
  }
});
