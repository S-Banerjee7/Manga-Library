import { useEffect, useState } from "react";
import { Send } from "lucide-react";
import { useData, request, notify } from "./api";
import { Button } from "./components/ui/button";

type Status = { state: string; linked: boolean; bot: string };
type Link = { url: string; code: string };

export function Telegram() {
  const [pair, setPair] = useState<Link>();
  const [busy, setBusy] = useState(false);
  const { data, refetch, isError } = useData<Status>("telegram", pair ? 5000 : undefined);

  useEffect(() => {
    if (!pair) return;
    if (data?.linked) {
      setPair(undefined);
      return;
    }
    const timer = window.setTimeout(() => setPair(undefined), 300000);
    return () => window.clearTimeout(timer);
  }, [pair, data?.linked]);

  async function change(disconnect: boolean) {
    setBusy(true);
    try {
      if (disconnect) {
        await request("telegram/link", "DELETE");
        setPair(undefined);
      } else {
        setPair(await request<Link>("telegram/link", "POST", {}));
      }
      await refetch();
    } catch (error) {
      notify((error as Error).message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="stack small" aria-label="Telegram">
      <h2>Telegram</h2>
      {isError ? <button onClick={() => refetch()}>Retry Telegram status</button>
        : !data ? <p>Checking connection…</p> : <>
          {data.state !== "ready" && <p role="status">
            {data.state === "disabled" ? "The administrator can enable Telegram in the server settings."
              : data.state === "invalid_token" ? "Check the Telegram bot token in the server settings."
              : data.state === "invalid_url" ? "Configure the public HTTPS address on the server."
              : "Connecting to Telegram. Check again in a moment."}
          </p>}
          {data.linked ? <>
            <p>Connected {data.bot && "to @"+data.bot}. Try <code>/recent</code> or <code>/progress</code> followed by a title.</p>
            <div className="row wrap">
              {data.bot && <a href={"https://t.me/"+data.bot} target="_blank" rel="noreferrer">Open Telegram ↗</a>}
              <Button variant="outline" disabled={busy} onClick={() => change(true)}>Disconnect Telegram</Button>
            </div>
          </> : data.state === "ready" && <>
            <p>Link your private chat with @{data.bot} to view progress, change chapters, and manage library titles. Telegram receives the commands and replies.</p>
            {pair ? <>
              <p>Open the link and tap Start within five minutes. Keep this link private.</p>
              <div className="row wrap">
                <a href={pair.url} target="_blank" rel="noreferrer">Open Telegram ↗</a>
                <button onClick={() => refetch()}>Check connection</button>
                <button disabled={busy} onClick={() => change(true)}>Cancel link</button>
              </div>
              <details>
                <summary>Link on another device</summary>
                <p>Send this command privately to @{data.bot}.</p>
                <code style={{overflowWrap:"anywhere"}}>/link {pair.code}</code>
              </details>
            </> : <div><Button variant="outline" disabled={busy} onClick={() => change(false)}>
              <Send /> Connect Telegram
            </Button></div>}
          </>}
        </>}
    </section>
  );
}
