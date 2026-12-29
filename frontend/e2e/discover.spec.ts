import { test, expect } from "@playwright/test";

test("Discover keeps bookmarks and favorites separate, then follows library progress", async ({
  page,
}) => {
  test.skip(
    process.env.TEST_DISPOSABLE !== "yes",
    "Requires an empty disposable server",
  );
  const button = (name: string) =>
    page.getByRole("button", { name, exact: true });
  const title = "Orchid Test";
  const card = page.locator(".discoveryTile").filter({ hasText: title });
  await page.goto("/backup");
  await expect(page.getByLabel("Username")).toHaveValue("");
  await page.getByLabel("Username").fill("admin");
  await page.getByLabel("Password", { exact: true }).fill(process.env.ADMIN_PASSWORD!);
  await button("Sign in").click();
  page.on("dialog", (d) => d.accept());
  const backup = {
    version: 4,
    entries: [],
    history: [],
    chapters: [],
    marks: [
      {
        manga: 9900990001,
        source_title: title,
        source_genres: "Action",
        source_tags: "Maps, Travel",
        source_summary: "A test expedition.",
        source_format: "manhwa",
        bookmark: true,
        favorite: false,
      },
    ],
  };
  await page
    .getByLabel("Backup file")
    .setInputFiles({
      name: "marks.json",
      mimeType: "application/json",
      buffer: Buffer.from(JSON.stringify(backup)),
    });
  await button("Restore library").click();
  await expect(page.getByRole("status")).toHaveText("Library restored");
  await page.goto("/bookmarks");
  await card.locator(".coverLink").click();
  await expect(page.getByRole("dialog")).toContainText("A test expedition.");
  await expect(page.getByRole("dialog")).toContainText("Travel");
  await button("Close preview").click();
  await card.locator(".mark.favorite").click();
  await expect(card.locator(".mark.favorite")).toHaveAttribute(
    "aria-pressed",
    "true",
  );
  expect((await (await page.request.get("/api/library")).json()).total).toBe(0);
  await page.setViewportSize({width:360,height:800});
  await page.goto("/settings");
  await button("Mint").click();
  await expect(button("Mint")).toBeEnabled();
  await page.reload();
  await expect(button("Mint")).toHaveAttribute("aria-pressed","true");
  await expect(page.locator("html")).toHaveAttribute("data-accent","mint");
  await button("Violet").click();
  await expect(button("Violet")).toBeEnabled();
  await page.goto("/discover/manhwa?sort=trending");
  await expect(button("Global")).toHaveAttribute("aria-pressed","true");
  await button("Local").click();
  await expect(button("Local")).toHaveAttribute("aria-pressed","true");
  await expect(page.getByText(/30 days of chapter updates/)).toBeVisible();
  await page.route("**/api/admin/readers",r=>r.fulfill({json:[{id:91234,role:"READER",username:"sampletest",badges:""}]}));
  const activity={id:11,series:9900990001,title,body:"A post",status:"Reading"};
  await page.route("**/api/admin/readers/91234",r=>r.fulfill({json:{comments:[activity],progress:[activity],library:[activity]}}));
  await page.goto("/admin?reader=91234");
  await page.getByLabel("Activity type").selectOption("comments");
  await button(title).click();
  await expect(page.getByRole("dialog")).toContainText("A test expedition.");
  await button("Close preview").click();
  expect(await page.evaluate(()=>document.documentElement.scrollWidth)).toBeLessThanOrEqual(360);
  await page.goto("/favorites");
  await card.getByRole("button", { name: "Add", exact: true }).click();
  await expect(page.getByRole("status")).toHaveText("Added to library");
  await page.reload();
  await expect(page.locator(".savedTitles .gridbooks")).toHaveCount(1);
  await expect(card).toHaveCount(1);
  await expect(card.locator(".savedFormat")).toHaveText("manhwa");
  await expect(card.getByText("In library")).toBeVisible();
  await page.getByLabel("Saved format").selectOption("novel");
  await expect(card).toHaveCount(0);
  await page.getByLabel("Saved format").selectOption("manhwa");
  await expect(card).toHaveCount(1);
  await page.goto("/bookmarks");
  await expect(card.locator(".mark.favorite")).toHaveAttribute(
    "aria-pressed",
    "true",
  );
  await page.goto("/admin?reader=91234");
  await page.getByLabel("Activity type").selectOption("progress");
  await button(title).click();
  await expect(page).toHaveURL(/\/title\/\d+/);
  await expect(page.getByLabel(/Current chapter for/)).toHaveValue("");
  await expect(page.getByLabel(/Current chapter for/)).toHaveAttribute("placeholder","Unread");
  await page.getByLabel(/Current chapter for/).fill("41.5");
  await button("Set chapter").click();
  await expect(page.getByLabel(/Current chapter for/)).toHaveValue("41.5");
  await expect
    .poll(
      async () =>
        (await (await page.request.get("/api/export/json")).json()).entries[0]
          .chapter,
    )
    .toBe("41.5");
  await page.setViewportSize({ width: 360, height: 800 });
  await page.goto("/");
  await expect(page.locator(".hero h2")).toHaveText(/^Good (morning|afternoon|evening), admin$/i);
  await page.getByRole("button",{name:/Release inbox/}).click();
  const inbox=page.getByRole("dialog",{name:"Release inbox"});
  await inbox.getByRole("button",{name:"Favorites"}).click();
  await expect(inbox.getByRole("button",{name:"Favorites"})).toHaveAttribute("aria-pressed","true");
  await button("Close inbox").click();
  await page.goto("/settings");
  const telegram=page.locator(".lily");
  await expect(telegram).toContainText("0 / 2 linked");
  const preferences = page.waitForResponse(r=>r.url().endsWith("/api/telegram/manage"),{timeout:10000});
  await telegram.getByLabel("Bookmarks",{exact:true}).click();
  const saved=await preferences;
  expect(saved.status()).toBe(200);
  await expect.poll(async()=> (await (await page.request.get("/api/telegram")).json()).alerts).toBe(2);
  await telegram.getByLabel("Full library").click();
  await expect(telegram.getByLabel("Bookmarks",{exact:true})).not.toBeChecked();
  await expect.poll(async()=> (await (await page.request.get("/api/telegram")).json()).alerts).toBe(8);
  await telegram.getByLabel("Full library").click();
  await expect(telegram.getByLabel("Bookmarks",{exact:true})).toBeChecked();
  await expect.poll(async()=> (await (await page.request.get("/api/telegram")).json()).alerts).toBe(2);
  await telegram.getByLabel("Bookmarks",{exact:true}).click();
  await expect.poll(async()=> (await (await page.request.get("/api/telegram")).json()).alerts).toBe(0);
  await page.goto("/discover/manhwa?q=Orchid");
  await expect(card.locator(".readingPill")).toContainText("41.5");
  expect(
    await page.evaluate(() => document.documentElement.scrollWidth),
  ).toBeLessThanOrEqual(360);
  await card.locator(".mark.favorite").click();
  await expect(card.locator(".mark.favorite")).toHaveAttribute(
    "aria-pressed",
    "false",
  );
  await card.locator(".coverLink").click();
  await page.locator(".mark.bookmark").click();
  await expect(page.locator(".mark.bookmark")).toHaveAttribute(
    "aria-pressed",
    "false",
  );
  await button("Remove").click();
  await expect(page.getByRole("heading", { name: "My Library" })).toBeVisible();
});

test("For You appends distinct batches and refreshes the selection",async({page})=>{
  test.skip(process.env.TEST_DISPOSABLE !== "yes");
  const comic=(id:number)=>({id,title:"Garden "+id,format:"novel",genres:"Adventure"});
  await page.route("**/api/recommendations/more",async route=>{
    const {page:turn,seen}=route.request().postDataJSON();
    const id=seen.includes(1) ? 2 : 1;
    await route.fulfill({json:{items:[comic(id)],more:turn===0}});
  });
  await page.route("**/api/discover/cards?*",async route=>{
    const id=Number(new URL(route.request().url()).searchParams.get("ids"));
    await route.fulfill({json:[{comic:comic(id),bookmark:false,favorite:false}]});
  });
  await page.goto("/picks");
  await page.getByLabel("Username").fill("admin");
  await page.getByLabel("Password", { exact: true }).fill(process.env.ADMIN_PASSWORD!);
  await page.getByRole("button",{name:"Sign in"}).click();
  const headings=page.locator(".discoveryTile h3");
  await expect(headings).toHaveText(["Garden 1"]);
  await page.getByRole("button",{name:"Load more picks"}).click();
  await expect(headings).toHaveText(["Garden 1","Garden 2"]);
  await page.getByRole("button",{name:"Refresh picks"}).click();
  await expect(headings).toHaveText(["Garden 1"]);
});
