import { test, expect } from "@playwright/test";

test("shared status lists and title mutes survive Simple view and reload",async({page})=>{
  let alerts=0, saved=0, muted=false;
  const title={id:41,title:"The Lost Garden",status:"Reading",favorite:true};
  await page.route("**/api/**",async r=>{
    const req=r.request(), url=new URL(req.url()), path=url.pathname.slice(5);
    if(path==="telegram/manage"){
      const edit=req.postDataJSON();
      if(edit.action==="toggle"){
        if(edit.alerts===8){
          if(alerts===8)alerts=saved;
          else {saved=alerts;alerts=8;}
        }else alerts=(alerts===8?saved:alerts)^edit.alerts;
      }
      if(edit.action==="exclude"||edit.action==="include"){
        expect(edit.entry).toBe(title.id);
        muted=edit.action==="exclude";
      }
      return r.fulfill({status:204});
    }
    const data:Record<string,unknown>={
      session:{authenticated:true,csrf:"fixture"},me:{username:"Aster",role:"READER",welcome_step:null},
      "account/time-zone":req.method()==="GET"?["Asia/Kolkata"]:{zone:"Asia/Kolkata"},
      "access/options":{},notices:{items:[]},inbox:[],
      telegram:{alerts,saved_alerts:saved,shared_lists:1,excluded:muted?[title]:[],monthly:0,state:"disabled",links:[],tracking:[],events:[]},
      library:{rows:[title],total:1},
    };
    return path in data?r.fulfill({json:data[path]}):r.fulfill({status:404,json:{}});
  });
  await page.setViewportSize({width:360,height:780});
  await page.goto("/settings");
  const panel=page.locator("#lily");
  for(const name of ["Reading","Rereading","Plan to Read","Favorites","Custom list"]){
    const box=panel.getByRole("checkbox",{name,exact:true});
    await box.click();
    await expect(box).toBeChecked();
  }
  expect(alerts).toBe(117);
  await expect(panel.getByRole("checkbox",{name:"Dropped"})).toHaveCount(0);
  await panel.getByText("Advanced · Mute titles").click();
  await panel.getByLabel("Find titles by list or status").selectOption("Reading");
  await panel.getByRole("button",{name:"Mute",exact:true}).click();
  await expect(panel).toContainText("1 muted across all lists");
  await panel.getByText("Simple view").click();
  await panel.getByRole("checkbox",{name:"Full library"}).click();
  await expect(panel.getByRole("checkbox",{name:"Reading",exact:true})).not.toBeChecked();
  expect(alerts).toBe(8);
  await page.reload();
  await page.setViewportSize({width:1280,height:800});
  await expect(panel).toContainText("Saved selection");
  await panel.getByRole("checkbox",{name:"Full library"}).click();
  await expect(panel.getByRole("checkbox",{name:"Reading",exact:true})).toBeChecked();
  expect(alerts).toBe(117);
  await panel.getByText("Advanced · Mute titles").click();
  await panel.locator("summary").filter({hasText:"All muted titles"}).click();
  await panel.locator("#title-mutes details").getByText("Unmute").click();
  await expect(panel).toContainText("0 muted across all lists");
});

test("clear only this inbox filter and keep arrivals during dismissal",async({page})=>{
  let general=[{id:4,through_id:4,message:"Keep this reply",opened:0}];
  let chapters=[{id:7,through_id:9,title:"Favorite story",favorite:1,label:"3"},
                {id:9,through_id:9,title:"Other story",favorite:0,label:"6"}];
  const actions:string[]=[];
  await page.route("**/api/**",async r=>{
    const req=r.request(),url=new URL(req.url()),path=url.pathname.slice(5);
    if(path==="notices"&&req.method()==="POST"){
      const action=url.searchParams.get("action")!;
      if(action.startsWith("clear-")){
        actions.push(action);
        if(action==="clear-favorites"){
          expect(url.searchParams.get("item")).toBe("9");
          chapters=[{id:10,through_id:10,title:"Just arrived",favorite:1,label:"7"},chapters[1]];
        }else if(action==="clear-general")general=[];
        else return r.fulfill({status:500,json:{}});
      }
      return r.fulfill({status:204});
    }
    const data:Record<string,unknown>={
      session:{authenticated:true,csrf:"fixture"},me:{username:"Aster",role:"READER",welcome_step:null},
      "account/time-zone":req.method()==="GET"?["Asia/Kolkata"]:{zone:"Asia/Kolkata"},
      "access/options":{},library:{rows:[],total:0},notices:{items:general,tab:"general"},inbox:chapters
    };
    return path in data?r.fulfill({json:data[path]}):r.fulfill({status:404,json:{}});
  });
  await page.setViewportSize({width:360,height:740});
  await page.goto("/");
  await page.getByRole("button",{name:/Release inbox/}).click();
  const modal=page.getByRole("dialog",{name:"Release inbox"});
  await modal.getByRole("button",{name:/Manga updates/}).click();
  await modal.getByRole("button",{name:"Favorites"}).click();
  await modal.getByRole("button",{name:"Clear all favorite updates"}).click();
  await expect(modal.getByText("Just arrived",{exact:false}).first()).toBeVisible();
  await modal.getByRole("button",{name:"All titles"}).click();
  await expect(modal.getByText("Other story")).toBeVisible();
  await page.emulateMedia({reducedMotion:"reduce"});
  await modal.getByRole("button",{name:"Clear all chapter updates"}).click();
  await expect(modal.getByRole("button",{name:"Clear all chapter updates"})).toBeEnabled();
  await expect(modal.getByText("Other story")).toBeVisible();
  await modal.getByRole("button",{name:/General/}).click();
  await expect(modal.getByText("Keep this reply")).toBeVisible();
  await modal.getByRole("button",{name:"Clear all general notices"}).click();
  await expect(modal.getByText(/caught up/)).toBeVisible();
  expect(actions).toEqual(["clear-favorites","clear-updates","clear-general"]);
});
