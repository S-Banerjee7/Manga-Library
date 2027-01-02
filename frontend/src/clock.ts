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
// A stored reporting day is a calendar date, independent of a later zone change.
export function calendarDate(day:string){
  if(!/^\d{4}-\d{2}-\d{2}$/.test(day))return "";
  const value=new Date(day+"T12:00:00Z");
  if(!Number.isFinite(value.getTime())||value.toISOString().slice(0,10)!==day)return "";
  return value.toLocaleDateString("en-GB",{timeZone:"UTC",day:"numeric",month:"short",year:"numeric"});
}
export function eventTime(value?:string){
  if(!value)return "Date unavailable";
  if(/^\d{4}-\d{2}-\d{2}$/.test(value))return calendarDate(value)||"Date unavailable";
  return Number.isFinite(instant(value).getTime())?stampAt(value):"Date unavailable";
}
export function hourHere(){
  return Number(new Intl.DateTimeFormat("en-GB",{hour:"2-digit",hourCycle:"h23",timeZone:readerZone}).format());
}
