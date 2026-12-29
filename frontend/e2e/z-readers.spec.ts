import { test, expect, type BrowserContext } from "@playwright/test";
import { randomUUID } from "node:crypto";
import { setTimeout as delay } from "node:timers/promises";

test("reader validation, duplicate errors and last sign-in wins", async ({page, browser}) => {
  test.skip(process.env.TEST_DISPOSABLE !== "yes", "Disposable installation only");
  const user = "reader_" + Date.now(), password = "A1!"+randomUUID();
  await page.goto("/admin");
  await page.getByLabel("Username").fill("admin");
  await page.getByLabel("Password", { exact: true }).fill(process.env.ADMIN_PASSWORD!);
  await page.getByRole("button", {name:"Sign in"}).click();
  await page.getByText("Add reader", {exact:true}).click();
  const form = page.locator(".readerCreate");
  const submit = form.getByRole("button", {name:"Create reader"});
  await form.getByLabel("Username").fill("Demo Guest");
  await form.getByLabel("Initial password", { exact: true }).fill("short");
  await submit.click();
  await expect(form.getByRole("alert")).toContainText("username");
  await form.getByText("Use demo_guest").click();
  await submit.click();
  await expect(form.getByRole("alert")).toContainText("3 more");
  await form.getByLabel("Username").fill(user);
  await form.getByLabel("Initial password", { exact: true }).fill(password);
  await submit.click();
  await expect(form).toContainText("@" + user + " created");
  await form.getByLabel("Username").fill(user);
  await form.getByLabel("Initial password", { exact: true }).fill(password);
  await submit.click();
  await expect(form.getByRole("alert")).toContainText("already taken");
  const first = await browser.newContext({baseURL:process.env.TEST_URL});
  const last = await browser.newContext({baseURL:process.env.TEST_URL,timezoneId:"Asia/Tokyo",viewport:{width:360,height:760}});
  const signIn = async (ctx: BrowserContext) => {
    const submitLogin = async () => {
      const {csrf} = await (await ctx.request.get("/api/session")).json();
      return ctx.request.post("/api/login", {
        form: {username:user, password}, headers:{"X-CSRF-TOKEN":csrf}
      });
    };
    let response = await submitLogin();
    // All disposable sessions share one IP. nginx replenishes one login every six seconds.
    if (response.status() === 429) {
      console.log("Shared test IP reached the sign-in limit. Waiting for the next slot.");
      await delay(6500);
      response = await submitLogin();
    }
    expect(response.status()).toBe(204);
  };
  try {
    for (const ctx of [first, last]) {
      await signIn(ctx);
      expect((await ctx.request.get("/api/me")).status()).toBe(200);
    }
    expect((await first.request.get("/api/me")).status()).toBe(401);
    const readerPage=await last.newPage();
    await readerPage.goto("/settings");
    await readerPage.getByRole("button",{name:"Next",exact:true}).click();
    await expect.poll(async()=> (await (await last.request.get("/api/me")).json()).welcome_step).toBe(1);
    await readerPage.reload();
    await expect(readerPage.locator(".atlas")).toContainText("Give a story a home");
    await readerPage.getByRole("button",{name:"Skip",exact:true}).click();
    await expect.poll(async()=> (await (await last.request.get("/api/me")).json()).welcome_step).toBe(6);
    await readerPage.reload();
    await readerPage.getByRole("button",{name:"Replay welcome tour"}).click();
    await expect(readerPage.locator(".atlas")).toContainText("Every page leaves a trail");
    await readerPage.locator(".atlas").getByText("Next",{exact:true}).click();
    await readerPage.keyboard.press("Escape");
    await expect(readerPage.locator(".atlas")).toHaveCount(0);
    expect((await (await last.request.get("/api/me")).json()).welcome_step).toBe(6);
    await readerPage.getByRole("button",{name:"Profile & password →"}).click();
    await expect(readerPage.locator("#accountProfile")).toBeVisible();
    await expect(readerPage).toHaveURL(/settings$/);
    const timezone=readerPage.getByLabel("Account time zone");
    await expect(timezone).toBeEnabled();
    await expect(timezone).toHaveValue("Asia/Tokyo");
    await timezone.selectOption("America/New_York");
    await readerPage.getByRole("button",{name:"Save time zone"}).click();
    await expect(readerPage.locator("#clock strong")).toHaveText("America/New York");
    for(const path of ["/history","/updates"]){
      await readerPage.goto(path);
      const boards=readerPage.locator(".calendarBoards");
      await expect(boards.locator("header")).toHaveCount(0);
      const avatar=readerPage.locator('summary[aria-label="Account menu"]');
      for(const width of [1920,375]){
        await readerPage.setViewportSize({width,height:890});
        await avatar.click();
        await readerPage.locator("details[open]").getByRole("link",{name:"Settings"}).click({trial:true});
        await avatar.click();
      }
      await expect(boards).toContainText("America/New York");
      await expect(boards.getByRole("button")).toHaveCount(3);
      await boards.getByRole("button",{name:/Week/}).click();
      await expect(boards.getByRole("status")).toContainText("previous week");
      expect(await boards.evaluate(el=>el.scrollWidth<=el.clientWidth+1)).toBe(true);
    }
    await readerPage.close();
    for(const resource of ["gmail","catalogue-options","departures","capacity"])
      expect((await last.request.get("/api/admin/"+resource)).status()).toBe(403);
    expect((await last.request.get("/api/admin/telegram/1")).status()).toBe(403);
    const session = await (await last.request.get("/api/session")).json();
    for (const path of ["health","history","progress","download/"+randomUUID()])
      expect((await last.request.get("/api/admin/database/"+path)).status()).toBe(403);
    expect((await last.request.post("/api/admin/database/backup", {
      headers:{"X-CSRF-TOKEN":session.csrf}
    })).status()).toBe(403);
    expect((await last.request.post("/api/admin/telegram/1/manage", {
      headers:{"X-CSRF-TOKEN":session.csrf}, data:{action:"cancel"}
    })).status()).toBe(403);
    expect((await last.request.get("/api/me")).status()).toBe(200);
    expect((await page.request.get("/api/admin/readers")).status()).toBe(200);
    const {csrf} = await (await page.request.get("/api/session")).json();
    const art=await page.evaluate(()=>document.createElement("canvas").toDataURL("image/jpeg"));
    for (const manual of ["20", "45a", "48-50", "51"]) {
      const res = await page.request.post("/api/titles", {
        headers: {"X-CSRF-TOKEN":csrf}, data: {title:user + " " + manual, manual, chapter:"3",art}
      });
      expect(res.ok()).toBeTruthy();
    }
    await page.setViewportSize({width:360,height:760});
    await page.getByLabel("Search library").fill(user);
    await page.getByRole("button",{name:"Search filters"}).click();
    await expect(page.locator(".search .popover")).toBeVisible();
    await page.locator("h1").first().click();
    await expect(page.locator(".search .popover")).toHaveCount(0);
    await page.getByRole("button",{name:"Search filters"}).click();
    await page.getByLabel("Minimum published chapters").fill("45");
    await page.getByLabel("Maximum published chapters").fill("50");
    await page.getByRole("button",{name:"Search",exact:true}).click();
    await expect(page.locator(".book")).toHaveCount(2);
    await expect(page.getByLabel("Library order")).toHaveValue("Published chapters");
    const range = page.locator(".publishedRange:visible").first();
    await expect(range).toBeVisible();
    const bounds = await range.boundingBox();
    expect(bounds!.width).toBeGreaterThan(215);
    expect(bounds!.height).toBeLessThan(200);
    const direction=page.locator(".quickSort button:visible").first();
    const before=await direction.getAttribute("aria-label");
    await direction.click();
    await expect(direction).not.toHaveAttribute("aria-label",before!);
    await page.getByLabel("Minimum published chapters").fill("");
    await page.getByLabel("Maximum published chapters").fill("20");
    await expect(page.locator(".book")).toHaveCount(1);
    await expect(page.locator(".book").first()).toContainText(user + " 20");
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(360);
    await page.setViewportSize({width:1200,height:820});
    const headers = {"X-CSRF-TOKEN":csrf};
    const listing = await page.request.post("/api/sources/listing", {headers,
      data:{text:"Sample novel\nDescription\nA story.\nAssociated Names\nLatest Release\nc42.5\nc42.5\nChapter 41"}});
    expect(await listing.json()).toMatchObject({title:"Sample novel", summary:"A story.", manual:"42.5, 41"});

    await page.goto("/collections");
    await page.getByLabel("Collection name").fill(user);
    await page.getByRole("button",{name:"Create collection"}).click();
    await page.getByRole("button",{name:"Add titles",exact:true}).click();
    await page.getByLabel("Find collection titles").fill(user+" 20");
    await page.getByRole("checkbox",{name:user+" 20"}).check();
    await page.getByRole("button",{name:/Add selected/}).click();
    await expect(page.locator(".shelfChip",{hasText:user})).toContainText("1 title");
    await page.getByLabel("Collection name").fill(user+" renamed");
    await page.getByRole("button",{name:"Rename",exact:true}).click();
    await expect(page.locator(".shelfChip",{hasText:user})).toContainText("renamed1 title");
    await page.goto("/collections");
    await page.locator(".shelfChip",{hasText:user+" renamed"}).click();
    await page.locator(".shelfChip",{hasText:user+" renamed"}).click();
    await expect(page.locator(".shelfReading")).toHaveCount(0);
    await page.locator(".shelfChip",{hasText:user+" renamed"}).click();
    await expect(page.locator(".shelfReading .book")).toHaveCount(1);
    await expect(page.locator(".shelfReading .book")).toContainText(user+" 20");
    await expect(page.locator(".shelfPicker")).toHaveCount(0);
    await page.locator(".shelfReading .coverLink").click();
    await expect(page.getByLabel(/Current chapter for/)).toHaveValue("3");
    const picker=page.locator(".collectionPicker");
    await picker.getByText("+ New collection").click();
    await picker.getByLabel("New collection name").fill(" "+user.toUpperCase()+" RENAMED ");
    await expect(picker.getByRole("alert")).toContainText("already exists");
    await picker.getByLabel("New collection name").fill("Aster "+Date.now());
    await picker.getByText("Create and add title").click();
    await expect(page.getByText(/created and title added/)).toBeVisible();
    await expect(picker.locator("button[aria-pressed=true]")).toHaveCount(2);
    await page.goBack();
    await expect(page.locator(".shelfReading .book")).toHaveCount(1);
    await page.getByRole("button",{name:"Manage collection",exact:true}).click();
    await page.getByLabel("Show titles").selectOption("members");
    await expect(page.locator(".shelfPicker input")).toHaveCount(1);
    await page.locator(".shelfPicker input").check();
    await page.getByRole("button",{name:"Remove selected"}).click();
    await expect(page.locator(".shelfChip",{hasText:user})).toContainText("0 titles");
    page.on("dialog", d => d.accept());
    await page.getByRole("button",{name:"Delete collection"}).click();
    await expect(page.locator(".shelfChip",{hasText:user})).toHaveCount(0);

    const getBackup = async () => (await page.request.get("/api/export/json")).json();
    const original = await getBackup();
    const entry = original.entries.find((e:any)=>e.title===user+" 20");
    expect(entry.art).toMatch(/^data:image\/jpeg;base64,/);
    const data = {version:4, entries:[{...entry, chapter:"99"},
      {...entry, id:999999, title:user+" New"}], history:[], chapters:[], marks:[]};
    await page.goto("/backup");
    const dbPanel=page.getByRole("button",{name:/Database & Backup/});
    await dbPanel.click();
    await expect(page.locator(".databasePanel")).toContainText("Connected");
    await expect(page.locator(".databasePanel")).toContainText("Flyway V26");
    await expect(page.locator(".databasePanel")).toContainText("Configure independent storage");
    await expect(page.getByRole("button",{name:"Create Database Backup"})).toBeDisabled();
    await dbPanel.click();
    await page.getByLabel("Backup file").setInputFiles({name:"library.json",
      mimeType:"application/json", buffer:Buffer.from(JSON.stringify(data))});
    await page.getByLabel("Restore mode").selectOption("replace");
    await page.getByRole("button",{name:"Cancel",exact:true}).click();
    await expect(page.getByLabel("Restore mode")).toHaveCount(0);
    await expect(page.getByLabel("Backup file")).toHaveValue("");
    await page.getByLabel("Backup file").setInputFiles({name:"library.json",
      mimeType:"application/json", buffer:Buffer.from(JSON.stringify(data))});
    await expect(page.getByLabel("Restore mode")).toHaveValue("restore");
    await page.getByLabel("Restore mode").selectOption("merge");
    await page.getByRole("button",{name:"Merge library"}).click();
    await expect(page.getByText("1 title restored · 1 duplicate skipped")).toBeVisible();
    await expect(page.getByLabel("Restore completion")).toHaveAttribute("value","100");
    const merged = await getBackup();
    expect(merged.entries.find((e:any)=>e.title===user+" New").art).toMatch(/^data:image\/jpeg;base64,/);
    expect(merged.entries).toHaveLength(original.entries.length+1);
    expect(merged.entries.find((e:any)=>e.title===entry.title).chapter).toBe("3");
    const jobs = "/api/admin/restoration";
    const replace = jobs+"?mode=replace";
    expect((await page.request.post(replace,{headers,data})).ok()).toBe(false);
    const state = async () => (await (await page.request.get(jobs)).json()).stage;
    const confirmed = replace+"&confirm=REPLACE";
    expect((await page.request.post(confirmed,{headers,data:{...data,chapters:[{entry_id:-1}]}})).ok()).toBe(true);
    await expect.poll(state).toBe("failed");
    expect((await getBackup()).entries).toHaveLength(merged.entries.length);
    const formats = ["manga","manhwa","manhua","novel"];
    const marks = formats.flatMap((format,index)=>Array.from({length:25},(_,i)=>({
      manga:9901010000 + index*100+i, source_title:"Paging "+format+" "+String(i).padStart(2,"0"),
      source_format:format, bookmark:true, favorite:false
    })));
    expect((await page.request.post(confirmed,{headers,data:{...data,marks}})).ok()).toBe(true);
    await expect.poll(state).toBe("done");
    expect((await getBackup()).entries).toHaveLength(2);
    for(const format of formats) {
      const url="/api/discover/feed?format="+format+"&q=Paging";
      const firstPage = await (await page.request.get(url)).json();
      const secondPage = await (await page.request.get(url+"&page=2")).json();
      expect(firstPage.more).toBe(true);
      expect(secondPage.more).toBe(false);
      expect(firstPage.cards).toHaveLength(24);
      expect(secondPage.cards).toHaveLength(1);
      expect(new Set([...firstPage.cards,...secondPage.cards].map(c=>c.comic.id)).size).toBe(25);
    }
    await page.goto("/discover/novel?q=absentwordzzzz");
    await expect(page.getByText(/No matching series/)).toBeVisible();
    await expect(page.getByLabel("Discover pages")).toHaveCount(0);
    await page.goto("/discover/novel?q=Paging");
    await page.getByRole("button",{name:"Next",exact:true}).click();
    await expect(page.locator(".discoveryTile")).toHaveCount(1);
    await expect(page.locator(".discoveryTile")).toContainText("Paging novel 24");
    await expect(page.getByRole("button",{name:"Next",exact:true})).toBeDisabled();
    await page.getByRole("button",{name:"Previous",exact:true}).click();
    await expect(page.locator(".discoveryTile")).toHaveCount(24);
    await page.goto("/bookmarks");
    await page.getByLabel("Jump to page").selectOption("4");
    await expect(page.getByLabel("Jump to page")).toHaveValue("4");
    await page.getByLabel("Saved order").selectOption("Title");
    await expect(page.getByLabel("Jump to page")).toHaveValue("1");
    const readers = await (await page.request.get("/api/admin/readers")).json();
    const id = readers.find((r:any)=>r.username===user).id;
    const target = "/api/admin/readers/"+id;
    const readerToken = (await (await last.request.get("/api/session")).json()).csrf;
    expect((await last.request.delete(target,{headers:{"X-CSRF-TOKEN":readerToken},data:{username:user}})).status()).toBe(403);
    expect((await page.request.delete(target,{headers,data:{username:"wrong"}})).ok()).toBe(false);
    await page.goto("/admin?tab=telegram&reader="+id);
    for(const width of [360,1280]){
      await page.setViewportSize({width,height:760});
      const options=page.locator(".lilyOptions");
      await expect(options).toHaveCount(2);
      for(const group of await options.all()){
        await expect(group).toBeVisible();
        expect(await group.locator("label").evaluateAll(labels=>labels.every(el=>el.clientHeight<88))).toBeTruthy();
        expect(await group.evaluate(el=>el.scrollWidth<=el.clientWidth+1)).toBeTruthy();
      }
    }
    await page.goto("/admin");
    await page.getByText("Registration, permissions & service health").click();
    await expect(page.getByText("Refresh health",{exact:true})).toBeVisible();
    await expect(page.getByLabel("Who can join")).toHaveValue("closed");
    expect((await last.request.get("/api/staff")).status()).toBe(403);
    const grant=(role:string)=>page.request.post("/api/admin/grant/"+id,{headers,data:{role,permissions:1,tier:"FREE"}});
    expect((await grant("MODERATOR")).ok()).toBe(true);
    expect((await last.request.get("/api/me")).status()).toBe(401);
    await signIn(last);
    const mod={"X-CSRF-TOKEN":(await (await last.request.get("/api/session")).json()).csrf};
    expect((await last.request.get("/api/staff")).ok()).toBe(true);
    for(const url of ["operations","readers","database/history","database/health","telegram/1"])
      expect((await last.request.get("/api/admin/"+url)).status()).toBe(403);
    for(const url of ["staff/1/mute","staff/1/remove","admin/access","admin/grant/"+id,"admin/database/backup"])
      expect((await last.request.post("/api/"+url,{headers:mod,data:{}})).status()).toBe(403);
    const timings:number[]=[];
    await Promise.all(Array.from({length:5},async()=>{
      for(const url of ["me","staff","library","me","library"]){
        const start=Date.now();
        expect((await last.request.get("/api/"+url)).ok()).toBe(true);
        timings.push(Date.now()-start);
      }
    }));
    console.log("Disposable mixed requests p95 ms",timings.sort((a,b)=>a-b)[23]);
    expect((await grant("READER")).ok()).toBe(true);
    expect((await last.request.get("/api/staff")).status()).toBe(401);
    await page.goto("/admin?reader="+id);
    await page.getByText("Delete reader",{exact:true}).click();
    const remove = page.getByRole("button",{name:"Permanently delete reader"});
    await expect(remove).toBeDisabled();
    await page.getByLabel("Type "+user+" to confirm").fill(user);
    await remove.click();
    await expect(page.getByRole("status")).toHaveText("Reader deleted");
    expect((await last.request.get("/api/me")).status()).toBe(401);
    await page.getByLabel("Account menu").click();
    await page.locator(".account").getByRole("button",{name:"Log out"}).click();
    await expect(page.getByLabel("Username")).toHaveValue("");
  } finally {
    await first.close();
    await last.close();
  }
});
