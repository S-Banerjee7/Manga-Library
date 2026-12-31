// @vitest-environment jsdom
import {test,expect} from "vitest";
import {activity} from "./Telegram";

test("reader log groups requests per calendar day and keeps confirmed outcomes distinct",()=>{
  const events=["/lookup","/backupstatus","Reading note","/unlink","/backupstatus","Settings · unlink","/backupstatus"].map(
    (action,i)=>({slot:i%2+1,action,created:i===6?"2026-12-19":"2026-12-20"}));
  expect(activity(events,false).map(({label,count})=>[label,count])).toEqual([
    ["Backup status requested",2],["Disconnect requested",1],["Chat disconnected",1],["Backup status requested",1]
  ]);
  expect(activity(events,true).map(r=>r.label)).toEqual(events.map(e=>"Chat "+e.slot+" · "+e.action));
});
