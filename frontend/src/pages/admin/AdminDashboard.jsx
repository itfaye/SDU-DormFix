import { useState } from "react";
import { useNavigate } from "react-router-dom";
import Icon from "../../components/Icon.jsx";
import { Bars, ErrorBox, Loading, MiniCard, PageHead, Stat, StatusDonut } from "../../components/ui.jsx";
import { useApi } from "../../hooks.js";
import { useToast } from "../../toast.jsx";
import { api } from "../../api.js";
import { CATEGORIES, fmtRating } from "../../constants.js";

export default function AdminDashboard() {
  const navigate = useNavigate();
  const toast = useToast();
  const requests = useApi("/requests", { interval: 30000 });
  const stats = useApi("/admin/stats?days=30", { interval: 60000 });
  const [notice, setNotice] = useState({ title: "", body: "" });

  if (requests.loading || stats.loading) return <Loading />;
  const all = requests.data || [];
  const s = stats.data;
  const count = (st) => all.filter((r) => r.status === st).length;
  const unassigned = all.filter((r) => r.status === "NEW");
  const urgent = unassigned.find((r) => r.priority === "URGENT");
  const rated = all.filter((r) => r.rating);
  const avg = rated.length ? rated.reduce((x, r) => x + r.rating, 0) / rated.length : null;
  const byStatus = Object.fromEntries(["NEW", "ASSIGNED", "IN_PROGRESS", "COMPLETED", "CONFIRMED"].map((st) => [st, count(st)]));
  const catRows = Object.keys(CATEGORIES)
    .map((c) => ({ label: CATEGORIES[c].name, value: all.filter((r) => r.category === c).length }))
    .sort((a, b) => b.value - a.value);

  const publish = async () => {
    if (!notice.title.trim()) return toast("Add a title for the notice");
    try {
      await api("/notices", { method: "POST", body: notice });
      setNotice({ title: "", body: "" });
      toast("Notice published and sent to all students");
    } catch (e) {
      toast(e.message);
    }
  };

  return (
    <>
      <PageHead title="Dashboard" sub="Campus maintenance overview"
                action={<button className="btn" onClick={() => navigate("/requests")}><Icon name="arrow" />View all requests</button>} />
      <ErrorBox error={requests.error || stats.error} />
      <div className="stack">
        <div className="grid4">
          <Stat label="Total requests" value={all.length} note="All dorms" />
          <Stat label="Active requests" value={count("NEW") + count("ASSIGNED") + count("IN_PROGRESS")}
                note={`${count("NEW")} new · ${count("ASSIGNED")} assigned · ${count("IN_PROGRESS")} in progress`} />
          <Stat label="Awaiting assignment" value={unassigned.length} note="New reports need a worker" />
          <Stat label="Satisfaction" value={fmtRating(avg)} note={`${rated.length} rated repairs`} />
        </div>

        {urgent && (
          <div className="banner warn">
            <b>Urgent report waiting</b>
            <p>{urgent.title} · Dorm {urgent.dorm}, room {urgent.room} needs a worker now.</p>
            <button className="btn sec sm" onClick={() => navigate(`/requests/${urgent.id}`)}>Assign worker</button>
          </div>
        )}

        <div className="card">
          <h3>Needs attention</h3>
          <p className="cs">Latest unassigned reports · review priority and assign workers</p>
          {unassigned.length ? <div className="cards">{unassigned.slice(0, 6).map((r) => <MiniCard key={r.id} r={r} />)}</div>
            : <p className="cs">Everything is assigned.</p>}
        </div>

        <div className="grid2">
          <div className="card"><h3>Requests by category</h3><p className="cs">{all.length} requests</p><Bars rows={catRows} /></div>
          <div className="card"><h3>Requests by status</h3><p className="cs">Current state of {all.length} requests</p><StatusDonut byStatus={byStatus} /></div>
        </div>

        {s && (
          <div className="card">
            <h3>Last 30 days</h3>
            <p className="cs">{s.submitted} submitted · {s.resolved} resolved · average repair time {s.avgResolutionHours == null ? "—" : `${Math.round(s.avgResolutionHours)} h`}</p>
            <button className="btn sec sm" onClick={() => navigate("/statistics")}><Icon name="chart" />Open statistics</button>
          </div>
        )}

        <div className="card">
          <h3>Post a campus notice</h3>
          <p className="cs">Shown on every student's dashboard and sent as a notification</p>
          <label className="fbox"><span>Title</span>
            <input maxLength={120} placeholder="e.g. Dorm B · Wi‑Fi maintenance" value={notice.title}
                   onChange={(e) => setNotice({ ...notice, title: e.target.value })} />
          </label>
          <label className="fbox"><span>Message</span>
            <textarea rows={2} maxLength={500} placeholder="When, where and what residents should expect" value={notice.body}
                      onChange={(e) => setNotice({ ...notice, body: e.target.value })} />
          </label>
          <button className="btn" onClick={publish}>Publish notice</button>
        </div>
      </div>
    </>
  );
}
