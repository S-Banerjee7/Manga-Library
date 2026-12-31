import type { Comic } from "./api";

export function compareThemes(works:Comic[]){
  const themes=works.map(work=>new Set((work.genres||"").split(/[,·|]/).map(v=>v.trim().toLowerCase()).filter(Boolean)));
  const common=[...(themes[0]??[])].filter(theme=>themes.every(set=>set.has(theme)));
  return {common,differences:themes.map(set=>[...set].filter(v=>!common.includes(v)))};
}

type Position={id:number;title:string;chapter?:string;latest?:string};
export function readingPlan(entries:Position[],budget:number){
  const rows=entries.flatMap(entry=>{
    if(!/^\d{1,8}$/.test(entry.chapter??"")||!/^\d{1,8}$/.test(entry.latest??""))return [];
    const gap=Number(entry.latest)-Number(entry.chapter);
    return gap>0?[{...entry,gap}]:[];
  }).sort((a,b)=>a.gap-b.gap);
  let left=budget;
  const plan=rows.flatMap(row=>{
    if(left<=0)return [];
    const amount=Math.min(row.gap,left);
    left-=amount;
    return [{...row,amount}];
  });
  return {plan,unknown:entries.length-rows.length,total:rows.reduce((sum,row)=>sum+row.gap,0)};
}
