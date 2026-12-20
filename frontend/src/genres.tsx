import { useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import {
  Pencil,
  X,
  Plus,
  RotateCcw,
  Tag,
  BookOpen,
  Check,
  ArrowUpRight,
  Search,
} from "lucide-react";
import { type Entry, type Page, save, useData, notify } from "./api";
import { Button } from "./components/ui/button";

type Kind = "genres" | "tags";
type Term = { name: string; count: number };
export type Index = Record<Kind, Term[]>;
const single = (kind: Kind) => (kind === "genres" ? "genre" : "tag");
const split = (value?: string | null) =>
  (value ?? "")
    .split(",")
    .map((x) => x.trim())
    .filter(Boolean);
const link = (kind: Kind, s: string) =>
  "/library?" + new URLSearchParams({ [kind]: s });
function Editor({
  e,
  kind,
  options,
}: {
  e: Entry;
  kind: Kind;
  options: Term[];
}) {
  const values = split(e[kind]),
    custom = (kind === "genres" ? e.genre_override : e.tag_override) != null;
  const [expanded, showAll] = useState(false);
  const [editing, edit] = useState(false),
    [draft, set] = useState<string[]>([]),
    [name, input] = useState(""),
    [revision, base] = useState(e.revision);
  const field = useRef<HTMLInputElement>(null);
  const title = kind === "genres" ? "Genres" : "Tags";
  const begin = () => {
    set(values);
    input("");
    base(e.revision);
    edit(true);
  };
  const add = () => {
    if (kind === "genres" && split(name).length > 1) {
      notify("Choose one genre. Add other terms as tags.");
      return null;
    }
    const next = kind === "genres" && name.trim() ? [] : [...draft];
    for (const label of split(name)) {
      if (label.length > 150) {
        notify("Use up to 150 characters per label");
        return null;
      }
      if (!next.some((v) => v.toLowerCase() === label.toLowerCase()))
        next.push(label);
    }
    set(next);
    input("");
    return next;
  };
  const apply = async (reset = false) => {
    const final = reset ? [] : add();
    if (
      final &&
      (await save(
        "library/" + e.id + "/labels",
        {
          kind,
          values: final,
          revision: editing ? revision : e.revision,
          reset,
        },
        "PUT",
        title + " updated",
      ))
    )
      edit(false);
  };
  return (
    <div className="stack small term-editor">
      <div className="row between">
        <div className="row">
          <h3>{title}</h3>
          <small>
            {custom ? "Personal" : e.manga ? "Catalogue" : "Unassigned"}
          </small>
        </div>
        {!editing && (
          <button type="button" onClick={begin}>
            <Pencil /> Edit {kind}
          </button>
        )}
      </div>
      <div className="chips">
        {(editing ? draft : expanded ? values : values.slice(0, 12)).map(
          (t, i) =>
            editing ? (
              <span key={t} className="chip">
                <button
                  title={"Rename " + t}
                  onClick={() => {
                    const next = add();
                    if (next) {
                      set(next.filter((_, j) => i !== j));
                      input(t);
                      field.current?.focus();
                      requestAnimationFrame(() => field.current?.select());
                    }
                  }}
                >
                  {t}
                </button>
                <button
                  type="button"
                  aria-label={"Remove " + t}
                  onClick={() => set(draft.filter((_, j) => j !== i))}
                >
                  <X />
                </button>
              </span>
            ) : (
              <Link className="chip" key={t} to={link(kind, t)}>
                {t}
              </Link>
            ),
        )}
        {!editing && values.length > 12 && (
          <button className="chip" onClick={() => showAll(!expanded)}>
            {expanded ? "Show fewer" : "+" + (values.length - 12) + " more"}
          </button>
        )}
        {!(editing ? draft : values).length && <p>No {kind} assigned.</p>}
      </div>
      {editing ? (
        <form
          className="stack small"
          onSubmit={(ev) => {
            ev.preventDefault();
            add();
          }}
        >
          <div className="row">
            <input
              ref={field}
              maxLength={500}
              className="grow"
              value={name}
              onChange={(ev) => input(ev.target.value)}
              list={kind + "-suggestions"}
              aria-label={"New " + single(kind)}
              placeholder={
                kind === "genres"
                  ? "Choose one genre"
                  : "Enter a tag or paste a comma-separated list"
              }
            />
            <datalist id={kind + "-suggestions"}>
              {options.map((t) => (
                <option key={t.name} value={t.name} />
              ))}
            </datalist>
            <Button type="submit" variant="outline">
              <Plus /> Add
            </Button>
          </div>
          <p>
            Select a label, edit its name and press Add. Your list will stay in
            place when the catalogue refreshes.
          </p>
          <div className="row wrap">
            <Button type="button" onClick={() => apply()}>
              Save {kind}
            </Button>
            <button type="button" onClick={() => edit(false)}>
              Cancel
            </button>
          </div>
        </form>
      ) : (
        custom && (
          <button
            className="self-start"
            onClick={() => {
              if (
                confirm(
                  "Replace your " + kind + " with the ones from the original listing?",
                )
              )
                apply(true);
            }}
          >
            <RotateCcw /> Reset {kind} to source
          </button>
        )
      )}
    </div>
  );
}
export function LabelEditor({ e }: { e: Entry }) {
  const { data } = useData<Index>("labels");
  return (
    <section className="panel stack">
      <div className="row between">
        <h2>Genres & tags</h2>
        <Link to="/genres">
          Browse all <ArrowUpRight />
        </Link>
      </div>
      {(["genres", "tags"] as Kind[]).map((kind) => (
        <Editor key={kind} e={e} kind={kind} options={data?.[kind] || []} />
      ))}
    </section>
  );
}
function ChooseTitle({ close }: { close: () => void }) {
  const [text, set] = useState(""),
    [query, search] = useState("");
  const dialog = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    dialog.current?.showModal();
  }, []);
  useEffect(() => {
    const t = setTimeout(() => search(text), 300);
    return () => clearTimeout(t);
  }, [text]);
  const { data } = useData<Page>(
    "library?size=8&q=" + encodeURIComponent(query),
  );
  return (
    <dialog ref={dialog} onCancel={close}>
      <div className="stack">
        <div className="row between">
          <h2>Choose a title</h2>
          <button aria-label="Close" onClick={close}>
            <X />
          </button>
        </div>
        <p>Open a title to add or change its genres and tags.</p>
        <input
          autoFocus
          placeholder="Search your library"
          value={text}
          onChange={(e) => set(e.target.value)}
        />
        {data?.rows.map((e) => (
          <Link to={"/title/" + e.id + "?labels=1"} key={e.id}>
            <BookOpen />
            {e.title}
          </Link>
        ))}
        {data && !data.total && <p>No matching titles.</p>}
      </div>
    </dialog>
  );
}
export function Genres() {
  const { data, isError } = useData<Index>("labels", 15000);
  const [kind, choose] = useState<Kind>("genres"),
    [query, search] = useState(""),
    [limit, more] = useState(48),
    [picker, open] = useState(false);
  const [target, select] = useState<Term | null>(null),
    [name, input] = useState(""),
    [alpha, sort] = useState(false);
  const all = data?.[kind] || [];
  const peak = all[0]?.count || 1;
  const terms = all.filter((x) =>
    x.name.toLowerCase().includes(query.toLowerCase().trim()),
  );
  if (alpha) terms.sort((a, b) => a.name.localeCompare(b.name));
  const submit = async (remove: boolean) => {
    if (!target) return;
    if (
      !confirm(
        (remove
          ? "Remove “" + target.name + "”"
          : "Rename “" + target.name + "” to “" + name.trim() + "”") +
          " on " +
          target.count +
          " titles? This creates personal " +
          kind +
          " for those titles.",
      )
    )
      return;
    if (
      await save(
        "labels",
        {
          kind,
          from: target.name,
          to: remove ? null : name.trim(),
          count: target.count,
        },
        "PUT",
        "Library labels updated",
      )
    )
      select(null);
  };
  return (
    <div className="stack topicIndex">
      <div className="row between wrap panel topicHead">
        <div>
          <h2>{terms.length} {kind}</h2>
          <p>Open a label to browse its titles. Your labels shape For You.</p>
        </div>
        <Button onClick={() => open(true)}>
          <Plus /> Add to title
        </Button>
      </div>
      <div className="row between wrap">
        <div className="labeltabs">
          {(["genres", "tags"] as Kind[]).map((k) => (
            <button
              key={k}
              aria-pressed={kind === k}
              onClick={() => {
                choose(k);
                search("");
                more(48);
                select(null);
              }}
            >
              {k === "genres" ? "Genres" : "Tags"}{" "}
              <small>{data?.[k].length ?? "…"}</small>
            </button>
          ))}
        </div>
        <label className="search labelsearch">
          <Search />
          <input
            aria-label={"Search " + kind}
            placeholder={"Search " + kind}
            value={query}
            onChange={(e) => {
              search(e.target.value);
              more(48);
            }}
          />
        </label>
        <select
          aria-label="Sort labels"
          value={alpha ? "az" : "count"}
          onChange={(ev) => sort(ev.target.value === "az")}
        >
          <option value="count">Most titles</option>
          <option value="az">A–Z</option>
        </select>
      </div>
      {target && (
        <div className="panel stack small">
          <div className="row between">
            <h3>
              Edit {target.name} across {target.count} titles
            </h3>
            <button onClick={() => select(null)} aria-label="Close editor">
              <X />
            </button>
          </div>
          <div className="row wrap">
            <input
              value={name}
              aria-label="New name"
              maxLength={150}
              onChange={(ev) => input(ev.target.value)}
            />
            <Button
              disabled={!name.trim() || name === target.name}
              onClick={() => submit(false)}
            >
              <Check /> Rename
            </Button>
            <button className="danger" onClick={() => submit(true)}>
              Remove from all
            </button>
          </div>
        </div>
      )}
      {isError ? (
        <p>Could not load the library labels.</p>
      ) : !data ? (
        <div className="skeleton" />
      ) : !terms.length ? (
        <div className="empty">
          <Tag />
          {query
            ? "No matching " + kind + "."
            : "No " + kind + " yet. Match a title or add a label yourself."}
        </div>
      ) : (
        <div className="labelgrid">
          {terms.slice(0, limit).map((t) => (
            <div className="term" key={t.name}>
              <Link to={link(kind, t.name)}>
                <span>{t.name}</span>
                <small>
                  {t.count} {t.count === 1 ? "title" : "titles"}
                </small>
                <i
                  style={{ width: Math.max(1, (100 * t.count) / peak) + "%" }}
                />
              </Link>
              <button
                title={"Edit " + t.name}
                aria-label={"Edit " + t.name}
                onClick={() => {
                  select(t);
                  input(t.name);
                  window.scrollTo(0, 0);
                }}
              >
                <Pencil />
              </button>
            </div>
          ))}
        </div>
      )}
      {terms.length > limit && (
        <Button variant="outline" onClick={() => more(limit + 48)}>
          Show more ({terms.length - limit} remaining)
        </Button>
      )}
      {picker && <ChooseTitle close={() => open(false)} />}
    </div>
  );
}
