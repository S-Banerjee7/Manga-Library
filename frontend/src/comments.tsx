import {Jump} from "./BrowseControls";
import {stampAt} from "./clock";
import { Badges } from "./badges";
import { useSearchParams } from "react-router-dom";
import { useEffect, useState } from "react";
import { MessageCircle, Reply, Send } from "lucide-react";
import { type Entry, save, useData, useUI } from "./api";
import { Button } from "./components/ui/button";

type Comment = {
  id: number;
  parent?: number;
  reply_to?: number;
  body: string;
  spoiler: boolean;
  mine: boolean;
  removed: boolean;
  name: string;
  author_role: string;
  badges: string;
  created: string;
  edited?: string;
};
type Result = { page:number; rows: Comment[]; threads: number; admin: boolean };
export function Conversation(){
  const [params]=useSearchParams();
  const series=Number(params.get("series")), entry=Number(params.get("entry")), focus=Number(params.get("reply"));
  if(!focus || (!series && !entry))return <p>This conversation is unavailable.</p>;
  return <Comments key={focus} series={series} entry={{id:entry}} focus={focus}/>;
}
export function Comments({ series, entry, focus }: { series: number; entry?: Pick<Entry,"id">; focus?:number }) {
  const muted = !!useData<{ muted: boolean }>("me").data?.muted;
  const [selected, go] = useState<number|undefined>(undefined),
    [edit, editing] = useState<Comment>(),
    [reply, replyTo] = useState<Comment>(),
    [body, write] = useState(""),
    [spoiler, hide] = useState(false);
  const path = "comments/" + series,
    query = series ? "" : "entry=" + entry?.id + "&";
  const { data, isError, refetch } = useData<Result>(
    path + "?" + query + (focus && selected===undefined ? "focus="+focus : "page="+(selected??0)),
    30000,
  );
  const page=selected??data?.page??0;
  useEffect(()=>{
    if(focus && selected===undefined && data)document.getElementById("reply-"+focus)?.scrollIntoView({block:"center"});
  },[focus,selected,!!data]);
  const busy = useUI((s) => s.saving);
  const clear = () => {
    write("");
    hide(false);
    editing(undefined);
    replyTo(undefined);
  };
  const item = (c: Comment) => {
    const stamp = stampAt(c.created);
    return (
      <article tabIndex={-1} id={"reply-"+c.id} style={c.id===focus?{outline:"2px solid var(--accent)",outlineOffset:3}:undefined} key={c.id} className={"comment" + (c.parent ? " response" : "")}>
        {c.removed ? (
          <small>Comment removed</small>
        ) : (
          <>
            <div className="row wrap">
              <strong>{c.name}</strong>
              {c.reply_to && <button type="button" className="link" onClick={()=>{
                const target=document.getElementById("reply-"+c.reply_to);
                target?.focus({preventScroll:true});
                target?.scrollIntoView({block:"center"});
              }}>↳ In reply to {data?.rows.find(row=>row.id===c.reply_to)?.name || "removed comment"}</button>}
              <Badges role={c.author_role} badges={c.badges} />
              <small>
                {stamp}
                {c.edited && " · Edited"}
              </small>
            </div>
            {c.spoiler ? (
              <details>
                <summary>Show spoiler</summary>
                <p>{c.body}</p>
              </details>
            ) : (
              <p>{c.body}</p>
            )}
            <div className="row wrap">
              {!c.mine && c.author_role==="READER" && <button onClick={()=>confirm("Report this comment for review?")&&save("flags/"+c.id,{},"POST","Reported for review")}>Report</button>}
              {!muted && (
                <button
                  onClick={() => {
                    editing(undefined);
                    replyTo(c);
                    if (edit) write("");
                    document.getElementById("commentBody")?.focus();
                  }}
                >
                  <Reply size={14} />
                  Reply
                </button>
              )}
              {!muted && !!c.mine && (
                <button
                  onClick={() => {
                    replyTo(undefined);
                    editing(c);
                    write(c.body);
                    hide(!!c.spoiler);
                    document.getElementById("commentBody")?.focus();
                  }}
                >
                  Edit comment
                </button>
              )}
              {(!!c.mine || data?.admin) && (
                <button
                  className="danger"
                  onClick={async () => {
                    if (
                      confirm("Remove this comment for everyone?") &&
                      (await save(
                        path + "/" + c.id + "?" + query,
                        undefined,
                        "DELETE",
                        "Comment removed",
                      ))
                    )
                      clear();
                  }}
                >
                  Delete comment
                </button>
              )}
            </div>
          </>
        )}
      </article>
    );
  };
  return (
    <section id="discussion" className="panel stack discussion">
      <div className="row between wrap">
        <h2 className="row">
          <MessageCircle />
          Comments
        </h2>
        <button onClick={() => refetch()}>Refresh posts</button>
      </div>
      {focus && isError && <p>This conversation may have moved or been removed.</p>}
      <small>
        Shared with signed-in readers under your display name or reader number.{" "}
        {series === 0
          ? "These comments belong to the title and format you saved. If you choose a different edition, you’ll see its comments instead."
          : "Each edition has its own comments."}
      </small>
      {muted ? (
        <p>Commenting has been paused by an admin.</p>
      ) : (
        <form
          className="stack small"
          onSubmit={async (ev) => {
            ev.preventDefault();
            if (!body.trim()) return;
            if (
              await save(
                path + (edit ? "/" + edit.id : "") + "?" + query,
                { body, spoiler, parent: reply?.id },
                edit ? "PUT" : "POST",
                edit ? "Comment updated" : "Posted",
              )
            ) {
              if (!edit && !reply) go(0);
              clear();
            }
          }}
        >
          {(reply || edit) && (
            <div className="row between">
              <strong>
                {reply ? "Reply to " + reply.name : "Editing comment"}
              </strong>
              <button type="button" onClick={clear}>
                Cancel
              </button>
            </div>
          )}
          <textarea
            aria-label="Comment"
            id="commentBody"
            maxLength={2000}
            value={body}
            onChange={(ev) => write(ev.target.value)}
            rows={3}
            placeholder="Share a thought about this title…"
            required
          />
          <div className="row between wrap">
            <label className="row">
              <input
                type="checkbox"
                checked={spoiler}
                onChange={(e) => hide(e.target.checked)}
              />
              Spoiler
            </label>
            <Button disabled={busy || !body.trim()}>
              <Send size={15} />
              {edit ? "Save comment" : reply ? "Post reply" : "Post comment"}
            </Button>
          </div>
        </form>
      )}
      {isError ? (
        <p>Could not load comments. Try refreshing.</p>
      ) : !data ? (
        <div className="skeleton" />
      ) : !data.rows.length ? (
        <p>No comments yet.</p>
      ) : (
        data.rows.map(item)
      )}
      {!!data && data.threads > 20 && (
        <div className="row between">
          <button disabled={!page} onClick={() => go(page - 1)}>
            Newer
          </button>
          <Jump page={page+1} pages={Math.ceil(data.threads/20)} go={n=>go(n-1)} scroll={false}/>
          <button
            disabled={(page + 1) * 20 >= data.threads}
            onClick={() => go(page + 1)}
          >
            Older
          </button>
        </div>
      )}
    </section>
  );
}
