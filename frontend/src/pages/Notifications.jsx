import { useState } from "react";
import { useNavigate, useOutletContext } from "react-router-dom";
import Icon from "../components/Icon.jsx";
import { Chips, Empty, ErrorBox, Loading, PageHead } from "../components/ui.jsx";
import { Pager, usePager } from "../components/Pager.jsx";
import { useApi } from "../hooks.js";
import { api } from "../api.js";
import { fmtTime } from "../constants.js";

export default function Notifications() {
  const navigate = useNavigate();
  const { refreshUnread } = useOutletContext();
  const { data, error, loading, reload } = useApi("/notifications", { interval: 20000 });
  const [tab, setTab] = useState("all");
  const [q, setQ] = useState("");

  const all = data || [];
  const unread = all.filter((n) => !n.read).length;
  const list = all.filter((n) => (tab === "all" || !n.read)
    && (!q.trim() || `${n.title} ${n.text}`.toLowerCase().includes(q.trim().toLowerCase())));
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

  const readAll = async () => {
    await api("/notifications/read-all", { method: "POST" });
    reload();
    refreshUnread();
  };

  return (
    <>
      <PageHead title="Notifications" sub="Your updates and important campus notices, all in one place."
                action={unread > 0 && <button className="btn sec" onClick={readAll}><Icon name="check" />Mark all as read</button>} />
      <ErrorBox error={error} />
      <div className="card">
        <h3>Your updates</h3>
        <p className="cs">{unread} unread · {all.length} total</p>
        <Chips options={{ all: `All (${all.length})`, unread: `Unread (${unread})` }} value={tab} onChange={setTab} />
        <input className="search" placeholder="Search notifications…" value={q} onChange={(e) => setQ(e.target.value)}
               aria-label="Search notifications" />
        {list.length ? (
          <div className="nlist">
            {pager.items.map((n) => (
              <button key={n.id} className={`nrow ${n.read ? "" : "unread"}`} onClick={() => open(n)}>
                <span className="ico"><Icon name={n.requestId ? "wrench" : "bell"} /></span>
                <span>
                  <b>{n.title}</b>
                  <span className="tx">{n.text}</span>
                  <span className="mt" style={{ display: "block" }}>{fmtTime(n.createdAt)}</span>
                </span>
                {!n.read && <span className="dot" aria-label="Unread" />}
              </button>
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
