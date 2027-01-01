// @vitest-environment jsdom
import { test, expect, vi, afterEach } from "vitest";
import { render, fireEvent, screen, cleanup } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import AssistedReview from "./AssistedReview";
afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});
test("review excludes duplicate and uncertain targets and requires explicit confirmation", async () => {
  const queue = [1, 2, 3, 4].map((id) => ({
    id,
    revision: 0,
    title: "Rose garden " + id,
    chapter: "003.20",
  }));
  const changes: string[] = [];
  vi.stubGlobal("fetch", async (url: string, config: RequestInit) => {
    const data = JSON.parse(String(config.body ?? "{}"));
    if (url.endsWith("queue")) return Response.json(queue);
    if (url.endsWith("preview"))
      return Response.json({
        token: data.id === 3 ? null : "t" + data.id,
        reason: data.id === 3 ? "Similar wording only" : null,
        suggestions: [
          {
            id: data.id < 3 ? 1 : data.id,
            title: "Winter " + data.id,
            evidence: "Rose garden " + data.id,
            exact: data.id !== 3,
            format: "manga",
          },
        ],
      });
    changes.push(JSON.stringify(data));
    return Response.json({ receipt: "r" });
  });
  render(
    <MemoryRouter>
      <AssistedReview />
    </MemoryRouter>,
  );
  fireEvent.click(screen.getByText("Review in batches"));
  fireEvent.click(await screen.findByText("Check 4 titles"));
  const all = await screen.findByLabelText("Select all eligible matches");
  expect(screen.getAllByText("Source unknown").length).toBeGreaterThan(0);
  expect(screen.getAllByText("Same result for two entries")).toHaveLength(2);
  expect(screen.getAllByRole("checkbox")).toHaveLength(2);
  expect((all as HTMLInputElement).checked).toBe(false);
  fireEvent.click(all);
  fireEvent.click(screen.getByText("Review selection (1)"));
  expect(changes).toEqual([]);
  fireEvent.click(screen.getByText("Confirm links"));
  fireEvent.click(await screen.findByText("Undo batch"));
  await screen.findByText("Matches undone. Your list has been refreshed.");
  expect(changes).toEqual(['{"tokens":["t4"]}', '{"receipt":"r"}']);
});

test.each([0,1])("choose identical-looking edition %i by provider, then confirm once", async(index)=>{
  const previous=HTMLDialogElement.prototype.showModal;
  HTMLDialogElement.prototype.showModal=function(){this.setAttribute("open","")};
  const calls:string[]=[];
  vi.stubGlobal("fetch",async(url:string,config:RequestInit)=>{
    if(url.endsWith("queue"))return Response.json([{id:10,revision:2,title:"Doctor rebirth",chapter:"12"}]);
    if(url.endsWith("preview"))return Response.json({reason:"Similar wording only",suggestions:[
      ...["MangaBaka","Kitsu"].map((provider,i)=>({id:77+i,provider,format:"manhwa",year:2024,total:79,title:"Doctor, Live Again",evidence:"Doctor’s Rebirth",exact:false,choice:"explicit"+i,url:"https://example.org/"+i}))
    ]});
    calls.push(String(config.body));
    return Response.json({receipt:"saved"});
  });
  try{
    render(<MemoryRouter><AssistedReview/></MemoryRouter>);
    fireEvent.click(screen.getByText("Review in batches"));
    fireEvent.click(await screen.findByText(/Check 1 title/));
    fireEvent.click(await screen.findByText("Compare & choose"));
    const dialog=screen.getByRole("dialog");
    const cards=dialog.querySelectorAll("article");
    expect(cards[0].textContent).toContain("MangaBaka");
    expect(cards[1].textContent).toContain("Kitsu");
    expect(cards[index].querySelector("a")?.href).toBe("https://example.org/"+index);
    fireEvent.click(screen.getAllByText("Choose this manhwa")[index]);
    fireEvent.click(screen.getByText("Review selection (1)"));
    expect(calls).toEqual([]);
    fireEvent.click(screen.getByText("Confirm links"));
    await screen.findByText("Undo batch");
    expect(calls).toEqual([JSON.stringify({tokens:["explicit"+index]})]);
  }finally{HTMLDialogElement.prototype.showModal=previous}
});

test("resume across navigation validates revisions and never restores a selection",async()=>{
  const {session,forgetConversation,client}=await import("./api");
  let revision=1, owner="reader-a", checks=0;
  vi.stubGlobal("fetch",async(url:string)=>{
    if(url.endsWith("session"))return Response.json({authenticated:true,csrf:"test",conversation:owner});
    if(url.endsWith("time-zone"))return Response.json({zone:"UTC"});
    if(url.endsWith("queue"))return Response.json([{id:10,revision,title:"Lake",chapter:"1"}]);
    if(url.endsWith("/job"))return Response.json({run:null,checked:0});
    if(url.endsWith("preview")){
      checks++;
      return Response.json({token:"t",suggestions:[{id:30,title:"Lake",format:"novel",evidence:"Lake",exact:true}]});
    }
    throw Error("Unexpected write");
  });
  const open=()=>render(<MemoryRouter><AssistedReview/></MemoryRouter>);
  try{
    await session();
    let app=open();
    fireEvent.click(screen.getByText("Review in batches"));
    fireEvent.click(await screen.findByText("Check 1 title"));
    fireEvent.click(await screen.findByLabelText("Select all eligible matches"));
    app.unmount();
    owner="reader-b";await session();app=open();
    expect(screen.queryByText("Restore 1 checked")).toBeNull();
    app.unmount();
    owner="reader-a";await session();app=open();
    fireEvent.click(screen.getByText("Restore 1 checked"));
    expect((await screen.findByLabelText("Select all eligible matches") as HTMLInputElement).checked).toBe(false);
    expect(checks).toBe(1);
    app.unmount();revision++;open();
    fireEvent.click(screen.getByText("Restore 1 checked"));
    await screen.findByText(/list changed or the preview expired/);
    expect(screen.queryByLabelText("Select all eligible matches")).toBeNull();
    expect(checks).toBe(1);
  }finally{forgetConversation();client.clear()}
});

test("a saved scan uses server evidence and needs fresh approval",async()=>{
  const {session,forgetConversation,client}=await import("./api");
  const steps:number[]=[];
  vi.stubGlobal("fetch",async(url:string,options:RequestInit)=>{
    if(url.endsWith("session"))return Response.json({authenticated:true,csrf:"test",conversation:"reader-c"});
    if(url.endsWith("time-zone"))return Response.json({zone:"UTC"});
    if(url.endsWith("/job"))return Response.json({run:"job1",at:0,checked:1,total:2,whole:true});
    if(url.endsWith("queue"))return Response.json([1,2].map(id=>({id,revision:2,title:"Lake "+id,chapter:"1"})));
    if(url.endsWith("/job/step")){
      const step=JSON.parse(String(options.body));
      if(step.run!=="job1")throw Error("Wrong scan");
      steps.push(step.position);
      return Response.json({token:"new"+step.id,suggestions:[{id:30+step.id,title:"Lake "+step.id,format:"novel",evidence:"Lake",exact:true}]});
    }
    throw Error("Unexpected request");
  });
  try{
    await session();
    render(<MemoryRouter><AssistedReview/></MemoryRouter>);
    fireEvent.click(await screen.findByText("Resume saved review · 1/2"));
    expect((await screen.findByLabelText("Select all eligible matches") as HTMLInputElement).checked).toBe(false);
    expect(steps).toEqual([0,1]);
  }finally{forgetConversation();client.clear()}
});
