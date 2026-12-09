import { Empty, ErrorBox, Loading, PageHead, Stat } from "../../components/ui.jsx";
import { Pager, usePager } from "../../components/Pager.jsx";
import { useState } from "react";
import ClearBar from "../../components/ClearBar.jsx";
import { useApi } from "../../hooks.js";
import { useToast } from "../../toast.jsx";
import { api } from "../../api.js";
import { ROLE, fmtTime } from "../../constants.js";

/** Where a refused message was written. */
export const CHANNEL = { CHAT: "Dorm chat", DIRECT: "Private chat", COMMENT: "Request comment" };

const DAY = 24 * 60 * 60 * 1000;

/** The reason as stored ("word filter", "AI: insult") written for people. */
export const reasonLabel = (reason) =>
  reason === "word filter" ? "Word filter" : reason.startsWith("AI: ") ? `AI check · ${reason.slice(4)}` : reason;

/** Messages the chats refused (obscene or offensive language), so the office can talk to repeat offenders. */
export default function Moderation() {
  const toast = useToast();
  const { data, error, loading, reload } = useApi("/admin/moderation", { interval: 30000 });
  const [selected, setSelected] = useState(new Set());
  const [busy, setBusy] = useState(false);
  const all = data || [];
  const pager = usePager(all);
  if (loading) return <Loading />;

  const toggle = (id) => { const next = new Set(selected); next.has(id) ? next.delete(id) : next.add(id); setSelected(next); };
  const pageIds = pager.items.map((e) => e.id);
  const allOnPage = pageIds.length > 0 && pageIds.every((id) => selected.has(id));
  const togglePage = () => {
    const next = new Set(selected);
    pageIds.forEach((id) => (allOnPage ? next.delete(id) : next.add(id)));
    setSelected(next);
  };
  const remove = async (body) => {
    setBusy(true);
    try {
      const res = await api("/admin/moderation/delete", { method: "POST", body });
      toast(`${res.count} deleted`);
      setSelected(new Set());
      reload();
    } catch (e) {
      toast(e.message);
    } finally {
      setBusy(false);
    }
  };

  const lastDay = all.filter((e) => Date.now() - new Date(e.createdAt).getTime() < DAY).length;
  const perUser = new Map();
  all.forEach((e) => perUser.set(e.userId, (perUser.get(e.userId) || 0) + 1));
  const repeat = [...perUser.values()].filter((n) => n >= 3).length;

  return (
    <>
      <PageHead title="Chat moderation"
                sub="Messages that were not sent because they contain obscene or offensive language." />
      <ErrorBox error={error} />
      <div className="stack">
        <div className="grid3">
          <Stat label="Refused messages" value={all.length} note="Latest 100 shown" />
          <Stat label="Last 24 hours" value={lastDay} note="New refusals" />
          <Stat label="Repeat offenders" value={repeat} note="3 or more refused messages" />
        </div>
        <div className="card">
          <h3>Refused messages</h3>
          <p className="cs">The author sees a warning and the message is not saved or sent. Nobody else ever sees it.</p>
          {all.length ? (
            <>
            <ClearBar selected={selected} busy={busy} noun="log entries" where="the moderation log"
                      onSelectedClear={() => setSelected(new Set())}
                      onDeleteSelected={() => remove({ ids: [...selected] })} onDeleteAll={() => remove({ all: true })} />
            <div className="scroll">
              <table className="tbl">
                <thead><tr><th><input type="checkbox" aria-label="Select all on this page" checked={allOnPage} onChange={togglePage} /></th><th>WHEN</th><th>AUTHOR</th><th>WHERE</th><th>MESSAGE</th><th>CAUGHT BY</th></tr></thead>
                <tbody>
                  {pager.items.map((e) => (
                    <tr key={e.id}>
                      <td data-label="Select"><input type="checkbox" aria-label={`Select message by ${e.userName}`} checked={selected.has(e.id)} onChange={() => toggle(e.id)} /></td>
                      <td data-label="When">{fmtTime(e.createdAt)}</td>
                      <td className="main" data-label="Author">
                        <div className="t1">{e.userName}</div>
                        <div className="t2">{ROLE[e.userRole]}{e.userRoom ? ` · Room ${e.userRoom}` : ""}</div>
                      </td>
                      <td data-label="Where">{CHANNEL[e.channel] || e.channel}</td>
                      <td data-label="Message" style={{ overflowWrap: "anywhere" }}>{e.text}</td>
                      <td data-label="Caught by">{reasonLabel(e.reason)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            </>
          ) : <Empty title="No refused messages">Everyone has kept to the chat rules so far.</Empty>}
          <Pager pager={pager} noun="messages" />
        </div>
      </div>
    </>
  );
}
