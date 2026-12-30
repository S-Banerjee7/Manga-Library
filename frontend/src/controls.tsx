import {forgetConversation} from "./api";
import { PasswordField } from "./PasswordField";
import { Published, publishedOrder } from "./Published";
import { Badges } from "./badges";
import { useState, useEffect, useRef, type RefObject } from "react";
import { Link, useNavigate, useLocation } from "react-router-dom";
import { LogOut, UserRound, Search, SlidersHorizontal } from "lucide-react";
import { useData, save, notify, client, request, session } from "./api";
import { Button } from "./components/ui/button";
import type { Index } from "./genres";
type Me = {
  username: string;
  display_name: string;
  avatar: string;
  role: string;
  badges?: string;
  muted?: boolean;
};

export function Photo({
  label,
  choose,
  size = 900,
}: {
  label: string;
  choose: (s: string) => void;
  size?: number;
}) {
  return (
    <label>
      {label}
      <input
        type="file"
        accept="image/jpeg,image/png,image/webp"
        onChange={async (ev) => {
          const file = ev.currentTarget.files?.[0];
          if (!file) return;
          ev.currentTarget.value = "";
          try {
            if (file.size > 8 * 1024 * 1024) throw Error();
            const image = await createImageBitmap(file);
            const scale = Math.min(
              1,
              size / Math.max(image.width, image.height),
            );
            const layer = document.createElement("canvas");
            layer.width = Math.max(1, image.width * scale);
            layer.height = Math.max(1, image.height * scale);
            layer
              .getContext("2d")!
              .drawImage(image, 0, 0, layer.width, layer.height);
            image.close();
            let data=layer.toDataURL("image/jpeg",0.86);
            if(data.length>1200000)data=layer.toDataURL("image/jpeg",0.72);
            if(data.length>1200000)throw Error();
            choose(data);
          } catch {
            notify("Choose a JPEG, WebP or PNG up to 8 MB.");
          }
        }}
      />
    </label>
  );
}

export async function signOut() {
  try {
    await request("logout", "POST");
    forgetConversation();client.clear();
    await session();
  } catch (e) {notify((e as Error).message);}
}

export function Account() {
  const { data: me } = useData<Me>("me");
  const ref = useRef<HTMLDetailsElement>(null);
  const { pathname } = useLocation();
  useEffect(() => {
    if (ref.current) ref.current.open = false;
  }, [pathname]);
  return (
    <details
      ref={ref}
      className="account"
      onBlur={(ev) => {
        if (!ev.currentTarget.contains(ev.relatedTarget))
          ev.currentTarget.open = false;
      }}
      onKeyDown={(ev) => {
        if (ev.key === "Escape") ev.currentTarget.open = false;
      }}
    >
      <summary className="avatar" aria-label="Account menu">
        {me?.avatar ? <img src={me.avatar} alt="" /> : <UserRound />}
      </summary>
      <div className="popover stack">
        <strong>{me?.display_name || me?.username}</strong>
        <Link to="/profile">Profile</Link>
        {me?.role === "ADMIN" && <Link to="/admin">Admin panel</Link>}
        <Link to="/settings">Settings</Link>
        <button className="quickExit" onClick={signOut}><LogOut size={16}/> Log out</button>
      </div>
    </details>
  );
}

import {passwordHint,passwordIssue} from "./password";
export {passwordHint};

export function Readers() {
  const {data:capacity}=useData<{used:number;remaining:number;limit:number}>("admin/capacity",30000);
  const [user, setUser] = useState("");
  const [password, setPassword] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [created, setCreated] = useState("");
  const name = user.trim().toLowerCase();
  const valid = /^[a-z0-9][a-z0-9._-]{2,39}$/.test(name);
  const suggestion = name.replace(/ +/g, "_");
  const length = Array.from(password.trim()).length;
  const issue = !valid ? "Enter a valid username without spaces." : passwordIssue(password);
  return (
    <section className="stack">
      {capacity && <strong>{capacity.used} of {capacity.limit} accounts used · {capacity.remaining} available</strong>}
      <p>Readers have separate libraries and sign-ins. Administrators can review activity.</p>
      <form className="stack readerCreate" noValidate
        onChange={() => { setError(""); setCreated(""); }}
        onSubmit={async (ev) => {
          ev.preventDefault();
          if (busy) return;
          if (issue) { setError(issue); return; }
          setBusy(true);
          setError("");
          try {
            await request("admin/readers", "POST", {username: name, password});
            setCreated("Reader @" + name + " created.");
            setUser("");
            setPassword("");
            notify("Account created");
            await Promise.all(["admin/readers","admin/capacity"].map(key=>client.invalidateQueries({queryKey:[key]})));
          } catch (e) {
            setError(e instanceof TypeError
              ? "Connection interrupted. Refresh the reader list before trying again."
              : (e as Error).message);
          } finally { setBusy(false); }
        }}>
        <label>Username
          <input name="username" value={user} required disabled={busy}
            aria-invalid={!!user && !valid} aria-describedby="reader-name-help"
            onChange={e => setUser(e.target.value)} autoCapitalize="none" autoComplete="off" />
        </label>
        <small id="reader-name-help">
          Start with a letter or number. Use 3–40 English letters, numbers, dots, dashes or underscores. No spaces.
          {name.includes(" ") && /^[a-z0-9][a-z0-9._-]{2,39}$/.test(suggestion) &&
            <button type="button" disabled={busy} onClick={() => {setUser(suggestion); setError("");}}>Use {suggestion}</button>}
        </small>
        <PasswordField label="Initial password" name="password" value={password} required disabled={busy}
             autoComplete="new-password" aria-describedby="reader-pw-help"
            onChange={e => setPassword(e.target.value)}/>
        <small id="reader-pw-help" aria-live="polite">
          {passwordHint} {password && " · "+length+" characters"+(passwordIssue(password)?"":" ✓")}
        </small>
        {error && <p role="alert" className="notice">{error}</p>}
        {created && <p className="notice">{created}</p>}
        <Button disabled={busy}>{busy ? "Creating…" : "Create reader"}</Button>
      </form>
    </section>
  );
}
export function Profile({embedded=false}:{embedded?:boolean}) {
  const { data: me } = useData<Me>("me");
  const [photo, choose] = useState<string>();
  if (!me) return <div className="skeleton" />;
  const pic = photo ?? me.avatar;
  return (
    <div className="stack profile">
      {embedded?<h3>Profile &amp; password</h3>:<h1>Profile</h1>}
      <form
        className="stack panel"
        onSubmit={async (ev) => {
          ev.preventDefault();
          const form = ev.currentTarget;
          if (
            await save(
              "me",
              { ...Object.fromEntries(new FormData(form)), avatar: pic },
              "PUT",
              "Profile updated",
            )
          ) {
            for (const x of form.querySelectorAll<HTMLInputElement>(
              "input[type=password]",
            ))
              x.value = "";
          }
        }}
      >
        <div className="row wrap">
          <span className="avatar">
            {pic ? <img src={pic} alt="Profile" /> : <UserRound />}
          </span>
          <strong>@{me.username}</strong>
          <Badges role={me.role} badges={me.badges} />
          {pic && (
            <button type="button" onClick={() => choose("")}>
              Remove photo
            </button>
          )}
        </div>
        <Photo label="Profile picture" choose={choose} size={320} />
        <label>
          Display name
          <input
            name="displayName"
            maxLength={70}
            defaultValue={me.display_name || ""}
          />
        </label>
        <details>
          <summary>Change password</summary>
          <div className="stack">
            <PasswordField label="Current password" name="current"
                autoComplete="current-password"/>
            <PasswordField label="New password" name="password"
                minLength={8}
                placeholder="At least 8 characters"
                autoComplete="new-password"/>
            <small>{passwordHint}</small>
          </div>
        </details>
        <Button>Save profile</Button>
      </form>
      {embedded ? null : me.role === "ADMIN" ? (
        <section className="panel stack">
          <h2>Reader accounts</h2>
          <Link to="/admin">Manage readers and banned titles →</Link>
          <Readers />
        </section>
      ) : (
        <p>
          Admins can manage your account and review recent library changes,
          chapter activity and comments. {me.muted ? "Posting is paused." : ""}
        </p>
      )}
    </div>
  );
}

export function Finder({
  field,
}: {
  field: RefObject<HTMLInputElement | null>;
}) {
  const nav = useNavigate(),
    [open, toggle] = useState(false);
  const { data } = useData<Index>("labels");
  const scope = useRef<HTMLFormElement>(null);
  useEffect(() => {
    if (!open) return;
    const outside = (event: Event) => {
      if (event.target instanceof Node && !scope.current?.contains(event.target)) toggle(false);
    };
    document.addEventListener("pointerdown", outside, true);
    document.addEventListener("focusin", outside);
    return () => {
      document.removeEventListener("pointerdown", outside, true);
      document.removeEventListener("focusin", outside);
    };
  }, [open]);
  return (
    <form
      ref={scope}
      className="search"
      onKeyDown={(ev) => {
        if (ev.key === "Escape") toggle(false);
      }}
      onSubmit={(ev) => {
        ev.preventDefault();
        const query = new URLSearchParams();
        const term = field.current!.value.trim();
        if (term) query.set(open ? "name" : "q", term);
        for (const [k, v] of new FormData(ev.currentTarget))
          if (v) query.set(k, String(v));
        if (query.has("minPublished") || query.has("maxPublished")) {
          if (query.has("minPublished") && query.has("maxPublished") &&
              Number(query.get("minPublished")) > Number(query.get("maxPublished"))) {
            notify("Choose a minimum chapter count that’s no higher than the maximum.");
            return;
          }
          query.set("sort", publishedOrder);
        }
        nav("/library?" + query);
        ev.currentTarget.reset();
        toggle(false);
      }}
    >
      <button aria-label="Run search">
        <Search />
      </button>
      <input
        ref={field}
        placeholder={open ? "Title or alternate name…" : "Search your library…"}
        aria-label="Search library"
      />
      <kbd>Ctrl K</kbd>
      <button
        type="button"
        aria-label="Search filters"
        aria-expanded={open}
        onClick={() => toggle(!open)}
      >
        <SlidersHorizontal />
      </button>
      {open && (
        <div className="popover stack">
          <h3>Filter by genre, tag and chapters</h3>
          {(["genres", "tags"] as const).map((k) => (
            <label key={k}>
              {k === "genres" ? "Genre" : "Tag"}
              <select name={k}>
                <option value="">All {k}</option>
                {data?.[k].map((t) => (
                  <option key={t.name} value={t.name}>
                    {t.name} ({t.count})
                  </option>
                ))}
              </select>
            </label>
          ))}
          <Published />
          <div className="row between">
            <button type="reset" onClick={() => toggle(false)}>
              Clear
            </button>
            <Button>Search</Button>
          </div>
        </div>
      )}
    </form>
  );
}
