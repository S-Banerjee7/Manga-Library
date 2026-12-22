import { test, expect } from "@playwright/test";

test("shared status lists and title mutes survive Simple view and reload",async({page})=>{
  let alerts=0, muted=false;
  const title={id:41,title:"The Lost Garden",status:"Reading",favorite:true};
  await page.route("**/api/**",async r=>{
    const req=r.request(), url=new URL(req.url()), path=url.pathname.slice(5);
    if(path==="telegram/manage"){
      const edit=req.postDataJSON();
      if(edit.action==="toggle") alerts=edit.alerts===8?8:(alerts&~8)^edit.alerts;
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
      telegram:{alerts,shared_lists:1,excluded:muted?[title]:[],monthly:0,state:"disabled",links:[],tracking:[],events:[]},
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
  await panel.getByText("Advanced · Mute titles").click();
  await panel.locator("summary").filter({hasText:"All muted titles"}).click();
  await panel.locator("#title-mutes details").getByText("Unmute").click();
  await expect(panel).toContainText("0 muted across all lists");
});
