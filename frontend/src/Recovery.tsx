import { useEffect, useState } from "react";
import { client, notify, request } from "./api";
import { Button } from "./components/ui/button";

type Job = {id:string; stage:string; percent:number; message:string};
const choices = {
  restore: ["Restore library", "Start with an empty library. Import titles, reading history and bookmarks."],
  merge: ["Merge library", "Add missing titles. Keep existing progress, notes and ratings when a title or linked edition matches."],
  replace: ["Replace library", "Replace your titles, history, manual lists, collections and bookmarks. Other readers and discussions are unaffected."],
};
type Mode = keyof typeof choices;

export function Recovery({backup, clear, lock, saving}: {backup:unknown; clear:()=>void; lock:(active:boolean)=>void; saving:boolean}) {
  const [mode, choose] = useState<Mode>("restore");
  const [job, setJob] = useState<Job>();
  const [busy, setBusy] = useState(false);
  const [error, fail] = useState("");
  const [word, type] = useState("");
  const [saved, acknowledge] = useState(false);
  useEffect(() => { choose("restore"); type(""); acknowledge(false); fail(""); }, [backup]);
  const running = job?.stage === "running";
  const locked = busy || running || saving;
  useEffect(()=>lock(locked),[lock,locked]);
  useEffect(() => {
    let active = true;
    let timer = 0;
    async function poll() {
      try {
        const state = await request<Job>("admin/restoration");
        if (!active) return;
        if (state.stage === "running") {
          setJob(state);
          fail("");
          timer = window.setTimeout(poll, 1200);
        } else if (state.stage !== "idle") {
          setJob(state);
          if (running) fail("");
          if (state.stage === "done" && running) {
            clear();
            notify("Library restored");
            void client.invalidateQueries();
          }
        } else if (running) {
          setJob(undefined);
          fail("We lost track of the restore. Check your library before trying again.");
        }
      } catch (e) {
        if (!active) return;
        fail((e as Error).message);
        if (running) timer = window.setTimeout(poll, 4000);
      }
    }
    if (!busy) void poll();
    return () => {active=false; clearTimeout(timer);};
  }, [running,busy]);
  async function start() {
    if (!backup || locked) return;
    if (!confirm(mode === "replace" ? "Permanently replace this library with the selected backup?" : choices[mode][0] + "?")) return;
    fail(""); setBusy(true);
    try {
      const state = await request<Job>("admin/restoration?mode=" + mode +
        (mode === "replace" ? "&confirm=" + word : ""), "POST", backup);
      setJob(state);
      type(""); acknowledge(false);
    } catch(e) {fail((e as Error).message);}
    finally {setBusy(false);}
  }
  async function download() {
    setBusy(true); fail("");
    try {
      const res = await fetch("/api/export/json");
      if(!res.ok) throw Error("Could not export current library.");
      const file = await res.blob();
      if (!Array.isArray(JSON.parse(await file.text()).entries)) throw Error("Invalid download.");
      const a = document.createElement("a");
      a.href = URL.createObjectURL(file);
      a.download = document.title.toLowerCase()+"-before-replace-" + Date.now() + ".json";
      a.click();
      window.setTimeout(()=>URL.revokeObjectURL(a.href),60000);
      acknowledge(true);
    } catch(e) {fail((e as Error).message);}
    finally {setBusy(false);}
  }
  return <div className="stack recovery">
    {!!backup && !running && <>
      <label>Restore mode
        <select disabled={locked} value={mode} onChange={e=>{choose(e.target.value as Mode); type(""); acknowledge(false);}}>
          <option value="restore">Restore into empty library</option>
          <option value="merge">Merge · keep existing titles</option>
          <option value="replace">Replace current library</option>
        </select>
      </label>
      <p>{choices[mode][1]}</p>
      {mode === "replace" && <>
        <Button variant="outline" disabled={locked} onClick={download}>Download current library first</Button>
        {saved && <label>Check that the download finished, then type REPLACE
          <input value={word} autoComplete="off" onChange={e=>type(e.target.value)} />
        </label>}
      </>}
      <Button disabled={locked || (mode==="replace" && (!saved || word !== "REPLACE"))} onClick={start}>
        {busy ? "Preparing…" : choices[mode][0]}
      </Button>
    </>}
    {job && (running || !backup || job.stage==="failed") && <div aria-live="polite">
      {job.stage !== "failed" && <>
        <div className="row between"><b>{running?"Restoring records":"Last restore"}</b><strong>{job.percent}%</strong></div>
        <progress value={job.percent} max={100} aria-label="Restore completion" />
      </>}
      <p>{running ? "You can leave this page and return to check progress." : job.message}</p>
    </div>}
    {error && <p role="alert">{error}</p>}
  </div>;
}
