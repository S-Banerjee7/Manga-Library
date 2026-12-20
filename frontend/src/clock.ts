export const fallbackZone="Asia/Kolkata";
export let readerZone=fallbackZone;
export function browserZone(){
  try{return Intl.DateTimeFormat().resolvedOptions().timeZone||""}catch{return ""}
}
export function supported(zone:string){
  try{new Intl.DateTimeFormat("en",{timeZone:zone});return true}catch{return false}
}
export function applyZone(zone:string){
  readerZone=supported(zone)?zone:fallbackZone;
}
// MySQL DATETIME values in this app are UTC. Keep ISO offsets and calendar labels intact.
export function instant(s:string){
  return new Date(/^\d{4}-\d\d-\d\d[T ]\d\d:\d\d(?::\d\d(?:\.\d+)?)?$/.test(s)?s.replace(" ","T")+"Z":s);
}
export function stampAt(s:string){
  return instant(s).toLocaleString(undefined,{dateStyle:"medium",timeStyle:"short",timeZone:readerZone});
}
export function hourHere(){
  return Number(new Intl.DateTimeFormat("en-GB",{hour:"2-digit",hourCycle:"h23",timeZone:readerZone}).format());
}
