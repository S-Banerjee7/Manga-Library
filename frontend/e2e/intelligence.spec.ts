import { expect, test } from "@playwright/test";

for (const width of [320,1440]) test("C3, appearance controls and six-scene tour at "+width, async ({ page }) => {
  await page.setViewportSize({width,height:width===320?660:900});
  const errors:string[]=[];
  page.on("pageerror",err=>errors.push(err.message));
  const options={lily:true,professor:true,website:true,minutes:120,exchanges:20,intelligence:"Maximum",quota:"Dynamic",revision:0};
  await page.route("**/api/**",async r=>{
    const path=new URL(r.request().url()).pathname.slice(5);
    if(path==="moriarty/ask"&&r.request().postDataJSON().text==="Unread chapters"){
      return r.fulfill({json:{answer:"New releases",entries:[
        {id:701,revision:2,title:"Fireflies",chapter:"4",latest:"14"},
        {id:702,revision:1,title:"Moonlight",chapter:"7",latest:"86a"}]}});
    }
    const data:Record<string,unknown>={
      collections:{},
      "moriarty/taste/101":{score:83,confidence:"Good overlap",matches:["Comedy"],cautions:[],verdict:"Familiar territory."},
      "moriarty/taste/102":{score:61,confidence:"Some overlap",matches:["Romance"],cautions:[],verdict:"Something different."},
      session:{authenticated:true,csrf:"sample",conversation:"mock-session"},
      me:{role:"ADMIN",username:"Aster",welcome_step:null},
      "account/time-zone":r.request().method()==="GET"?["Asia/Kolkata"]:{zone:"Asia/Kolkata"},
      inbox:[],notices:{items:[]},"access/options":{},"admin/readers":[],
      moriarty:{global:true,enabled:true,personal:true,external:false,guide:true,review:true,taste:true},
      "admin/moriarty":{controls:{enabled:true,guide:true,taste:true,review:true,groq:false,openrouter:false,preferGroq:false,readerCap:1000,dailyCap:5000,reviewReserve:2,revision:0},health:{active:0},readers:[{id:7,label:"River",cap:null,credited:0}],usage:[]},
      "admin/moriarty/cases":[{id:101,title:"The Salt Archive",issue:"Check spacing",format:"manga",edition_uid:"00000000-0000-4000-8000-000000000001",dismiss:"sample"}],
      "admin/moriarty/cases/history":[],
      "moriarty/ask":{answer:"Two matches.",hits:[{id:101,title:"The Salt Archive",format:"manga",genres:"Comedy"},{id:102,title:"Aster Tide and the Quiet Islands of the South",format:"novel",genres:"Romance"}]},
      "admin/moriarty/registry":{options,routes:[],keys:{},metrics:[{days_ago:0,channel:"Telegram",model:"sample",provider:"fixture",task:"GUIDE",outcome:"Success",attempts:2},
        {days_ago:1,channel:"Telegram",model:"sample",provider:"fixture",task:"GUIDE",outcome:"Timed out",attempts:1},
        {days_ago:1,channel:"Website",model:"sample",provider:"fixture",task:"GUIDE",outcome:"Success",attempts:5}],coverage:{}},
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
  await page.getByText("Inference attempts · 2 of 2 successful").click();
  await page.getByRole("combobox",{name:"Period",exact:true}).selectOption("7");
  await expect(page.locator(".modelActivity summary")).toContainText("2 of 3 successful");
  await expect(page.locator(".modelDay")).toHaveCount(7);
  expect(await page.evaluate(()=>document.documentElement.scrollWidth)).toBeLessThanOrEqual(width);
  await page.locator(".adminTabs").getByText("Appearance").click();
  await expect(page.getByText("Original artwork")).toBeVisible();
  await page.goto("/admin?tab=moriarty");
  await page.locator(".caseEvidence summary").filter({hasText:"The Salt Archive"}).click();
  for(const name of ["Match and catalogue review","Dismiss this finding"]){
    const box=page.getByRole("checkbox",{name});
    await expect(box).toBeVisible();
    expect((await box.boundingBox())!.width).toBeLessThanOrEqual(24);
    expect(await box.evaluate(el=>el.closest("label")!.clientHeight)).toBeLessThan(100);
  }
  await expect(page.getByRole("button",{name:"Reset allowance"})).toBeVisible();
  expect(await page.evaluate(()=>document.documentElement.scrollWidth)).toBeLessThanOrEqual(width);
  await page.goto("/settings");
  await expect(page.getByRole("link",{name:"About & credits"})).toHaveAttribute("href","/about.html#credits");
  await expect(page.getByText("Privacy details",{exact:true})).toHaveCount(0);
  const guide=page.locator(".caseGuide");
  const replay=page.getByRole("button",{name:"Moriarty guide"});
  await replay.click();
  const original=await guide.evaluate(el=>el.clientHeight);
  for(const name of ["Next","Previous","Next","Next","Next"]){
    await guide.getByRole("button",{name,exact:true}).click();
    expect(await guide.evaluate(el=>el.clientHeight)).toBe(original);
    await expect(guide.getByRole("heading")).toHaveCount(1);
  }
  await guide.getByRole("button",{name:"Finish"}).click();
  await replay.click();
  await expect(guide.getByRole("heading")).toHaveText("A second opinion");
  await guide.getByRole("button",{name:"Skip"}).click();
  await page.getByRole("button",{name:"Profile & password"}).click();
  await expect.poll(()=>page.evaluate(()=>!!document.activeElement?.closest("#accountProfile"))).toBe(true);
  await page.getByRole("button",{name:"Open Moriarty"}).click();
  await page.getByRole("textbox",{name:"Question"}).fill("Find a comedy");
  await page.getByRole("button",{name:"Send question"}).click();
  for(const name of ["Romance","Comedy"]){
    const genre=page.getByRole("log").getByText(name,{exact:true});
    await expect(genre).toBeVisible();
    expect((await genre.boundingBox())!.height).toBeLessThan(32);
  }
  await page.getByRole("button",{name:"Close Moriarty"}).click();
  await page.getByRole("button",{name:"Open Moriarty"}).click();
  await expect(page.locator(".caseLog")).toContainText("The Salt Archive");
  await page.getByText("Compare titles",{exact:true}).click();
  const comparison=page.locator(".caseLog details").filter({hasText:"Compare titles"});
  await comparison.getByRole("checkbox").first().check();
  await comparison.getByRole("checkbox").last().check();
  await comparison.getByRole("button",{name:"Compare my fit"}).click();
  await expect(comparison).toContainText("Start with The Salt Archive");
  await page.getByRole("button",{name:"Ask about The Salt Archive"}).click();
  await expect(page.getByRole("button",{name:"Leave title conversation"})).toContainText("The Salt Archive");
  const next=page.waitForRequest(r=>r.url().endsWith("/moriarty/ask"));
  await page.getByRole("textbox",{name:"Question"}).fill("Does it have a novel?");
  await page.getByRole("button",{name:"Send question"}).click();
  expect((await next).postDataJSON()).toMatchObject({subject:101,previous:[]});
  await expect(page.locator(".caseLog")).toContainText("Does it have a novel?");
  await page.getByRole("button",{name:"Close Moriarty"}).click();
  await page.getByRole("button",{name:"Open Moriarty"}).click();
  await expect(page.getByRole("button",{name:"Leave title conversation"})).toContainText("The Salt Archive");
  if(width===320){
    await page.evaluate(()=>{
      Object.defineProperty(window.visualViewport,"height",{value:330,configurable:true});
      window.visualViewport!.dispatchEvent(new Event("resize"));
    });
    const box=await page.getByRole("textbox",{name:"Question"}).boundingBox();
    expect(box!.y+box!.height).toBeLessThanOrEqual(330);
    await page.evaluate(()=>{
      Reflect.deleteProperty(window.visualViewport!,"height");
      window.visualViewport!.dispatchEvent(new Event("resize"));
    });
  }
  await page.getByRole("button",{name:"New conversation"}).click();
  await expect(page.getByRole("button",{name:"Leave title conversation"})).toHaveCount(0);
  await expect(page.locator(".caseLog")).not.toContainText("The Salt Archive");
  await page.getByRole("button",{name:"Close Moriarty"}).click();
  await page.getByRole("button",{name:"Open Moriarty"}).click();
  await page.getByRole("button",{name:"Unread chapters",exact:true}).click();
  await page.getByText("Plan a reading session").click();
  await page.getByLabel("Chapter budget").selectOption("3");
  await expect(page.locator(".caseLog")).toContainText("Read 3 of about 10");
  await expect(page.locator(".caseLog")).toContainText("Check numbering manually for 1 of 2");
  await page.getByRole("button",{name:"Close Moriarty"}).click();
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
  await expect(tour.locator(".atlasDots")).toHaveAttribute("aria-label","Step 6 of 6");
  await expect(tour).toContainText("The next page is yours");
  await checkFrame();
  await tour.getByRole("button",{name:"Back"}).click();
  await checkFrame();
  await expect(tour).toContainText("A note from Lily");
  await page.emulateMedia({reducedMotion:"reduce"});
  await expect(tour.locator(".atlasCopy")).toHaveCSS("animation-name","none");
  await tour.getByRole("button",{name:"Close"}).click();
  expect(errors).toEqual([]);
});
