import { test, expect } from "@playwright/test";
import { existsSync, readFileSync } from "node:fs";
import { resolve } from "node:path";

test("account digests wrap at phone widths and preserve the conversation link",async({page})=>{
  const root=resolve("../backend/target/mail-fixtures");
  test.skip(!process.env.CI && !existsSync(root),"Run DigestTest to render the synthetic messages first");
  for(const name of ["single","mixed"]){
    await page.setContent(readFileSync(resolve(root,name+".html"),"utf8"));
    const settings=page.getByRole("link",{name:/Email settings/});
    await expect(settings).toHaveAttribute("href","https://example.org/settings#delivery");
    if(name==="single"){
      await expect(page.locator("h1")).toHaveText("Dropbox backup verified");
      await expect(page.locator("h2")).toHaveCount(0);
    }else{
      await expect(page.locator("h2")).toHaveCount(2);
      await expect(page.getByRole("link",{name:/View conversation/})).toHaveAttribute("href","https://example.org/title/8#discussion");
    }
    for(const width of [280,320,360,412,1024]){
      await page.setViewportSize({width,height:800});
      expect(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);
      expect(await settings.evaluate(el=>el.clientHeight)).toBeLessThan(55);
    }
  }
});
