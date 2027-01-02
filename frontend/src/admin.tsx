import {MailCentre} from "./Delivery";
import {Appearance} from "./Backgrounds";
import {Palette as ArtIcon} from "lucide-react";
import {LilyMark,Registry} from "./Registry";
import {SourceManager} from "./SourceManager";
import {stampAt} from "./clock";
import { PasswordField } from "./PasswordField";
import {Preview, type CardData} from "./feeds";
import {HistoryVisibility} from "./ReadingPass";
import {ChartSettings,CatalogueSettings} from "./Appearance";
import { AdminConsole, Disconnect } from "./Access";
import { Telegram } from "./Telegram";
import {MoriartyAdmin} from "./MoriartyAdmin";
import {Signature} from "./Moriarty";
import { useState, useEffect, useRef } from "react";
import { Link, useNavigate, useSearchParams } from "react-router-dom";
import {
  Mail, Activity,
  Ban,
  ChevronRight,
  ShieldCheck,
  UsersRound,
  Undo2,
  UserPlus,
  BookOpen,
  MessagesSquare,
  Search,
  LogOut,
  VolumeX,
  Volume2,
} from "lucide-react";
import { useData, save, useUI, request, notify } from "./api";
import { Button } from "./components/ui/button";
import { Readers, passwordHint } from "./controls";
import { Badges } from "./badges";

type Check={ok:boolean;message:string;at:string};
type MailStatus={sender?:string;configured:boolean;linked:boolean;errors:number;connection?:Check;delivery?:Check};
function MailChecks(){
  const health=useData<MailStatus>("admin/gmail/health");
  const [busy,setBusy]=useState("");
  const [error,setError]=useState("");
  const state=health.data;
  async function run(action:"check"|"test"){
    if(action==="test"&&!confirm("Send one test message to your own verified Gmail address?"))return;
    setBusy(action);setError("");
    try{
      await request<Check>("admin/gmail/"+action,"POST");
      await health.refetch();
    }catch(e){setError(e instanceof Error?e.message:"Refresh to check the result.")}
    finally{setBusy("")}
  }
  function detail(label:string,result?:Check){
    return <div><dt>{label}</dt><dd className={result?(result.ok?"probeOk":"probeFail"):""}>
      {result?(result.ok?"Passed":"Check failed"):"Untested"}</dd>
      {result&&<small>{result.message}<br/>{stampAt(result.at)}</small>}</div>;
  }
  return <section className="panel stack serviceChecks">
    <div className="row wrap between"><h3 className="row"><Activity/> Gmail service</h3>
      <Button variant="outline" disabled={!!busy||health.isFetching} onClick={()=>void health.refetch()}>Refresh status</Button></div>
    {health.isError?<p role="alert">Couldn’t refresh Gmail status. Please retry.</p>:!state?<p>Checking settings…</p>:<>
      <dl className="dbStats">
        <div><dt>Sender settings</dt><dd>{state.configured?"Configured":"Incomplete"}</dd>
        <small>Glypharyn · {state.sender||"Sender unavailable"}</small><small>{state.errors} account mail errors since restart</small></div>
        {detail("Connection",state.connection)}{detail("Test email",state.delivery)}
      </dl>
      <small>Checks reset on restart. Check connection refreshes the Google sign-in without sending mail.
        {state.linked?" Test mail goes only to your verified Gmail.":" Link your Gmail in Settings to receive a test."}</small>
      <div className="row wrap">
        <Button disabled={!!busy||!state.configured} variant="outline" onClick={()=>run("check")}>{busy==="check"?"Connecting…":"Check connection"}</Button>
        <Button disabled={!!busy||!state.configured||!state.linked} onClick={()=>run("test")}><Mail/>{busy==="test"?"Sending…":"Send test email"}</Button>
      </div>
      <small>Each check is available once every two minutes. Only your inbox can confirm receipt.</small>
      {error&&<p role="alert">{error}</p>}
    </>}
  </section>;
}
type Departure = {id:number; username:string; joined_via?:string; joined_on?:string; deleted_on:string};
function origin(method?:string) {
  return method==="public"?"Public signup":method==="invite"?"Invitation":method==="manual"?"Created by admin":"Earlier account · origin unknown";
}
type Reader = {
  joined_via?:string; joined_on?:string; verified_email?:string; chats:number;
  id: number;
  username: string;
  role: string;
  display_name?: string;
  badges: string;
  banned: boolean;
  muted: boolean;
  titles: number;
  posts: number;
  last_login?: string;
  last_read?: string;
};
type BanItem = { id: number; title: string; format: string; created: string };
type Event = {
  series?:number;
  id: number;
  subject: string;
  actor: string;
  action: string;
  created: string;
};
type Row = {
  series?: number;
  id: number;
  title: string;
  chapter: string;
  status: string;
  previous: string;
  undone: boolean;
  happened: string;
  modified: string;
  body: string;
  created: string;
  spoiler: boolean;
};
type ActivityData = { library: Row[]; progress: Row[]; comments: Row[] };
function stamp(s?: string) {
  return s
    ? stampAt(s)
    : "Never";
}
function ReaderActivity({ id }: { id: number }) {
  const [view, set] = useState<keyof ActivityData>("progress");
  const { data, isError, refetch } = useData<ActivityData>(
    "admin/readers/" + id,
    30000,
  );
  return (
    <section className="stack panel">
      <div className="row between wrap">
        <h2 className="row">
          <Activity /> Recent activity
        </h2>
        <button onClick={() => refetch()}>Refresh</button>
      </div>
      <select
        aria-label="Activity type"
        value={view}
        onChange={(e) => set(e.target.value as keyof ActivityData)}
      >
        <option value="progress">Chapter changes</option>
        <option value="library">Recently updated titles</option>
        <option value="comments">Comments & replies</option>
      </select>
      {!data ? (
        isError ? (
          <p>Unable to load activity.</p>
        ) : (
          <div className="skeleton" />
        )
      ) : data[view].length === 0 ? (
        <p>No activity in this section.</p>
      ) : (
        <div className="activityList readerActivity">
          {data[view].map((x) => (
            <div key={x.id} className="auditRow">
              <ActivityTitle series={x.series} title={x.title}/>
              {view === "comments" ? (
                <>
                  {x.spoiler ? (
                    <details>
                      <summary>Show spoiler</summary>
                      <p>{x.body}</p>
                    </details>
                  ) : (
                    <p>{x.body}</p>
                  )}
                  <button
                    className="danger"
                    onClick={() =>
                      confirm("Remove this post for everyone?") &&
                      save(
                        "admin/readers/" + id + "/comments/" + x.id,
                        undefined,
                        "DELETE",
                        "Comment removed",
                      )
                    }
                  >
                    Remove post
                  </button>
                </>
              ) : (
                <p>
                  {view === "progress"
                    ? (x.previous || "Start") +
                      " → " +
                      (x.chapter || "Reset") +
                      (x.undone ? " · Undone" : "")
                    : x.status + " · Ch. " + (x.chapter || "—")}
                </p>
              )}
              <small>{stamp(x.happened || x.modified || x.created)}</small>
            </div>
          ))}
        </div>
      )}
      <small>Latest 30 records in each section</small>
    </section>
  );
}
function Manage({ r }: { r: Reader }) {
  const navigate = useNavigate();
  const [confirmation, typeName] = useState("");
  const [badges, setBadges] = useState(r.badges.split(",").join(", "));
  const tokens = badges
    .split(",")
    .map((x) => x.trim())
    .filter(Boolean);
  const busy = useUI((s) => s.saving);
  const change = (action: string, extra: Record<string, unknown> = {}) =>
    save(
      "admin/readers/" + r.id,
      { action, ...extra },
      "PUT",
      "Reader updated",
    );
  const confirmAction = (action: string) => {
    if (
      confirm(
        action[0].toUpperCase() +
          action.substring(1) +
          " @" +
          r.username +
          "?" +
          (action === "ban"
            ? " This ends access and keeps their library."
            : ""),
      )
    )
      void change(action);
  };
  return (
    <div className="stack">
      <Link to="/admin">← All readers</Link>
      <div className="adminGrid">
        <div className="stack">
          <section className="stack panel">
            <div className="row wrap between">
              <h2>@{r.username}</h2>
              <small className={r.banned ? "danger" : ""}>
                {r.banned ? "Banned" : r.muted ? "Muted" : "Active"}
              </small>
            </div>
            <small>{origin(r.joined_via)}</small><small>Last sign-in · {stamp(r.last_login)}</small>
            <form
              className="stack"
              onSubmit={async (ev) => {
                ev.preventDefault();
                const fields = Object.fromEntries(
                  new FormData(ev.currentTarget),
                );
                await change("profile", { ...fields, badges: tokens });
              }}
            >
              <label>
                Username
                <input
                  name="username" readOnly
                  required
                  autoComplete="off"
                  minLength={3}
                  maxLength={40}
                  defaultValue={r.username}
                />
              </label>
              <label>
                Display name
                <input
                  name="displayName"
                  maxLength={70}
                  defaultValue={r.display_name || ""}
                />
              </label>
              <label>
                Custom badges
                <input
                  value={badges}
                  onChange={(e) => setBadges(e.target.value)}
                  placeholder="Early reader, Collector"
                />
              </label>
              <small>
                Separate up to three badges with commas. Each can have 24
                characters. Badges are decorative.
              </small>
              {tokens.length > 0 && (
                <div className="row wrap">
                  <Badges badges={tokens.slice(0, 3).join(",")} />
                </div>
              )}
              <Button disabled={busy}>Save reader</Button>
            </form>
          </section>
          <section className="panel stack">
            <h3>Account & connections</h3>
            <p>{origin(r.joined_via)} {r.joined_on && " · "+stamp(r.joined_on)}</p>
            <Link to={"/admin?tab=telegram&reader="+r.id}><MessagesSquare/> Telegram · {r.chats}/2 connected →</Link>
            <Link to="/admin?tab=gmail"><Mail/> Gmail · {r.verified_email||"Not linked"} →</Link>
          </section>
          <section className="panel stack">
            <h2>Access & moderation</h2>
            <div className="adminActions">
              <Button
                variant="outline"
                disabled={busy}
                onClick={() => confirmAction(r.muted ? "unmute" : "mute")}
              >
                {r.muted ? <Volume2 /> : <VolumeX />}
                {r.muted ? "Unmute" : "Mute"} comments
              </Button>
              <Button
                variant="outline"
                disabled={busy}
                onClick={() => confirmAction("sign out")}
              >
                <LogOut />
                Sign out reader
              </Button>
              <Button
                variant="outline"
                disabled={busy}
                onClick={() => confirmAction("remove photo")}
              >
                Remove photo
              </Button>
              <Button
                variant="outline"
                className={r.banned ? "" : "danger"}
                disabled={busy}
                onClick={() => confirmAction(r.banned ? "unban" : "ban")}
              >
                {r.banned ? <Undo2 /> : <Ban />}
                {r.banned ? "Unban" : "Ban"} reader
              </Button>
            </div>
            <details>
              <summary>Reset password</summary>
              <form
                className="stack"
                onSubmit={async (e) => {
                  e.preventDefault();
                  const form = e.currentTarget;
                  if (
                    confirm("Replace the password and sign this reader out?") &&
                    (await change("reset password", {
                      password: new FormData(form).get("password"),
                    }))
                  )
                    form.reset();
                }}
              >
                <PasswordField label="New reader password" name="password"
                    autoComplete="new-password"
                    required
                    minLength={8}/>
                <small>{passwordHint}</small>
                <Button disabled={busy}>Reset and sign out</Button>
              </form>
            </details>
            <details className="dangerZone">
              <summary>Delete reader</summary>
              <div className="stack">
                <p>Deletes this account, its library, import logs and comments. Other readers’ replies stay in place. This cannot be undone.</p>
                <label>Type {r.username} to confirm
                  <input autoComplete="off" value={confirmation} onChange={e=>typeName(e.target.value)} />
                </label>
                <Button disabled={busy || confirmation !== r.username}
                  onClick={async()=>{
                    if (confirm("Permanently delete @" + r.username + " and their library?") &&
                      await save("admin/readers/"+r.id, {username:confirmation}, "DELETE", "Reader deleted"))
                      navigate("/admin", {replace:true});
                  }}>Permanently delete reader</Button>
              </div>
            </details>
          </section>
        </div>
        <ReaderActivity id={r.id} />
      </div>
    </div>
  );
}
export default function Admin() {
  const [params] = useSearchParams(),
    tab = params.get("tab") || "readers",
    user = params.get("reader");
  const [query, set] = useState("");
  const {
    data: people,
    isError,
    refetch,
  } = useData<Reader[]>("admin/readers", 30000);
  const connections=useData<{id:number;username:string;verified_email?:string;role:string;email_retry?:string;email_chapters:string;email_general:number}[]>("admin/gmail",30000,tab==="gmail");
  const bans = useData<BanItem[]>("admin/bans", undefined, tab === "bans");
  const focus=Number(params.get("focus"))||0;
  const departures=useData<Departure[]>("admin/departures?focus="+focus,undefined,tab==="departures");
  const log = useData<Event[]>("admin/log", undefined, tab === "log");
  useEffect(()=>{set("")},[tab,user]);
  if (!people)
    return isError ? (
      <button onClick={() => refetch()}>Retry reader list</button>
    ) : (
      <div className="skeleton" />
    );
  const readers = people.filter((r) => r.role === "READER" || (tab==="telegram" && r.role==="MODERATOR"));
  const selected = readers.find((r) => String(r.id) === user);
  const matches = (s: string) =>
    s.toLowerCase().includes(query.trim().toLowerCase());
  const rows = readers.filter((r) =>
    matches(r.username + " " + (r.display_name || "")),
  );
  const hidden = bans.data?.filter((b) => matches(b.title));
  return (
    <div className="stack adminPage">
      <div className="row between wrap">
        <h1 className="row">
          <ShieldCheck /> Admin
        </h1>
        <small>
          {readers.length} standard · {readers.filter((r) => r.banned).length}{" "}
          banned
        </small>
      </div>
      <AdminConsole/>
      <CatalogueSettings/>
      <ChartSettings/>
      {tab==="readers"&&<section className="panel"><HistoryVisibility global/></section>}
      <nav className="adminTabs">
        {(
          [
            ["readers", "Readers", UsersRound],
            ["sources","Sources",BookOpen],
            ["moriarty","Moriarty",Signature],
            ["bans", "Banned titles", Ban],
            ["telegram", "Lily", LilyMark],
            ["appearance","Appearance",ArtIcon],
            ["gmail","Mail",Mail],
            ["log", "Activity log", Activity],
            ["departures","Deleted accounts",UserPlus],
          ] as const
        ).map(([key, name, Icon]) => (
          <Link
            key={key}
            aria-current={tab === key ? "page" : undefined}
            to={"/admin?tab=" + key}
            onClick={() => set("")}
          >
            <Icon />
            {name}
          </Link>
        ))}
      </nav>
      {tab==="appearance"? <Appearance/> : tab==="moriarty" ? <MoriartyAdmin/> : tab==="sources" ? <SourceManager/> : selected ? (
        tab==="telegram" ? <><Link to="/admin?tab=telegram">← All connections</Link>
          <Telegram key={selected.id} reader={selected.id} name={selected.username}/></> :
        <Manage key={selected.id} r={selected} />
      ) : tab === "telegram" ? (
        <div className="stack">
          <Registry lily/>
          <p>Review connected readers, pause a chat or revoke access. Readers must verify new chats themselves.</p>
          <Link to="/settings">Manage my Telegram connections →</Link>
          {!readers.length && <p>No standard readers yet.</p>}
          <label>Find a reader<input type="search" value={query} onChange={e=>set(e.target.value)} placeholder="Username or display name"/></label>
          {rows.map(r=><Link className="panel row between" key={r.id} to={"/admin?tab=telegram&reader="+r.id}>
            @{r.username} <small>{r.chats}/2 chats · Manage →</small></Link>)}
        </div>
      ) : tab==="gmail" ? <section className="stack">
          <MailCentre><MailChecks/>
          <h2>Gmail connections</h2>
          {connections.isError?<button onClick={()=>connections.refetch()}>Retry Gmail list</button>:connections.data?.map(r=>
            <article key={r.id} className="panel stack gmailBox">
              <strong>@{r.username}</strong><span>{r.verified_email||"Not connected"}</span>
              <small>Chapters · {r.email_chapters} · Account updates {r.email_general?"on":"off"}</small>
              {r.email_retry&&<small>Delivery delayed · retry pending</small>}
              {r.role==="ADMIN"?<Link to="/settings#gmail">Manage in Settings →</Link>:r.verified_email&&<Disconnect key={r.verified_email} id={r.id} email={r.verified_email}/>}
            </article>)}
        </MailCentre></section> : tab==="departures" ? <section className="panel stack">
          <h2>Reader deletions</h2><small>Latest 100 self-deletions. Earlier signup details may be unknown.</small>
          {departures.isError?<button onClick={()=>departures.refetch()}>Retry</button>:!departures.data?<div className="skeleton"/>:
            !departures.data.length?<p>No recorded deletions.</p>:departures.data.map(d=>
              <article className="auditRow" key={d.id} style={d.id===focus?{borderLeft:"3px solid var(--accent)",paddingLeft:12}:undefined}>
                <strong>@{d.username}</strong><p>{origin(d.joined_via)} {d.joined_on&&" · "+stamp(d.joined_on)}</p>
                <small>Deleted · {stamp(d.deleted_on)}</small>
              </article>)}
        </section> : tab === "log" ? (
        <section className="panel stack">
          <h2>Recent admin and moderator actions</h2>
          {log.isError ? (
            <button onClick={() => log.refetch()}>Retry</button>
          ) : !log.data ? (
            <div className="skeleton" />
          ) : !log.data.length ? (
            <p>No moderation actions yet.</p>
          ) : (
            log.data.map((x) => (
              <div className="auditRow" key={x.id}>
                {["hide from Discover","restore to Discover"].includes(x.action)
                  ?<ActivityTitle title={x.subject} series={x.series}/>:<strong>{x.subject}</strong>}
                <p>
                  {x.action} · @{x.actor}
                </p>
                <small>{stamp(x.created)}</small>
              </div>
            ))
          )}
        </section>
      ) : (
        <>
          <div className="adminSearch">
            <Search />
            <input
              type="search"
              placeholder={
                tab === "bans" ? "Find a hidden title…" : "Find a reader…"
              }
              value={query}
              onChange={(e) => set(e.target.value)}
            />
          </div>
          {tab === "bans" ? (
            <section className="panel stack">
              <h2>Banned titles</h2>
              <p>
                Hidden from Discover for everyone. Existing library entries and
                bookmarks stay available.
              </p>
              {bans.isError ? (
                <button onClick={() => bans.refetch()}>Retry</button>
              ) : !hidden ? (
                <div className="skeleton" />
              ) : !hidden.length ? (
                <p>No banned titles found.</p>
              ) : (
                hidden.map((x) => (
                  <div key={x.id} className="auditRow row between wrap">
                    <div>
                      <ActivityTitle series={x.id} title={x.title}/>
                      <p>
                        {x.format} · {stamp(x.created)}
                      </p>
                    </div>
                    <Button
                      variant="outline"
                      onClick={() =>
                        save(
                          "admin/bans/" + x.id,
                          undefined,
                          "DELETE",
                          "Restored to Discover",
                        )
                      }
                    >
                      <Undo2 />
                      Unban
                    </Button>
                  </div>
                ))
              )}
            </section>
          ) : (
            <>
              <div className="readerList">
                {rows.map((r) => (
                  <Link
                    key={r.id}
                    className="panel readerCard"
                    to={"/admin?reader=" + r.id}
                  >
                    <div className="row between">
                      <strong>{r.display_name || r.username}</strong>
                      <ChevronRight />
                    </div>
                    <div className="row wrap">
                      <small>@{r.username}</small>
                      <span className={r.banned ? "danger" : ""}>
                        {r.banned ? "Banned" : r.muted ? "Muted" : "Active"}
                      </span>
                      <Badges badges={r.badges} />
                    </div>
                    <div className="row wrap">
                      <BookOpen />
                      {r.titles} titles <MessagesSquare />
                      {r.posts} posts
                    </div>
                    <small>{origin(r.joined_via)}</small><small>Last sign-in · {stamp(r.last_login)}</small>
                  </Link>
                ))}
              </div>
              {!rows.length && (
                <p>
                  {query
                    ? "No matching readers."
                    : "Create a reader to get started."}
                </p>
              )}
              <details className="panel">
                <summary>
                  <UserPlus /> Add reader
                </summary>
                <Readers />
              </details>
            </>
          )}
        </>
      )}
    </div>
  );
}

function ActivityTitle({series,title}:{series?:number;title?:string}){
  const navigate=useNavigate();
  const [busy,wait]=useState(false);
  const [card,show]=useState<CardData>();
  const [unmatched,showName]=useState(false);
  if(!title)return <strong>Title unavailable</strong>;
  async function open(){
    wait(true);
    try{
      const match=await request<{entry?:number;series?:number}>("admin/title?"+
        (series?"series="+series:"title="+encodeURIComponent(title||"")));
      if(match.entry){navigate("/title/"+match.entry);return}
      if(!match.series){showName(true);return}
      const [item]=await request<CardData[]>("discover/cards?ids="+match.series);
      if(!item)notify("This title is no longer available.");
      else if(item.entry)navigate("/title/"+item.entry.id);
      else show(item);
    }catch{notify("Couldn’t open this title. Try again.")}
    finally{wait(false)}
  }
  return <><button className="activityTitle" disabled={busy} onClick={open}>{title}</button>
    {unmatched&&<Unmatched title={title} close={()=>showName(false)}/>}
    {card&&<Preview card={card} close={()=>show(undefined)}/>}</>
}

function Unmatched({title,close}:{title:string;close:()=>void}){
  const dialog=useRef<HTMLDialogElement>(null);
  useEffect(()=>{dialog.current?.showModal()},[]);
  return <dialog className="discoveryDetail" aria-label="Title details" ref={dialog} onCancel={close}>
    <section className="stack">
      <div className="row between"><small>Unmatched title</small><button onClick={close}>Close</button></div>
      <h2>{title}</h2>
      <p>There’s no exact match for this title yet. Choose a format to search Discover.</p>
      <div className="row wrap">{["manga","manhwa","manhua","novel"].map(format=>
        <Link className="chip" key={format} to={"/discover/"+format+"?q="+encodeURIComponent(title)}>
          {format[0].toUpperCase()+format.slice(1)}
        </Link>)}</div>
    </section>
  </dialog>
}
