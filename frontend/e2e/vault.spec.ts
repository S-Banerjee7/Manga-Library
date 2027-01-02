import { signInAdmin } from "./signIn";
import { test, expect } from "@playwright/test";
test.use({ actionTimeout: 15000 });
test.beforeEach(async ({ page }) => {
  test.skip(
    process.env.TEST_DISPOSABLE !== "yes",
    "Requires an isolated test installation",
  );
  await signInAdmin(page, "/");
  await expect(page.getByRole("heading", { name: "Dashboard" })).toBeVisible();
});
test("admin previews a source offline on a phone",async({page})=>{
  await page.setViewportSize({width:360,height:780});
  await page.goto("/admin?tab=sources");
  await expect(page.getByRole("heading",{name:"Source Manager"})).toBeVisible();
  const address=page.getByLabel("Series or feed URL",{exact:true});
  await address.fill("https://example.org/books/series42");
  await page.getByLabel("Find the edition").fill("Example");
  await page.getByRole("button",{name:"Check link and find titles"}).click();
  await expect(page.getByText(/Browser link only. A permitted feed/)).toBeVisible();
  await page.getByText(/Advanced · identifiers/).click();
  await expect(page.getByLabel("Provider series ID",{exact:true})).toHaveValue("series42");
  await expect(page.getByLabel("Source key",{exact:true})).toHaveValue(/^s_example_org_/);
  await address.fill("https://example.org/books/{id}");
  await page.getByLabel("Source key",{exact:true}).fill("fixture");
  await page.getByLabel("Edition UUID",{exact:true}).fill("00000000-0000-4000-8000-000000000111");
  await page.getByLabel("Provider series ID",{exact:true}).fill("series42");

  await page.getByRole("button",{name:"Preview offline"}).click();
  await expect(page.getByText(/12.5a · Link preview/)).toBeVisible();
  await expect(page.getByText(/Prologue · Link preview/)).toBeVisible();
  expect(await page.evaluate(()=>document.documentElement.scrollWidth)).toBeLessThanOrEqual(360);
});
test("admin can inspect Gmail without sending on page load",async({page})=>{
  await page.setViewportSize({width:360,height:780});
  await page.goto("/admin?tab=gmail");
  await expect(page.getByRole("heading",{name:"Gmail service"})).toBeVisible();
  await expect(page.getByText("Incomplete",{exact:true})).toBeVisible();
  await expect(page.getByRole("button",{name:"Send test email"})).toBeDisabled();
  expect(await page.evaluate(()=>document.documentElement.scrollWidth)).toBeLessThanOrEqual(360);
});
test("import, search, edit progress, undo, rate, records, export and restore", async ({
  page,
}) => {
  const button = (name: string) =>
    page.getByRole("button", { name, exact: true });
  const title = "Vault Test " + Date.now();
  await page.getByText("Import list", { exact: true }).click();
  await page.getByLabel("Paste your list").fill(title + " 121");
  await button("Preview import").click();
  await expect(page.getByLabel("Chapter 1")).toHaveValue("121");
  await expect(page.getByLabel("Title 1")).toHaveValue(title);
  await button("Confirm import").click();
  await expect(page.getByText(/1 applied/).first()).toBeVisible();
  await page.getByLabel("Search library").fill(title);
  await page.getByLabel("Search library").press("Enter");
  await page.getByRole("heading", { name: title }).click();
  await expect(page.getByLabel("Reading status")).toBeVisible();
  await button("Rate 4.5").click();
  await expect(button("Clear rating")).toHaveText("4.5");
  const initialStatus=await page.getByLabel("Reading status").inputValue();
  await page.getByLabel("Reading status").selectOption("Reading");
  await page.getByLabel("Notes").fill("Keep this note");
  await button("Save details").click();
  await expect(page.getByRole("status")).toHaveText("Saved");
  await page
    .getByRole("link", { name: "Chapter Manager", exact: true })
    .click();
  const filtered = page.waitForResponse(response => {
    const url=new URL(response.url());
    return url.pathname==="/api/library" && url.searchParams.get("q")===title && url.searchParams.get("size")==="12";
  }, {timeout:15000});
  await page.getByLabel("Filter titles").fill(title);
  expect((await filtered).ok()).toBe(true);
  const item = page.locator("article").filter({ hasText: title });
  await item.getByText("+1", { exact: true }).click();
  await expect(item.getByLabel(/Current chapter/)).toHaveValue("122");
  await item.getByText("Undo", { exact: true }).click();
  await expect(item.getByLabel(/Current chapter/)).toHaveValue("121");
  await item.getByText(/Chapter records/).click();
  await item.getByLabel("Chapter label").fill("120.10");
  await item.getByText("Add record").click();
  await expect(item.getByText("Chapter records (1)")).toBeVisible();
  await expect(item.getByLabel("Read 120.10")).toBeChecked();
  await item.getByText("Edit", { exact: true }).click();
  await item.getByLabel("Chapter label").fill("Bonus 1");
  await item.getByText("Update record").click();
  // Renaming an already-read record preserves the flag.
  await expect(item.getByLabel("Read Bonus 1")).toBeChecked();
  page.on("dialog", (d) => d.accept());
  await item.getByTitle("Remove chapter").click();
  await expect(item.getByText("Chapter records (0)")).toBeVisible();
  await item.getByRole("heading", { name: title }).click();
  await page.getByText("Start a separate reread", {exact:true}).click();
  await page.getByLabel("Read through chapter").fill("121");
  await button("Start reread").click();
  await page.getByLabel("Reread chapter").fill("12.5a");
  await button("Save reread progress").click();
  await expect(page.getByText("Reread · 12.5a of 121",{exact:true})).toBeVisible();
  await button("Pause reread").click();
  await expect(button("Resume reread")).toBeEnabled();
  const response = await page.request.get("/api/export/json");
  const backup = await response.json();
  expect(backup.entries.find((x: any) => x.title === title)).toMatchObject({
    chapter: "121",
    rating: 4.5,
    notes: "Keep this note",
  });
  expect(backup.version).toBe(5);
  await button("Remove").click();
  await expect(page.getByRole("heading", { name: "My Library" })).toBeVisible();
  if (backup.entries.length === 1) {
    await page.goto("/backup");
    await page.getByLabel("Backup file").setInputFiles({
      name: "test.json",
      mimeType: "application/json",
      buffer: Buffer.from(JSON.stringify(backup)),
    });
    const completion=page.waitForResponse(async r=>r.url().endsWith("/api/admin/restoration") &&
        r.request().method()==="GET" && ["failed","done"].includes((await r.json()).stage),{timeout:15000});
    await button("Restore library").click();
    const result=await (await completion).json();
    expect(result.stage,result.message).toBe("done");
    await expect(page.getByRole("status")).toHaveText("Library restored");
    const restored = await (await page.request.get("/api/export/json")).json();
    expect(restored.entries[0]).toMatchObject({
      title,
      chapter: "121",
      rating: 4.5,
      status: "Reading",
      notes: "Keep this note",
    });
    expect(restored.history.filter((h:any)=>!["initial","status"].includes(h.source))).toHaveLength(5);
    expect(restored.history.filter((h:any)=>h.source==="initial").map((h:any)=>h.current_label)).toEqual(["121"]);
    const changes=restored.history.filter((h:any)=>h.source==="status");
    expect(changes.map((h:any)=>[h.previous,h.current_label])).toEqual(
      initialStatus==="Reading"?[]:[[initialStatus,"Reading"]]);
    expect(restored.sessions[0]).toMatchObject({uid:backup.sessions[0].uid,current_label:"12.5a",phase:"paused"});
    expect(restored.history.map((h:any)=>[h.event_uid,h.session_uid,h.report_day,h.reverses]))
      .toEqual(backup.history.map((h:any)=>[h.event_uid,h.session_uid,h.report_day,h.reverses]));
    expect((await (await page.request.get("/api/reading")).json()).activity.reread).toBe(12.5);
  }
});
test("phone navigation, file import preview and correction", async ({
  page,
}) => {
  await page.setViewportSize({ width: 390, height: 844 });
  const homeLogo = page.locator(".dock").getByRole("link", {name:"Home"}).locator("img");
  await expect(homeLogo).toBeVisible();
  await expect(homeLogo).toHaveAttribute("src", "/glyph.svg");
  await expect.poll(() => homeLogo.evaluate((img: HTMLImageElement) => img.naturalWidth)).toBeGreaterThan(0);
  await expect(page.locator('link[rel="icon"][type="image/svg+xml"]')).toHaveAttribute("href", "/glyph.svg");
  const touch = await page.locator('link[rel="apple-touch-icon"]').getAttribute("href");
  expect(touch).toMatch(/^\/icon\.png/);
  const png = await page.request.get(touch!);
  expect(png.status()).toBe(200);
  const bytes = await png.body();
  expect([bytes.readUInt32BE(16), bytes.readUInt32BE(20)]).toEqual([120, 120]);
  await expect(page.locator(".dock").getByText("For You")).toBeVisible();
  await page.locator(".dock").getByText("More").click();
  await page.getByRole("link", { name: "Import Center", exact: true }).click();
  await page.locator("input[type=file]").setInputFiles({
    name: "list.txt",
    mimeType: "text/plain",
    buffer: Buffer.from("86 12\nSolo Leveling 121.5\nUnknown"),
  });
  await page.getByText("Preview import").click();
  await expect(page.getByLabel("Title 1")).toHaveValue("86");
  await expect(page.getByLabel("Chapter 2")).toHaveValue("121.5");
  await expect(page.getByText("Confirm import")).toBeDisabled();
  await page.getByLabel("Chapter 3").fill("Prologue");
  await page.getByText("Confirm title and chapter").click();
  await expect(page.getByText("Confirm import")).toBeEnabled();
  expect(
    await page.evaluate(() => document.documentElement.scrollWidth),
  ).toBeLessThanOrEqual(390);
  await page.getByRole("link", { name: "Chapters", exact: true }).click();
  await expect(
    page.getByRole("heading", { name: "Chapter Manager" }),
  ).toBeVisible();
});
test("live match, cover, recommendation and add", async ({ page }) => {
  test.skip(process.env.TEST_LIVE !== "yes");
  await page.getByRole("button", { name: "Add title" }).click();
  await page.getByRole("dialog").getByLabel("Title").fill("Solo leveling");
  await page.getByLabel("Current chapter").fill("121");
  await page.getByText("Add to library").click();
  await expect(page.getByRole("heading", { name: "Synopsis" })).toBeVisible({
    timeout: 40000,
  });
  await expect
    .poll(() =>
      page
        .locator(".detail img")
        .evaluateAll((xs) => (xs[0] as HTMLImageElement)?.naturalWidth || 0),
    )
    .toBeGreaterThan(0);
  await page.getByRole("button", { name: "Review match" }).click();
  await page.getByRole("button", { name: "Use match" }).first().click();
  await expect(
    page.getByRole("button", { name: "Review match" }),
  ).toBeVisible();
  await page.getByRole("button", { name: "Rate 5", exact: true }).click();
  await expect(page.getByLabel("Clear rating")).toHaveText("5");
  await page.getByRole("link", { name: "For You" }).click();
  const first = page.locator("article").first();
  await expect(first).toContainText("Shared interests");
  const name = await first.locator("h3").innerText();
  await first.getByRole("button", { name: "Add", exact: true }).click();
  await expect(page.getByRole("status")).toHaveText("Added to library");
  await page.goto("/library");
  await expect(page.getByRole("heading", { name, exact: true })).toBeVisible();
});

test("settings shortcuts stay above security on small and wide screens",async({page})=>{
  await page.route("**/api/access/options",route=>route.fulfill({json:{mode:"closed",full:false,email:true}}));
  await page.route("**/api/account/email",route=>route.fulfill({status:204}));
  await page.goto("/settings");
  for(const width of [360,412,1280]){
    await page.setViewportSize({width,height:800});
    await expect(page.getByRole("heading",{name:"Settings",exact:true})).toHaveCount(1);
    const nav=await page.locator(".settingsNav").boundingBox();
    const card=await page.locator("#security").boundingBox();
    expect(nav!.y+nav!.height).toBeLessThanOrEqual(card!.y);
    expect(card!.x+card!.width).toBeLessThanOrEqual(width+1);
    const ratio=await page.locator("aside .brand").evaluate(el=>
      parseFloat(getComputedStyle(el.querySelector("img")!).width)/parseFloat(getComputedStyle(el).fontSize));
    expect(ratio).toBeGreaterThan(1.25);
    expect(ratio).toBeLessThan(1.7);
  }
  await page.setViewportSize({width:360,height:800});
  const privacy=page.locator("#privacy");
  await expect(privacy).not.toContainText(/METADATA_ENABLED|server configuration|in Java/i);
  await expect(privacy).not.toContainText(/MangaBaka|other sites may receive/);
  const power=page.getByRole("switch",{name:"Moriarty for my account"});
  await expect(power).toHaveAttribute("aria-checked","true");
  await power.click();
  await expect(power).toHaveAttribute("aria-checked","false");
  const everyone=page.getByRole("switch",{name:"Moriarty for everyone"});
  await expect(everyone).toHaveCount(0);
  await page.goto("/admin?tab=moriarty");
  await expect(power).toHaveCount(0);
  await expect(everyone).toHaveAttribute("aria-checked","false");
  page.once("dialog",d=>d.dismiss());
  await everyone.click();
  await expect(everyone).toHaveAttribute("aria-checked","false");
  page.once("dialog",d=>d.accept());
  await everyone.click();
  await expect(everyone).toHaveAttribute("aria-checked","true");
  await page.goto("/settings");
  await expect(power).toHaveAttribute("aria-checked","false");
  await page.goto("/admin?tab=moriarty");
  page.once("dialog",d=>d.accept());
  await everyone.click();
  await expect(everyone).toHaveAttribute("aria-checked","false");
  await page.goto("/settings");
  await expect(power).toHaveAttribute("aria-checked","false");
  await power.click();
  await expect(power).toHaveAttribute("aria-checked","true");
  await expect(privacy.getByRole("link",{name:/privacy policy/i})).toHaveAttribute("href","/privacy.html");
  expect(await privacy.evaluate(el=>el.scrollWidth<=el.clientWidth+1)).toBe(true);
  const security=page.locator("#security");
  await security.getByText("Verify or replace your Gmail").click();
  await expect(security.getByLabel("Verification code")).toHaveCount(0);
  await security.getByLabel("Current account password", { exact: true }).fill("disposable-ui-fixture");
  await security.getByLabel("New Gmail address").fill("inbox@example.invalid");
  await security.getByRole("button",{name:"Send verification code"}).click();
  await expect(security.getByPlaceholder("Enter the code from your email")).toBeVisible();
  await expect(security.getByText(/Expires in/)).toBeVisible();
});

test("Mail separates credentials, template previews and channel policies",async({page})=>{
  await page.setViewportSize({width:320,height:720});
  await page.goto("/admin?tab=gmail");
  await page.getByRole("button",{name:"Email Notifications",exact:true}).click();
  await page.getByText("Shared policy",{exact:true}).click();
  await expect(page.getByLabel("Attempts per handoff")).toHaveValue("3");
  await page.getByText("Email templates",{exact:true}).click();
  const template = page.getByRole("combobox",{name:"Template",exact:true});
  await template.selectOption("Digest");
  await expect(template).toHaveValue("Digest");
  const frame=page.frameLocator('iframe[title="Sample notification"]');
  await expect(frame.getByText("Glass Orchard")).toBeVisible();
  await expect(page.getByLabel("Subject",{exact:true})).toHaveValue("Your reading digest");
  await page.getByText("Queue & delivery activity",{exact:true}).click();
  await expect(page.getByRole("button",{name:"Apply filters"})).toBeVisible();
  expect(await page.evaluate(()=>document.documentElement.scrollWidth)).toBeLessThanOrEqual(320);
  await page.setViewportSize({width:1440,height:900});
  await page.getByRole("button",{name:"Desktop",exact:true}).click();
  await expect(frame.getByText("Manage alerts",{exact:false})).toBeVisible();
});

test("local creation opens the persisted edition and distinguishes unread from chapter zero", async ({page})=>{
  await page.setViewportSize({width:390,height:844});
  for (const chapter of ["","0"]){
    await page.getByRole("button",{name:"Add title",exact:true}).click();
    const modal=page.locator("dialog.titleDialog");
    await modal.getByLabel("Title",{exact:true}).fill("Edition fixture "+Date.now());
    await modal.locator("select[name=format]").selectOption("manhwa");
    await modal.getByLabel("Current chapter").fill(chapter);
    await expect(modal.getByLabel("Publication status").locator("option").filter({hasText:"Ongoing"})).toHaveCount(1);
    const result=page.waitForResponse(r=>r.url().endsWith("/api/titles") && r.request().method()==="POST");
    await modal.getByRole("button",{name:"Add to library",exact:true}).click();
    const response=await result;
    expect(response.ok()).toBeTruthy();
    const id=await response.json();
    await expect(modal).toHaveCount(0);
    await expect(page).toHaveURL(new RegExp("/title/"+id+"$"));
    const saved=await (await page.request.get("/api/library/"+id)).json();
    expect(saved.edition).toBe("manhwa");
    expect(!!saved.started).toBe(chapter==="0");
    const status=page.locator("select[name=status]");
    await expect(status.locator("option").filter({hasText:"Plan to Read"})).toHaveJSProperty("disabled",chapter!=="");
    for(const name of ["Dropped","On Hold","Rereading"]){
      const option=status.locator("option").filter({hasText:new RegExp("^"+name+"$")});
      await expect(option).toHaveJSProperty("disabled",chapter==="");
    }
    expect(await page.evaluate(()=>document.documentElement.scrollWidth)).toBeLessThanOrEqual(390);
  }
});

test("an existing position and a report have separate credit on mobile", async ({page})=>{
  await page.setViewportSize({width:390,height:844});
  await page.getByRole("button",{name:"Add title",exact:true}).click();
  const modal=page.locator("dialog.titleDialog");
  await modal.getByLabel("Title",{exact:true}).fill("Report fixture "+Date.now());
  await modal.getByLabel("Current chapter").fill("100");
  await expect(modal.locator("select[name=intent]")).toHaveValue("prior");
  const created=page.waitForResponse(r=>r.url().endsWith("/api/titles") && r.request().method()==="POST");
  await modal.getByRole("button",{name:"Add to library",exact:true}).click();
  const id=await (await created).json();
  await expect(page).toHaveURL(new RegExp("/title/"+id+"$"));
  await page.getByText("Log reading today",{exact:true}).click();
  await page.getByLabel("Last chapter read",{exact:true}).fill("158");
  await page.getByLabel("Chapters read today",{exact:true}).fill("58");
  const recorded=page.waitForResponse(r=>r.url().endsWith("/api/progress")&&r.request().method()==="POST");
  await page.getByRole("button",{name:"Record reading",exact:true}).click();
  expect((await recorded).ok()).toBe(true);
  const history=await (await page.request.get("/api/history?id="+id)).json();
  expect(history.find((h:any)=>h.source==="initial").activity_basis).toBe("position");
  expect(history[0]).toMatchObject({previous:"100",current_label:"158",activity_basis:"reported",active_gain:58});
  expect(await page.evaluate(()=>document.documentElement.scrollWidth)).toBeLessThanOrEqual(390);
});

test("special correction asks only for unresolved credit and undo restores it", async ({page})=>{
  await page.setViewportSize({width:390,height:844});
  await page.getByRole("button",{name:"Add title",exact:true}).click();
  const modal=page.locator("dialog.titleDialog");
  await modal.getByLabel("Title",{exact:true}).fill("Special fixture "+Date.now());
  const created=page.waitForResponse(r=>r.url().endsWith("/api/titles")&&r.request().method()==="POST");
  await modal.getByRole("button",{name:"Add to library",exact:true}).click();
  const id=await (await created).json();
  await expect(page).toHaveURL(new RegExp("/title/"+id+"$"));
  await page.getByText("Log reading today",{exact:true}).click();
  await page.getByLabel("Last chapter read",{exact:true}).fill("Winter special");
  await page.getByLabel("Chapters read today",{exact:true}).fill("8");
  await page.getByRole("button",{name:"Record reading",exact:true}).click();
  await expect(page.getByText(/Ordinary · Winter special/)).toBeVisible();
  await page.locator("summary").filter({hasText:"Fix a mistake"}).first().click();
  await page.getByLabel("Correct chapter",{exact:true}).fill("Spring extra");
  const correct=page.getByRole("button",{name:"Correct position",exact:true});
  const count=page.getByLabel(/How many chapters remain from this report/);
  await expect(count).toHaveCount(0);
  await correct.click();
  await count.fill("5");
  await correct.click();
  const undo=page.getByRole("button",{name:"Undo correction",exact:true});
  await expect(undo).toBeVisible();
  const credit=async()=>{
    const rows=await (await page.request.get("/api/history?id="+id)).json();
    return rows.find((h:any)=>h.activity_basis==="reported")?.active_gain;
  };
  expect(await credit()).toBe(5);
  await undo.click();
  await expect(page.getByText(/Ordinary · Winter special/)).toBeVisible();
  expect(await credit()).toBe(8);
});

test("choose the affected reading report and undo the whole correction", async ({page})=>{
  await page.setViewportSize({width:390,height:844});
  await page.getByRole("button",{name:"Add title",exact:true}).click();
  const modal=page.locator("dialog.titleDialog");
  await modal.getByLabel("Title",{exact:true}).fill("Dated reports "+Date.now());
  const created=page.waitForResponse(r=>r.url().endsWith("/api/titles")&&r.request().method()==="POST");
  await modal.getByRole("button",{name:"Add to library",exact:true}).click();
  const id=await (await created).json();
  await expect(page).toHaveURL(new RegExp("/title/"+id+"$"));
  await page.getByText("Log reading today",{exact:true}).click();
  for(const [end,count] of [["First extra","4"],["Second extra","8"],["Third extra","6"]]){
    await page.getByLabel("Last chapter read",{exact:true}).fill(end);
    await page.getByLabel("Chapters read today",{exact:true}).fill(count);
    await page.getByRole("button",{name:"Record reading",exact:true}).click();
    await expect(page.getByText("Ordinary · "+end)).toBeVisible();
  }
  const gains=async()=>{
    const rows=await (await page.request.get("/api/history?id="+id)).json();
    return rows.filter((h:any)=>h.activity_basis==="reported").map((h:any)=>h.active_gain);
  };
  await page.locator("summary").filter({hasText:"Fix a mistake"}).first().click();
  await page.getByLabel("Correct chapter",{exact:true}).fill("Middle scene");
  const correct=page.getByRole("button",{name:"Correct position",exact:true});
  const blocked=page.waitForResponse(r=>r.url().endsWith("/api/progress")&&r.request().method()==="POST");
  await correct.click();
  const conflict=await blocked;
  expect(conflict.status()).toBe(409);
  const options=(await conflict.json()).reports;
  expect(options.map((r:any)=>r.maximum)).toEqual([6,8,4]);
  const [step]=conflict.request().postDataJSON();
  const retry=(reportId?:string)=>page.request.post("/api/progress",{
    headers:{"X-CSRF-TOKEN":conflict.request().headers()["x-csrf-token"]},
    data:[{...step,amount:5,reportId}]
  });
  // No current-report assumption, no cross-pass or invented ID, no partial writes.
  expect((await retry()).status()).toBe(409);
  expect([400,409,422]).toContain((await retry("00000000-0000-4000-8000-000000000000")).status());
  const report=page.getByRole("combobox",{name:/Reading report/});
  await expect(report.locator("option").nth(2)).toContainText("Second extra");
  await expect(correct).toBeDisabled();
  expect(await gains()).toEqual([6,8,4]);
  await report.selectOption({index:2});
  const remaining=page.getByLabel(/Chapters remaining in this report/);
  await remaining.fill("9");
  await expect(correct).toBeDisabled();
  await remaining.fill("5");
  const preview=page.getByRole("region",{name:"Correction preview"});
  await expect(preview).toContainText("Pass credit · 18 → 9");
  await expect(preview).toContainText("8 original · 8 → 5 active");
  await correct.click();
  const undo=page.getByRole("button",{name:"Undo correction",exact:true});
  await expect(undo).toBeVisible();
  expect(await gains()).toEqual([0,5,4]);
  expect((await retry(options[1].id)).status()).toBe(409);
  expect(await gains()).toEqual([0,5,4]);
  await undo.click();
  await expect(page.getByText(/Ordinary · Third extra/)).toBeVisible();
  expect(await gains()).toEqual([6,8,4]);
  await page.getByRole("button",{name:"Fix a reported count",exact:true}).click();
  await report.selectOption({index:2});
  await remaining.fill("5");
  await expect(preview).toContainText("Pass credit · 18 → 15");
  await expect(preview).toContainText("Lifetime");
  await expect(preview).toContainText("Position and coverage stay unchanged");
  await page.getByRole("button",{name:"Save lower count",exact:true}).click();
  await expect(undo).toBeVisible();
  await expect(page.getByText(/Ordinary · Third extra/)).toBeVisible();
  expect(await gains()).toEqual([6,5,4]);
  const restored=page.waitForResponse(r=>r.url().endsWith("/api/progress")&&r.request().method()==="POST");
  await undo.click();
  expect((await restored).ok()).toBe(true);
  expect(await gains()).toEqual([6,8,4]);
});

test("verified history offers a read-only evidence comparison",async({page})=>{
  const title="Evidence review "+Date.now();
  await page.route(/\/api\/history\?id=\d+$/,async route=>{
    const entry=Number(new URL(route.request().url()).searchParams.get("id"));
    await route.fulfill({json:[{id:90001,entry_id:entry,title,previous:"A",current_label:"C",
      source:"manual",activity_basis:"verified",active_gain:2,happened:"2026-12-01T13:00:00Z"}]});
  });
  let calls=0;
  await page.route("**/api/history/90001/evidence",async route=>{
    expect(route.request().method()).toBe("GET");
    calls++;
    await route.fulfill({json:{state:calls===1?"changed":"unavailable",recorded:2,
      renamed:1,missing:0,example:"B → Second",reordered:false,sourcesChanged:false,spacingChanged:false}});
  });
  await page.getByRole("button",{name:"Add title",exact:true}).click();
  const modal=page.locator("dialog.titleDialog");
  await modal.getByLabel("Title",{exact:true}).fill(title);
  await modal.getByRole("button",{name:"Add to library",exact:true}).click();
  const check=page.getByRole("button",{name:"Recheck evidence",exact:true});
  await expect(check).toBeVisible();
  expect(calls).toBe(0);
  await check.click();
  await expect(page.getByText(/B → Second.*History unchanged/)).toBeVisible();
  await page.setViewportSize({width:360,height:800});
  await check.click();
  await expect(page.getByText(/available list can’t confirm this report/)).toBeVisible();
  await expect(page.getByText(/Verified chapters · \+2/)).toBeVisible();
  expect(calls).toBe(2);
});

test("chapter fallback requires a deliberate choice on small screens",async({page})=>{
  await page.setViewportSize({width:360,height:800});
  const alternate="https://reader.example/chapter/1";
  await page.route("**/api/library/*/releases",route=>route.fulfill({json:{
    enabled:false,readLabels:[],items:[{label:"1",title:"",date:""}],
    saved:{series:"https://reader.example/series",items:[{label:"1",readerUrl:alternate}],conflicts:[]},
    destinations:{edition:"fixture",language:"en",stamp:"fixture",revision:0,selected:{"1":"old"},
      options:[{key:"other",name:"reader.example",labels:["1"]}],
      decisions:[{label:"1",url:null,ask:alternate,via:"other"}]}
  }}));
  await page.getByRole("button",{name:"Add title",exact:true}).click();
  const modal=page.locator("dialog.titleDialog");
  await modal.getByLabel("Title",{exact:true}).fill("Source control "+Date.now());
  await modal.getByRole("button",{name:"Add to library",exact:true}).click();
  const row=page.locator(".releaseRow").first();
  await expect(row.getByRole("link",{name:"Use reader.example once?"})).toHaveAttribute("href",alternate);
  await expect(row.locator(".readChapter")).toHaveCount(0);
  await expect(row.getByLabel("Source for chapter 1")).toHaveValue("old");
  await expect(page.getByLabel("Source for this title")).toHaveValue("");
  for(const width of [360,1280]){
    await page.setViewportSize({width,height:800});
    expect(await page.evaluate(()=>document.documentElement.scrollWidth)).toBeLessThanOrEqual(width);
  }
});

test("shared source changes require a selected edition and an explicit apply",async({page})=>{
  const edition="00000000-0000-4000-8000-000000000297";
  await page.route("**/api/admin/sources",async route=>{
    if(route.request().method()!=="POST")return route.continue();
    return route.fulfill({json:{editions:[{id:297,edition_uid:edition,title:"River fixture",format:"manga"}]}});
  });
  let stamp="initial";
  const selected:Record<string,string>={};
  const writes:string[]=[];
  await page.route("**/api/admin/sources/297/destinations",async route=>{
    if(route.request().method()==="PUT"){
      const body=route.request().postDataJSON();
      expect(body).toMatchObject({confirm:"yes",edition,stamp,language:"en",key:"river"});
      writes.push(body.label);
      selected[body.label]=body.key;
      stamp="saved"+writes.length;
    }
    await route.fulfill({json:{edition,stamp,revision:0,language:"en",selected,decisions:[],
      options:[{key:"river",name:"reader.example",labels:["Extra"]}]}});
  });
  await page.goto("/admin?tab=sources");
  await page.getByLabel("Find the edition").fill("River fixture");
  await page.getByRole("button",{name:"Check link and find titles"}).click();
  await page.getByRole("button",{name:/River fixture.*297/}).click();
  await page.getByText(/Reading defaults/).click();
  const title=page.getByLabel("Source for this title");
  await title.selectOption("river");
  expect(writes).toEqual([]);
  const apply=page.getByRole("button",{name:"Apply for everyone"});
  await apply.click();
  await expect(apply).toHaveCount(0);
  await expect(title).toHaveValue("river");
  expect(writes).toEqual([""]);
  await page.getByLabel("Chapter to override").selectOption("Extra");
  const chapter=page.getByLabel("Source for chapter Extra");
  await chapter.selectOption("river");
  expect(writes).toEqual([""]);
  await apply.click();
  await expect(apply).toHaveCount(0);
  await expect(title).toHaveValue("river");
  await expect(chapter).toHaveValue("river");
  expect(writes).toEqual(["","Extra"]);
});
