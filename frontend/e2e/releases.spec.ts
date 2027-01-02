import { test, expect } from "@playwright/test";
test("manual feed, progress, source change, profile and multi-field search", async ({
  page,
}) => {
  test.skip(
    process.env.TEST_DISPOSABLE !== "yes",
    "Requires a disposable installation",
  );
  const click = (name: string) =>
    page.getByRole("button", { name, exact: true }).click();
  await page.goto("/");
  await expect(page.getByLabel("Username")).toHaveValue("");
  await page.getByLabel("Username").fill("admin");
  await page.getByLabel("Password", { exact: true }).fill(process.env.ADMIN_PASSWORD!);
  await click("Sign in");
  await click("Add title");
  const dialog = page.getByRole("dialog");
  const name = "Forest " + Date.now();
  await dialog.getByLabel("Title", { exact: true }).fill(name);
  await dialog.getByLabel("Current chapter").fill("3.5");
  await dialog.getByLabel("Genre", { exact: true }).fill("Adventure");
  await dialog.getByLabel("Tags", { exact: true }).fill("Maps, Mountains");
  await dialog
    .getByLabel("Series link")
    .fill("https://example.org/comics/forest");
  await dialog.getByText("Manual chapter list").click();
  await dialog.getByLabel("Released chapters").fill("4, 3.5, 2, 4, 1");
  await dialog.getByLabel("Publication status").selectOption("hiatus");
  await dialog
    .getByLabel("Plot summary")
    .fill("A long walk through the forest.");
  await dialog.getByLabel("Cover art").setInputFiles("public/icon.png");
  await expect(dialog.locator("img")).toBeVisible();
  await click("Add to library");
  await expect(page.locator(".releaseRow")).toHaveCount(4);
  await expect(page.locator(".detail img")).toHaveAttribute("src", /art\?v=/);
  await expect
    .poll(() =>
      page
        .locator(".detail img")
        .evaluate((el) => (el as HTMLImageElement).naturalWidth),
    )
    .toBeGreaterThan(0);
  await page.locator(".releaseRow").first().getByRole("button").click();
  await expect(page.locator(".releaseRow.current")).toContainText("Ch. 4");
  await expect(page.locator(".releaseRow a")).toHaveCount(0);
  await click("Edit source & details");
  await dialog.getByText("Chapter reader link (optional)").click();
  await dialog.getByLabel("Chapter link format").fill("https://example.org/forest/chapter-{chapter}");
  await expect(dialog.getByText(/Chapter 50 preview/)).toContainText("forest/chapter-50");
  await dialog.getByLabel("Released chapters").fill("");
  await dialog.getByLabel("Number chapters from 1 through").fill("30");
  await click("Fill list");
  await expect(dialog.getByLabel("Released chapters")).toHaveValue(Array.from({length:30},(_,i)=>i+1).join(", "));
  await click("Save source & details");
  await expect(page.locator(".releaseRow a")).toHaveCount(30);
  await page.reload();
  await expect.poll(()=>page.locator(".releaseRow a").evaluateAll(links=>links.map(a=>a.getAttribute("href"))))
    .toEqual(Array.from({length:30},(_,i)=>"https://example.org/forest/chapter-"+(30-i)));
  await expect(page.getByLabel(/Current chapter for/)).toHaveValue("4");
  const url = "https://mangadex.org/chapter/abc01234-1234-1234-1234-123456789abc";
  const feed = "**/api/library/*/releases";
  await page.route(feed, route => route.fulfill({json:{
    enabled:false, items:[{label:"50",title:"Test release",date:"",readerUrl:url}],
    readLabels:[],more:false
  }}));
  await page.reload();
  const direct = page.locator(".releaseRow a");
  await expect(direct).toHaveAttribute("href",url);
  await expect(direct).toHaveAttribute("target","_blank");
  await expect(page.getByLabel(/Current chapter for/)).toHaveValue("4");
  await page.unroute(feed);
  const entry = /\/api\/library\/\d+$/;
  const readers = "**/api/library/*/readers?*";
  await page.route(entry,async route=>{
    const response = await route.fetch();
    await route.fulfill({response,json:{...await response.json(),feed:"mu:abc",format:"manhwa",
      total:60,latest:"51",catalogue_ahead:true,checked:"2026-01-01",reader_pattern:null}});
  });
  await page.route(feed,route=>route.fulfill({json:{enabled:true,readLabels:[],more:false,
    items:["51","50","5"].map(label=>({label,title:"",date:""}))}}));
  await page.route(readers,route=>route.fulfill({json:{
    series:"https://mangadex.org/title/abc01234-1234-1234-1234-123456789aaa",
    items:[{label:"50",readerUrl:url}],more:false
  }}));
  await page.reload();
  await expect(page.locator(".latestBadge")).toContainText("Catalogue total · 60");
  await expect(direct).toHaveCount(1);
  await expect(direct).toHaveText("Ch. 50");
  await expect(direct).toHaveAttribute("href",url);
  await expect(page.locator(".releaseRow")).toHaveCount(3);
  await page.getByText("Compare chapter coverage",{exact:true}).click();
  await expect(page.getByText("1 of 3 loaded chapters have links")).toBeVisible();
  await click("Show gaps (2)");
  await expect(page.locator(".releaseRow")).toHaveCount(2);
  await expect(direct).toHaveCount(0);
  await click("Showing gaps · Clear filter");
  await expect(direct).toHaveAttribute("href",url);
  await page.unroute(entry);
  await page.unroute(readers);
  await page.unroute(feed);
  await page.reload();
  await expect(page.locator(".releaseRow")).toHaveCount(30);
  await click("Edit source & details");
  await click("Remove source");
  await click("Save source & details");
  await expect(page.getByText("Tracking off", { exact: true })).toBeVisible();
  await expect(page.getByLabel(/Current chapter for/)).toHaveValue("4");
  await page.setViewportSize({ width: 360, height: 800 });
  await page.getByLabel("Search library").fill(name);
  await click("Search filters");
  await page.locator(".popover select[name=genres]").selectOption("Adventure");
  await page.locator(".popover select[name=tags]").selectOption("Maps");
  await click("Search");
  await expect(page.locator(".book")).toHaveCount(1);
  await page.getByTitle("List", { exact: true }).click();
  await expect(page.locator(".linebook")).toContainText("Hiatus");
  await page.getByTitle("Table", { exact: true }).click();
  await expect(page.locator("tbody")).toContainText(name);
  await page.getByLabel("Account menu").click();
  await page.getByRole("link", { name: "Profile", exact: true }).click();
  await page.getByLabel("Profile picture").setInputFiles("public/icon.png");
  await expect(page.locator(".profile .avatar img")).toBeVisible();
  await click("Save profile");
  await expect(page.locator("header .avatar img")).toBeVisible();
  expect(
    await page.evaluate(() => document.documentElement.scrollWidth),
  ).toBeLessThanOrEqual(360);
  await click("Remove photo");
  await click("Save profile");
  await expect(page.locator("header .avatar img")).toHaveCount(0);
  await page.goto("/library");
  await page.getByRole("heading", { name, exact: true }).click();
  page.on("dialog", (d) => d.accept());
  await click("Remove");
  await expect(page.getByRole("heading", { name: "My Library" })).toBeVisible();
});
