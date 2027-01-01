import {test,expect} from "vitest";
import {compareThemes,readingPlan} from "./readingTools";
test("theme differences use listed genres without inferring missing genres",()=>{
  expect(compareThemes([{id:1,title:"a",genres:"Mystery, Drama, DRAMA"},{id:2,title:"b",genres:"Comedy · mystery"}]))
    .toEqual({common:["mystery"],differences:[["drama"],["comedy"]]});
});
test("reading plan separates unknown gaps and never budgets more than requested",()=>{
  const rows=["20","3","86a","0-6","7.1","","0"].map((latest,id)=>({id,title:"Book "+id,chapter:"1",latest}));
  const estimate=readingPlan(rows,5);
  expect(estimate.total).toEqual(21);
  expect(estimate.plan.map(r=>[r.id,r.amount])).toEqual([[1,2],[0,3]]);
  expect(estimate.unknown).toBe(5);
  expect(rows[0].chapter).toEqual("1");
});

import {applyZone,calendarDate,eventTime,readerZone} from "./clock";
test("reporting dates survive reader zone changes while timestamps are local",()=>{
  const before=readerZone;
  try{
    for(const zone of ["America/New_York","Asia/Kolkata","Pacific/Kiritimati"]){
      applyZone(zone);
      expect(calendarDate("2026-12-31")).toBe("31 Dec 2026");
      expect(eventTime("2027-01-01")).toBe("1 Jan 2027");
      expect(eventTime("2027-02-29")).toBe("Date unavailable");
    }
    applyZone("America/New_York");
    expect(eventTime("2026-03-08 06:30:00")).not.toBe(eventTime("2026-03-08 07:30:00"));
    const east=eventTime("2027-01-01 01:00:00");
    applyZone("Asia/Kolkata");
    expect(eventTime("2027-01-01T01:00:00Z")).not.toBe(east);
  }finally{applyZone(before)}
});
