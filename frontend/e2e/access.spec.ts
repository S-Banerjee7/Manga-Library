import {randomUUID} from "node:crypto";
import {test,expect} from "@playwright/test";

test("reader entry modes, capacity, recovery and public links on mobile",async({page})=>{
  test.skip(process.env.TEST_DISPOSABLE!=="yes");
  await page.setViewportSize({width:360,height:760});
  let mode="closed",full=false;
  await page.route("**/api/access/options",route=>route.fulfill({json:{mode,email:true,full}}));
  await page.route("**/api/access/request",route=>route.fulfill({status:204}));
  await page.route("**/api/access/complete",route=>route.fulfill({status:204}));
  const button=(name:string)=>page.getByRole("button",{name,exact:true});
  await page.goto("/");
  await expect(page.getByText(/Registration is closed/)).toBeVisible();
  await expect(button("Create account")).toHaveCount(0);
  await button("Forgot your password?").click();
  await page.getByLabel("Gmail address").fill("reader@example.invalid");
  await button("Send verification code").click();
  await expect(page.getByText(/Expires in/)).toBeVisible();
  await expect(page.getByRole("button",{name:/Resend in/})).toBeDisabled();
  mode="public";full=true;
  await page.reload();
  await button("Create account").click();
  await expect(page.getByRole("status")).toContainText("Account limit reached");
  full=false;
  await page.reload();
  await button("Create account").click();
  await page.getByLabel("Gmail address").fill("reader@example.invalid");
  await page.locator('input[type="password"]').fill("A1!"+randomUUID());
  await button("Send verification code").click();
  await expect(page.getByLabel("Verification code")).toBeVisible();
  await expect(page.getByLabel("Display name")).toBeVisible();
  await expect(page.getByLabel(/Username/)).toBeVisible();
  await expect(page.getByText(/Skip linking/)).toHaveCount(0);
  expect(await page.evaluate(()=>document.documentElement.scrollWidth)).toBeLessThanOrEqual(360);
  mode="invite";
  await page.reload();
  await button("Use invitation").click();
  await page.getByLabel("Verification code").fill("synthetic");
  await page.locator('input[type="password"]').fill("A1!"+randomUUID());
  await button("Continue").click();
  await expect(page.getByLabel(/Skip linking/)).toBeVisible();
  for(const path of ["about","privacy","terms"]){
    await page.goto("/"+path+".html");
    await expect(page.locator("main h1")).toBeVisible();
    await expect(page.locator('footer a[href="/privacy.html"]')).toHaveCount(1);
  }
});
