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
