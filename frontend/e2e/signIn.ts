import { expect, type Page } from "@playwright/test";
import { setTimeout as delay } from "node:timers/promises";

// The disposable browser suite shares one nginx login bucket across contexts.
// Only a confirmed rate limit can consume the single retry.
export async function signInAdmin(page: Page, path: string) {
  for (let attempt = 0; attempt < 2; attempt++) {
    await page.goto(path);
    await expect(page.getByLabel("Username")).toHaveValue("");
    await page.getByLabel("Username").fill("admin");
    await page.getByLabel("Password", { exact: true }).fill(process.env.ADMIN_PASSWORD!);
    const [response] = await Promise.all([
      page.waitForResponse(r => r.request().method() === "POST" && new URL(r.url()).pathname === "/api/login"),
      page.getByRole("button", { name: "Sign in" }).click(),
    ]);
    if (response.status() === 429 && attempt === 0) {
      console.log("Shared login budget reached. Waiting for a new slot.");
      await delay(6500);
      continue;
    }
    expect(response.status()).toBe(204);
    return;
  }
}
