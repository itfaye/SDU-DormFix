import { useState } from "react";
import { useNavigate, useOutletContext } from "react-router-dom";
import Icon from "../components/Icon.jsx";
import { Chips, Empty, ErrorBox, Loading, PageHead } from "../components/ui.jsx";
import { Pager, usePager } from "../components/Pager.jsx";
import { useApi } from "../hooks.js";
import ClearBar from "../components/ClearBar.jsx";
import { api } from "../api.js";
import { useToast } from "../toast.jsx";
import { fmtTime } from "../constants.js";

export default function Notifications() {
  const navigate = useNavigate();
  const { refreshUnread } = useOutletContext();
  const { data, error, loading, reload } = useApi("/notifications", { interval: 20000 });
  const [tab, setTab] = useState("all");
  const [q, setQ] = useState("");
  const notices = useApi("/notices");
  const toast = useToast();
  const [manage, setManage] = useState(false);
  const [selected, setSelected] = useState(new Set());
  const [busy, setBusy] = useState(false);

  const all = data || [];
  const unread = all.filter((n) => !n.read).length;
  const isNotice = (n) => n.title.startsWith("Campus notice");
  // campus notices first (they are the important ones), then updates about requests; newest first inside each group
  const list = all.filter((n) => (tab === "all" || !n.read)
    && (!q.trim() || `${n.title} ${n.text}`.toLowerCase().includes(q.trim().toLowerCase())))
    .sort((a, b) => Number(isNotice(b)) - Number(isNotice(a)));
  const pager = usePager(list, `${tab}|${q}`);
  if (loading) return <Loading />;

  const open = async (n) => {
    if (!n.read) {
      await api(`/notifications/${n.id}/read`, { method: "POST" }).catch(() => {});
      refreshUnread();
    }
    if (n.requestId) navigate(`/requests/${n.requestId}`);
    else reload();
  };

  const toggle = (id) => { const next = new Set(selected); next.has(id) ? next.delete(id) : next.add(id); setSelected(next); };

  const remove = async (body) => {
    setBusy(true);
    try {
      const res = await api("/notifications/delete", { method: "POST", body });
      toast(res.count === 1 ? "Notification deleted" : `${res.count} notifications deleted`);
      setSelected(new Set());
      reload();
      refreshUnread();
    } catch (e) {
      toast(e.message);
    } finally {
      setBusy(false);
    }
  };

  const readAll = async () => {
    await api("/notifications/read-all", { method: "POST" });
    reload();
    refreshUnread();
  };

  return (
    <>
      <PageHead title="Notifications" sub="Your updates and important campus notices, all in one place."
                action={(
                  <span style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
                    {unread > 0 && <button className="btn sec" onClick={readAll}><Icon name="check" />Mark all as read</button>}
                    {all.length > 0 && (
                      <button className="btn sec" aria-pressed={manage} onClick={() => { setManage(!manage); setSelected(new Set()); }}>
                        {manage ? "Done" : "Clean up"}
                      </button>
                    )}
                  </span>
                )} />
      <ErrorBox error={error} />
      <div className="card" style={{ marginBottom: 16 }}>
        <h3>Campus notices</h3>
        <p className="cs">Announcements from the dormitory office (maintenance, outages, news). They stay here after you close them on the dashboard.</p>
        {(notices.data || []).length ? (
          <div className="nlist">
            {notices.data.map((n) => (
              <div key={n.id} className="nrow">
                <span className="ico"><Icon name="bell" /></span>
                <span>
                  <b>{n.title}</b>
                  {n.body && <span className="tx">{n.body}</span>}
                  <span className="mt" style={{ display: "block" }}>{fmtTime(n.createdAt)}</span>
                </span>
              </div>
            ))}
          </div>
        ) : <p className="cs">No notices yet.</p>}
      </div>

      <div className="card">
        <h3>Updates about your requests</h3>
        <p className="cs">{unread} unread · {all.length} total</p>
        <Chips options={{ all: `All (${all.length})`, unread: `Unread (${unread})` }} value={tab} onChange={setTab} />
        <input className="search" placeholder="Search notifications…" value={q} onChange={(e) => setQ(e.target.value)}
               aria-label="Search notifications" />
        {manage && (
          <ClearBar selected={selected} busy={busy} noun="notifications" where="your notifications"
                    onSelectedClear={() => setSelected(new Set())}
                    onDeleteSelected={() => remove({ ids: [...selected] })} onDeleteAll={() => remove({ all: true })} />
        )}
        {list.length ? (
          <div className="nlist">
            {pager.items.map((n) => (
              <div key={n.id} className={`nrow ${n.read ? "" : "unread"} ${isNotice(n) ? "notice" : ""}`}>
                {manage && (
                  <label className="pick"><input type="checkbox" aria-label={`Select ${n.title}`} checked={selected.has(n.id)} onChange={() => toggle(n.id)} /></label>
                )}
                <button type="button" className="nmain" onClick={() => open(n)}>
                  <span className="ico"><Icon name={n.requestId ? "wrench" : "bell"} /></span>
                  <span>
                    <b>{n.title}</b>
                    <span className="tx">{n.text}</span>
                    <span className="mt" style={{ display: "block" }}>{fmtTime(n.createdAt)}</span>
                  </span>
                  {!n.read && <span className="dot" aria-label="Unread" />}
                </button>
                <button type="button" className="ndel" aria-label={`Delete notification: ${n.title}`} title="Delete" disabled={busy}
                        onClick={() => remove({ ids: [n.id] })}>×</button>
              </div>
            ))}
          </div>
        ) : (
          <Empty title={tab === "unread" ? "You're all caught up" : "No notifications yet"}>
            Updates about your requests will appear here.
          </Empty>
        )}
        <Pager pager={pager} noun="notifications" />
      </div>

    </>
  );
}
