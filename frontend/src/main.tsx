import {MoriartySettings,Assistant,Signature,useMoriarty} from "./Moriarty";
import { Conversation } from "./comments";
import {applyZone,readerZone,supported} from "./clock";
import {CalendarBoards} from "./CalendarBoards";
import { PasswordField } from "./PasswordField";
import {useAccent, AccentPicker} from "./Appearance";
import { useEffect, useRef, useState, lazy, Suspense } from "react";
import { createRoot } from "react-dom/client";
import { QueryClientProvider } from "@tanstack/react-query";
import {
  BrowserRouter,
  Routes,
  Route,
  Link,
  NavLink,
  Navigate,
  useNavigate,
  useLocation,
} from "react-router-dom";
import {
  LayoutDashboard,
  LibraryBig,
  Layers,
  Upload,
  Heart,
  Folder,
  BookOpen,
  PanelsTopLeft,
  ScrollText,
  BookText,
  Bookmark,
  Sparkles,
  ChartColumn,
  Settings,
  Plus,
  Menu,
  History,
  DatabaseBackup,
  LogOut,
  ScanSearch,
  Tags,
  PanelLeft,
  Bell,
  ShieldCheck,
} from "lucide-react";
import { motion, MotionConfig } from "motion/react";
import { useForm } from "react-hook-form";
import { Account, Profile, Finder, signOut } from "./controls";
import { AccountSecurity, SignInHelp, StaffPanel } from "./Access";
import { InboxSettings } from "./Inbox";
import { Telegram } from "./Telegram";
import { TitleDialog } from "./releases";
import { client, session, useUI, request, notify, useData } from "./api";
import { Button } from "./components/ui/button";
import {
  Dashboard,
  Library,
  Details,
  HistoryPage,
  Updates,
  Collections,
} from "./library";
import { Genres } from "./genres";
const ImportCenter = lazy(() =>
  import("./imports").then((m) => ({ default: m.ImportCenter })),
);
const Admin = lazy(() => import("./admin"));
const Analytics = lazy(() => import("./analytics"));
import { Feed, Saved, formats } from "./feeds";
import { Discover, Backup } from "./discover";
import "@fontsource-variable/inter";
import "./style.css";
import "./polish.css";
import Review from "./review";
const links = [
  ["", "Dashboard", LayoutDashboard],
  ["library", "My Library", LibraryBig],
  ["chapters", "Chapter Manager", Layers],
  ["imports", "Import Center", Upload],
  ["favorites", "Favorites", Heart],
  ["bookmarks", "Bookmarks", Bookmark],
  ["collections", "Collections", Folder],
  ["genres", "Genres & Tags", Tags],
  ["discover/manga", "Manga", BookOpen],
  ["discover/manhwa", "Manhwa", PanelsTopLeft],
  ["discover/manhua", "Manhua", ScrollText],
  ["discover/novel", "Novel", BookText],
  ["picks", "For You", Sparkles],
  ["analytics", "Analytics", ChartColumn],
  ["review", "Match Review", ScanSearch],
  ["history", "Reading History", History],
  ["backup", "Backup & Restore", DatabaseBackup],
  ["updates", "Latest Updates", Bell],
  ["admin", "Admin panel", ShieldCheck],
  ["settings", "Settings", Settings],
] as const;
function Brand() {
  return (
    <div className="brand">
      <img src="/glyph.svg" alt="" width={31} height={31} /> {document.title}
    </div>
  );
}
function Login() {
  const [remember,keep]=useState(false);
  const [screen,show]=useState("login");
  const [active, activate] = useState(false);
  const {
    register, reset,
    handleSubmit,
    formState: { isSubmitting },
  } = useForm<{ username: string; password: string }>({defaultValues:{username:"",password:""}});
  useEffect(()=>{
    function onShow(event: PageTransitionEvent) {
      if (event.persisted) { reset(); activate(false); show("login"); }
    }
    window.addEventListener("pageshow", onShow);
    return ()=>window.removeEventListener("pageshow", onShow);
  },[reset]);
  return (
    <div className="login authPage">
      <div className="panel stack authCard">
      <Brand/>
      {screen==="login"&&<form
        className="stack authStep"
        autoComplete="off"
        onFocus={()=>activate(true)}
        onSubmit={handleSubmit(async (v) => {
          try {
            await request("login", "POST", new URLSearchParams({...v,remember:remember?"yes":"no"}));
            await session();
          } catch (e) {
            notify((e as Error).message);
          }
        })}
      >
        <div><h1>Welcome back</h1><p>Pick up where you left off.</p></div>
        <label>
          Username or verified email
          <input
            required
            autoComplete="off" autoCapitalize="none" spellCheck={false}
            {...register("username")}
          />
        </label>
        <PasswordField label="Password" readOnly={!active} autoComplete="off"
            required
            {...register("password")}/>
        <label className="row"><input type="checkbox" style={{width:"auto"}} checked={remember} onChange={e=>keep(e.target.checked)}/>Remember me</label>
        <Button disabled={isSubmitting}>Sign in</Button>
      </form>}
      <SignInHelp screen={screen} show={next=>{reset();show(next)}}/>
      <div className="infoLinks"><a href="/about.html">About</a><a href="/privacy.html">Privacy</a><a href="/terms.html">Terms</a></div>
      </div>
    </div>
  );
}
const Welcome=lazy(()=>import("./Welcome").catch(()=>{
  notify("The tour is unavailable. Refresh and try again in Settings.");
  return {default:()=><></>};
}));
function Preferences() {
  const [preview,show]=useState(false);
  const reader=useData<{display_name?:string;username:string}>("me").data;
  const [theme, set] = useState(localStorage.theme || "dark");
  return (
    <div className="stack settingsDesk">
      <div className="settingsNav">
        <div className="row wrap">{[["security","Account"],["gmail","Gmail"],["delivery","Updates"],["inbox","Inbox"],["lily","Telegram"],["clock","Time zone"],["reading","Reading"],["privacy","Privacy"],["moriarty","Moriarty"],["welcome-tour","Welcome tour"]].map(([id,name])=>
          <button key={id} onClick={()=>document.getElementById(id)?.scrollIntoView({block:"start"})}>{name}</button>)}</div>
      </div>
      <AccountSecurity/>
      <MoriartySettings/>
      <section id="welcome-tour" className="panel stack">
        <h2>Welcome tour</h2>
        <p>Explore Glypharyn again anytime. The examples won’t change your library or reading progress.</p>
        <button onClick={()=>show(true)}>Replay welcome tour</button>
        {preview&&<Suspense fallback={null}><Welcome start={0} name={reader?.display_name||reader?.username||""} replay close={()=>show(false)}/></Suspense>}
      </section>
      <div id="inbox"><InboxSettings/></div>
      <div id="lily"><Telegram /></div>
      <TimeZone/>
      <section id="reading" className="panel stack">
      <h2>Appearance</h2>
      <label>
        Theme
        <select
          value={theme}
          onChange={(e) => {
            set(e.target.value);
            localStorage.theme = e.target.value;
            document.documentElement.dataset.theme = e.target.value;
          }}
        >
          <option value="dark">Dark</option>
          <option value="oled">Pure black</option>
          <option value="light">Light</option>
        </select>
      </label>
      <AccentPicker/>
      <h2>Reading preferences</h2>
      <p>These choices apply in this browser. Reopen My Library to see your changes.</p>
      <div className="prefGrid">
        {[
          ["vaultView","Default library view",["grid","list","table"]],
          ["vaultSort","Default order",["Newest","Title","Rating","Chapter","Published chapters","Last read","Modified","Oldest"]],
          ["vaultSize","Titles per page",["24","12","48","72"]],
          ["vaultText","Text size",["Standard","Large","Extra large"]],
          ["vaultMotion","Animations",["System","Reduced"]],
          ["vaultRefresh","Automatic refresh",["Normal","Data saver","Manual"]],
        ].map(([key,label,options])=>(
          <label key={String(key)}>{label}
            <select defaultValue={localStorage[String(key)] || options[0]}
              onChange={e=>{
                localStorage[String(key)]=e.target.value;
                applyPreferences();
                if (key==="vaultRefresh" || key==="vaultMotion") window.location.reload();
              }}>
              {Array.from(options as string[]).map(o=><option key={o} value={o}>{o[0].toUpperCase()+o.slice(1)}</option>)}
            </select>
          </label>
        ))}
      </div>
      <p>Data saver checks for changes at most once a minute. With Manual, refresh the page to see changes. Backups and restores still run.</p>
      <div className="row wrap">

        <Link to="/collections">Manage collections →</Link>
        <button onClick={()=>{
          for(const key of ["theme","vaultSize","vaultView","vaultSort","vaultMotion","vaultText","vaultRefresh"]) localStorage.removeItem(key);
          window.location.reload();
        }}>Reset appearance and reading preferences</button>
      </div>
      </section>
      <section className="panel stack" id="privacy">
      <h2>Data &amp; privacy</h2>
      <p>{document.title} suggests titles based on what you read and like. When you search or check for new chapters, other sites may receive the title or series number.</p>
      <details>
        <summary>Which sites get this information?</summary>
        <p>MangaBaka helps find titles. MangaUpdates and, when enabled, Kitsu can also receive your search. MangaUpdates and MangaDex use the series number to check for new chapters. MangaDex may also receive the title to find English chapters.</p>
        <p>If enabled, WEBTOON, NovelUpdates and MADNovels can also check for chapters. You can always update your progress by hand.</p>
      </details>
      <a href="/privacy.html">Read the privacy policy →</a>
      <Link to="/backup">Backup & restore →</Link>
      <Button
        variant="outline"
        onClick={signOut}
      >
        <LogOut /> Sign out
      </Button>
      </section>
    </div>
  );
}
import { useTraffic } from "./api";
function Traffic(){
  const busy=useTraffic(s=>s.count>0);
  const [phase,set]=useState("");
  useEffect(()=>{
    if(!busy)set(old=>old?"done":"");
    const timer=setTimeout(()=>set(busy?"moving":""),busy?130:270);
    return ()=>clearTimeout(timer);
  },[busy]);
  return phase?<div role="progressbar" aria-label="Loading" className={"traffic "+phase}/>:null;
}
function Shell() {
  const intelligence=useMoriarty();
  const [asking,ask]=useState(false);
  useAccent();
  const [dismissed,dismiss]=useState(false);
  const { data: me } = useData<{ role: string; reader_zone?:string; welcome_step?:number|null; display_name?:string; username:string }>("me", 60000);
  useEffect(()=>{
    if(me?.reader_zone&&readerZone!==me.reader_zone&&supported(me.reader_zone)){
      applyZone(me.reader_zone);
      void client.invalidateQueries();
    }
  },[me?.reader_zone]);
  const admin = me?.role === "ADMIN";
  const saving = useUI((s) => s.saving);
  const { pathname,search,hash,key:routeKey } = useLocation(),
    menu = useUI((s) => s.menu);
  const [add, toggle] = useState(false),
    [compact, collapse] = useState(false),
    field = useRef<HTMLInputElement>(null);
  useEffect(() => {
    useUI.setState({ menu: false });
    window.scrollTo(0, 0);
  }, [pathname]);
  useEffect(()=>{
    if(!["#moriarty","#welcome-tour","#delivery","#lily","#gmail","#security","#discussion","#moderation","#database"].includes(hash))return;
    // Lazy routes and data-backed sections can mount after navigation.
    const locate=()=>{
      if(hash==="#moderation"){
        const consolePanel=document.querySelector<HTMLDetailsElement>("#adminConsole");
        if(consolePanel)consolePanel.open=true;
      }
      const el=document.getElementById(hash.slice(1));
      if(!el)return false;
      if(hash==="#database")el.querySelector<HTMLButtonElement>('button[aria-expanded="false"]')?.click();
      el.scrollIntoView({block:"start"});
      return true;
    };
    if(locate())return;
    const observer=new MutationObserver(()=>{if(locate())observer.disconnect()});
    observer.observe(document.body,{childList:true,subtree:true});
    const timer=setTimeout(()=>observer.disconnect(),10000);
    return ()=>{clearTimeout(timer);observer.disconnect()};
  },[routeKey,hash]);
  useEffect(() => {
    const hot = (ev: KeyboardEvent) => {
      if(document.querySelector("dialog[open]"))return;
      if ((ev.metaKey || ev.ctrlKey) && ev.key === "k") {
        ev.preventDefault();
        field.current?.focus();
      }
      if (ev.key === "Escape") useUI.setState({ menu: false });
    };
    window.addEventListener("keydown", hot);
    return () => window.removeEventListener("keydown", hot);
  }, []);
  const title = links.find(([p]) => "/" + p === pathname)?.[1];
  return (
    <div
      className={"shell " + (compact ? "compact " : "") + (menu ? "menu" : "")}
    >
      {!dismissed&&typeof me?.welcome_step==="number"&&me.welcome_step>=0&&me.welcome_step<6&&
        <Suspense fallback={null}><Welcome start={me.welcome_step} name={me.display_name||me.username} replay={false} close={()=>dismiss(true)}/></Suspense>}
      {menu && (
        <button
          aria-label="Close navigation"
          className="scrim"
          onClick={() => useUI.setState({ menu: false })}
        />
      )}
      <aside>
        <Link to="/">
          <Brand />
        </Link>
        <nav>
          {me?.role==="MODERATOR"&&<div><NavLink to="/settings?panel=moderation" onClick={()=>useUI.setState({menu:false})}><ShieldCheck/><span>Moderator panel</span></NavLink></div>}
          {intelligence?.guide&&<div><button className="casePill" title="Ask Moriarty" aria-label="Ask Moriarty" onClick={()=>{useUI.setState({menu:false});ask(true)}}><Signature/><span>Moriarty</span></button></div>}
          {links.map(([path, name, Icon], i) =>
            path === "admin" && !admin ? null : (
              <div key={path} className={path === "settings" ? "bottom" : ""}>
                {(path === "discover/manga" ||
                  path === "picks" ||
                  path === "review") && (
                  <small>
                    {path === "discover/manga"
                      ? "Discover"
                      : path === "picks"
                        ? "Insights"
                        : "Manage"}
                  </small>
                )}
                <NavLink
                  to={"/" + path}
                  title={name}
                  onClick={() => useUI.setState({ menu: false })}
                >
                  <Icon />
                  <span>{name}</span>
                </NavLink>
                {path==="settings" && <button title="Log out" aria-label="Log out" className="quickExit" onClick={signOut}><LogOut/><span>Log out</span></button>}
              </div>
            ),
          )}
        </nav>
      </aside>
      <header>
        <button
          aria-label="Toggle sidebar"
          className="desktop"
          onClick={() => collapse(!compact)}
        >
          <PanelLeft />
        </button>
        <button
          aria-label="Menu"
          className="mobile"
          onClick={() => useUI.setState({ menu: true })}
        >
          <Menu />
        </button>
        <Finder field={field} />
        <Button onClick={() => toggle(true)} aria-label="Add title">
          <Plus />
          <span>Add title</span>
        </Button>
        <Account />
      </header>
      {asking&&intelligence?.guide&&<Assistant key={String(intelligence.personal)} close={()=>ask(false)}/>}
      <motion.main
        inert={saving}
        aria-busy={saving}
        key={pathname+"@"+(me?.reader_zone||readerZone)}
        initial={{ opacity: 0, y: 4 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.18 }}
      >
        {title && <h1>{title}</h1>}
        <Suspense fallback={<div className="skeleton" />}>
          <Routes>
            <Route path="/" element={<Dashboard />} />
            {["library", "favorites", "chapters"].map((p) => (
              <Route
                key={p}
                path={"/" + p}
                element={
                  p === "favorites" ? <Saved favorites /> : <Library mode={p} />
                }
              />
            ))}
            <Route path="/review" element={<Review />} />
            <Route path="/imports" element={<ImportCenter />} />
            <Route path="/title/:id" element={<Details />} />
            <Route
              path="/explore"
              element={<Navigate replace to="/discover/manga" />}
            />
            {formats.map((format) => (
              <Route
                key={format}
                path={"/discover/" + format}
                element={<Feed key={format} format={format} />}
              />
            ))}
            <Route path="/bookmarks" element={<Saved />} />
            <Route path="/picks" element={<Discover picks />} />
            <Route path="/genres" element={<Genres />} />
            <Route path="/collections" element={<Collections />} />
            <Route path="/history" element={<><CalendarBoards/><HistoryPage /></>} />
            <Route path="/analytics" element={<Analytics />} />
            <Route path="/backup" element={<Backup />} />
            <Route
              path="/admin"
              element={
                !me ? (
                  <div className="skeleton" />
                ) : admin ? (
                  <Admin />
                ) : (
                  <Navigate to="/" replace />
                )
              }
            />
            <Route path="/profile" element={<Profile />} />
            <Route path="/settings" element={me?.role==="MODERATOR"&&new URLSearchParams(search).get("panel")==="moderation"?<StaffPanel/>:<Preferences />} />
            <Route path="*" element={<Link to="/">Back to dashboard</Link>} />
            <Route path="/updates" element={new URLSearchParams(search).has("reply")?<Conversation/>:<Updates />} />
          </Routes>
        </Suspense>
        <footer>
          Catalogue data via{" "}
          <a
            href="https://mangabaka.org/about/data-license"
            target="_blank"
            rel="noreferrer"
          >
            MangaBaka · CC BY-NC-SA 4.0
          </a>{" "}
          · Releases via{" "}
          <a href="https://www.mangaupdates.com/" rel="noreferrer">
            MangaUpdates
          </a>{" "}
          and{" "}
          <a href="https://mangadex.org/" rel="noreferrer">
            MangaDex
          </a>{" "}
          · Artwork belongs to its respective owners.{" "}<a href="/about.html">About</a> · <a href="/privacy.html">Privacy</a> · <a href="/terms.html">Terms</a>
        </footer>
      </motion.main>
      <div className="dock">
        {[...links.slice(0,3),links[12]].map(([p, name, Icon], i) => (
          <NavLink key={p} to={"/" + p}>
            {p === "" ? <img src="/glyph.svg" width={24} height={24} alt="" /> : <Icon />}
            {["Home", "Library", "Chapters", "For You"][i]}
          </NavLink>
        ))}
        <button onClick={() => useUI.setState({ menu: true })}>
          <Menu />
          More
        </button>
      </div>
      <Traffic />
      {add && <TitleDialog close={() => toggle(false)} />}
    </div>
  );
}
import {TimeZone} from "./TimeZone";
function App() {
  const { ready, logged, message } = useUI();
  return (
    <>
      {!ready ? (
        <div className="login">
          <Brand />
        </div>
      ) : logged ? (
        <Shell />
      ) : (
        <Login />
      )}
      {message && (
        <div key={message} role="status" className="toast" data-warning={/failed|unavailable|check your username|expired|limit|couldn’t|invalid|cannot|wrong|wait|too many/i.test(message)}>
          {message}
        </div>
      )}
    </>
  );
}
function applyPreferences() {
  const root = document.documentElement;
  root.dataset.motion = localStorage.vaultMotion || "System";
  root.style.fontSize = localStorage.vaultText === "Large" ? "110%" : localStorage.vaultText === "Extra large" ? "120%" : "";
}
applyPreferences();
document.documentElement.dataset.theme = localStorage.theme || "dark";
void session();
createRoot(document.getElementById("root")!).render(
  <QueryClientProvider client={client}>
    <MotionConfig reducedMotion={localStorage.vaultMotion === "Reduced" ? "always" : "user"}>
      <BrowserRouter>
        <App />
      </BrowserRouter>
    </MotionConfig>
  </QueryClientProvider>,
);
