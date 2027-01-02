import {applyZone,browserZone,fallbackZone,readerZone,instant} from "./clock";
import { create } from "zustand";
import { useQuery, QueryClient } from "@tanstack/react-query";
export type Comic = {
  marked_on?:string; edition_uid?:string;
  id: number;
  title: string;
  cover?: string;
  format?: string;
  genres?: string;
  tags?: string;
  authors?: string;
  artists?: string;
  community?: number;
  summary?: string;
  total?: number;
  url?: string;
  publication?: string;
  aliases?: string;
  score?: number;
  reason?: string;
};
export function hasStarted(e: Entry) {
  return Boolean(e.chapter?.trim() || Number(e.started));
}

export function statusBlocked(e: Entry, next: string) {
  if (next === e.status) return false;
  if (next === "Plan to Read") return hasStarted(e);
  return ["On Hold", "Dropped", "Rereading"].includes(next) && !hasStarted(e);
}

export type Entry = Comic & {
  managed_link?:string; highest_position?:string;
  chapter: string;
  started?: boolean | number;
  reading_start?: string;
  edition?: string;
  can_undo_match?: boolean;
  source_label?: string;
  source_behind?: boolean;
  catalogue_ahead?: boolean;
  feed?: string;
  checked?: string;
  problem?: string;
  latest?: string;
  has_art?: boolean;
  external_cover?: string;
  reader_pattern?: string;
  source_url?: string;
  publication_override?: string;
  summary_override?: string;
  rating: number | null;
  status: string;
  notes: string | null;
  shelves: string | null;
  bookmark?: boolean;
  favorite: boolean;
  revision: number;
  manga: number | null;
  canonical?: string;
  genre_override?: string | null;
  tag_override?: string | null;
  sync_state: string;
  added: string;
  last_read?: string;
  modified: string;
};
export type Page = { rows: Entry[]; total: number };
type Count = { name: string; value: number };
export type Stats = {
  total: number;
  average: number | null;
  completed: number;
  reading: number;
  review: number;
  ratings: Count[];
  statuses: Count[];
  collections: string[];
};
export const statuses = [
  "Unclassified",
  "Reading",
  "Completed",
  "Plan to Read",
  "On Hold",
  "Dropped",
  "Rereading",
];
export const client = new QueryClient({
  defaultOptions: {
    queries: { retry: false, staleTime: 10000, refetchOnWindowFocus: false },
  },
});
export const useUI = create<{
  saving: boolean;
  message: string;
  logged: boolean;
  ready: boolean;
  menu: boolean;
}>(() => ({
  saving: false,
  message: "",
  logged: false,
  ready: false,
  menu: false,
}));
let timer: number,
  csrf = "";
export function notify(message: string) {
  clearTimeout(timer);
  useUI.setState({ message });
  timer = window.setTimeout(() => useUI.setState({ message: "" }), 4400);
}
export const useTraffic=create<{count:number}>(()=>({count:0}));
export async function request<T>(url:string,method="GET",data?:unknown):Promise<T>{
  useTraffic.setState(s=>({count:s.count+1}));
  try{return await perform<T>(url,method,data)}
  finally{useTraffic.setState(s=>({count:s.count-1}))}
}
async function perform<T>(
  url: string,
  method = "GET",
  data?: unknown,
): Promise<T> {
  const form = data instanceof URLSearchParams;
  const res = await fetch("/api/" + url, {
    method,
    headers: {
      "X-CSRF-TOKEN": csrf,
      "Content-Type": form
        ? "application/x-www-form-urlencoded"
        : "application/json",
    },
    body: form ? data : JSON.stringify(data),
  }).catch(() => {
    throw Error(`Can’t connect to ${document.title}. Check your connection and try again.`);
  });
  if (!res.ok) {
    if (res.status === 401 && url !== "login") {
      notify("Session ended. You may have signed in elsewhere. Sign in again.");
      useUI.setState({ logged: false });
      forgetConversation();client.clear();
      void session();
      throw Error("Session ended. You may have signed in elsewhere. Sign in again.");
    }
    if (res.status === 429 && url === "login")
      throw Error("Too many sign-in attempts. Wait a minute and try again.");
    if (res.status === 429) throw Error("Too many requests. Please wait a minute and try again.");
    if (res.status >= 502 && res.status <= 504)
      throw Error(`${document.title} is starting up or temporarily unavailable. Refresh in a minute and check whether your changes were saved.`);
    const error = await res.json().catch(() => ({}));
    if(res.status===409 && error?.code==="remaining_credit")
      throw Object.assign(Error(error.message),{code:error.code,impact:error});
    throw Error(
      (res.status < 500 && error?.message) ||
        (url === "login"
          ? "Check your username or email and password."
          : res.status === 403 ? "You don’t have access to this. If you just signed in, refresh the page."
          : res.status === 404 ? "We couldn’t find that item. Refresh the page and try again."
          : res.status === 400 ? "Check what you entered and try again."
          : "Something went wrong. Refresh the page and check your changes before trying again."),
    );
  }
  const text = await res.text();
  return text ? JSON.parse(text) : (undefined as T);
}
let conversation="";
export function conversationId(){return conversation}
export function forgetConversation(){
  client.removeQueries({queryKey:["match-preview"]});
  conversation="";
  try{sessionStorage.removeItem("glypharyn.conversation")}catch{}
}
export async function session() {
  try {
    const data = await request<{ csrf: string; authenticated: boolean; conversation?:string }>(
      "session",
    );
    csrf = data.csrf;
    if(!data.authenticated)forgetConversation();
    else conversation=data.conversation||"";
    if(data.authenticated){
      applyZone(fallbackZone);
      try{
        const result=await request<{zone:string}>("account/time-zone","POST",{zone:browserZone(),detect:true});
        applyZone(result.zone);
      }catch{
        const profile=await request<{reader_zone?:string}>("me");
        applyZone(profile.reader_zone||fallbackZone);
      }
    }
    useUI.setState({ ready: true, logged: data.authenticated });
  } catch {
    notify(`Can’t connect to ${document.title}. Trying again…`);
    setTimeout(session, 5000);
  }
}
export function useData<T>(url: string, poll?: number, enabled = true) {
  return useQuery({
    enabled,
    queryKey: [url],
    refetchOnWindowFocus: /^(library|reading|history|calendar|updates|analytics|insights)(?:[/?]|$)/.test(url) ? "always" : false,
    staleTime: url.startsWith("discover/") && /^(feed|trending)\?/.test(url.slice(9)) ? 300000 : 10000,
    queryFn: () => request<T>(url),
    refetchInterval: !poll || localStorage.vaultRefresh === "Manual" ? false : localStorage.vaultRefresh === "Data saver" ? Math.max(60000, poll) : poll,
  });
}
type Award={day:string;end:string;original:number|null};
export type CreditImpact={
  reports:(Award&{id:string;maximum:number})[];
  fixed:(Award&{before:number;after:number})[];
  total:number; lifetime:number; daily:Record<string,number>;
};
export async function save(
  url: string,
  body?: unknown,
  method = "POST",
  message = "Saved",
  onRemaining?: (question:string,impact:CreditImpact)=>void,
) {
  if (useUI.getState().saving) return false;
  useUI.setState({ saving: true });
  try {
    const result = await request(url, method, body);
    if (message) notify(message);
    await client.invalidateQueries({
      predicate: (q) => !String(q.queryKey[0]).startsWith("explore") && (!/^(account\/|notices|inbox)/.test(url)||!String(q.queryKey[0]).startsWith("discover/")),
    });
    return result ?? true;
  } catch (err) {
    if(onRemaining && (err as {code?:string})?.code==="remaining_credit")onRemaining((err as Error).message,(err as {impact:CreditImpact}).impact);
    else notify((err as Error).message);
    return false;
  } finally {
    useUI.setState({ saving: false });
  }
}
export function update(e: Entry, patch: Partial<Entry>) {
  const { title, status, rating, favorite, notes, shelves, revision, manga } = {
    ...e,
    ...patch,
  };
  return save(
    "library/" + e.id + (status==="Dropped" && e.status!=="Dropped"?"?confirmed=true":""),
    { title, status, rating, favorite, notes, shelves, revision, manga },
    "PUT",
  );
}
export const date = (s?: string) =>
  s
    ? instant(s).toLocaleDateString(undefined, {
        timeZone:/^\d{4}-\d\d-\d\d$/.test(s)?"UTC":readerZone,
        day: "numeric",
        month: "short",
        year: "numeric",
      })
    : "—";
