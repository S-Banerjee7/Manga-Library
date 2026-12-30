import { expect, test } from "@playwright/test";

for (const width of [320,1440]) test("C3, appearance controls and Professor tour at "+width, async ({ page }) => {
  await page.setViewportSize({width,height:width===320?660:900});
  const errors:string[]=[];
  page.on("pageerror",err=>errors.push(err.message));
  const options={lily:true,professor:true,website:true,minutes:120,exchanges:20,intelligence:"Maximum",quota:"Dynamic",revision:0};
  await page.route("**/api/**",async r=>{
    const path=new URL(r.request().url()).pathname.slice(5);
    const data:Record<string,unknown>={
      session:{authenticated:true,csrf:"sample",conversation:"mock-session"},
      me:{role:"ADMIN",username:"Aster",welcome_step:null},
      "account/time-zone":r.request().method()==="GET"?["Asia/Kolkata"]:{zone:"Asia/Kolkata"},
      inbox:[],notices:{items:[]},"access/options":{},"admin/readers":[],
      moriarty:{global:true,enabled:true,personal:true,external:false,guide:true,review:true,taste:true},
      "admin/moriarty/registry":{options,routes:[],keys:{},metrics:[],coverage:{}},
      "background/dashboard/desktop":{x:50,y:50,shade:20},
    };
    return path in data?r.fulfill({json:data[path]}):r.fulfill({status:404,json:{}});
  });
  await page.goto("/admin?tab=telegram");
  const icon=page.locator(".adminTabs .lilyMark");
  await expect(icon).toBeVisible();
  await expect.poll(()=>icon.evaluate(e=>(e as HTMLImageElement).naturalWidth)).toBeGreaterThan(0);
  await expect(page.locator(".intelligenceAdmin .lilyMark")).toHaveAttribute("width","44");
  await expect(page.getByText("Ask Moriarty in Telegram")).toBeVisible();
  expect(await page.evaluate(()=>document.documentElement.scrollWidth)).toBeLessThanOrEqual(width);
  await page.locator(".adminTabs").getByText("Appearance").click();
  await expect(page.getByText("Original artwork")).toBeVisible();
  await page.goto("/settings");
  await page.getByText("Replay welcome tour").click();
  const tour=page.locator(".atlas");
  const anchors=tour.locator(".atlasTop img, .atlasTop strong, .atlasTop button, .atlasControls, .atlasDots");
  await expect(anchors).toHaveCount(5);
  const positions=()=>anchors.evaluateAll(nodes=>nodes.map(node=>{
    const {x,y}=node.getBoundingClientRect();
    return [x,y];
  }));
  const start=await positions();
  expect(start[2][1]).toBeLessThan(65);
  const checkFrame=async()=>{
    expect(await positions()).toEqual(start);
    await expect(tour.locator(".atlasCopy")).toHaveCSS("animation-name","atlasArrival");
    await tour.locator(".atlasCopy").evaluate(el=>Promise.all(el.getAnimations().map(a=>a.finished)));
    expect(await positions()).toEqual(start);
  };
  await checkFrame();
  for(let i=0;i<5;i++){
    await tour.getByRole("button",{name:"Next",exact:true}).click();
    await checkFrame();
  }
  await expect(tour).toContainText("Meet the Professor");
  await tour.getByText("What should I read next?").click();
  await expect(tour).toContainText("The Salt Archive");
  await tour.getByRole("button",{name:"Next",exact:true}).click();
  await expect(tour).toContainText("The next page is yours");
  await checkFrame();
  await tour.getByRole("button",{name:"Back"}).click();
  await checkFrame();
  await expect(tour).toContainText("Meet the Professor");
  await page.emulateMedia({reducedMotion:"reduce"});
  await expect(tour.locator(".atlasCopy")).toHaveCSS("animation-name","none");
  await tour.getByRole("button",{name:"Close"}).click();
  expect(errors).toEqual([]);
});
