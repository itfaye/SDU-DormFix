import { useState } from "react";
import { useNavigate } from "react-router-dom";
import Icon from "../../components/Icon.jsx";
import { Chips, ErrorBox, Loading, PageHead, RequestTable } from "../../components/ui.jsx";
import { useApi } from "../../hooks.js";
import { Pager, usePager } from "../../components/Pager.jsx";
import { CATEGORIES, PRIORITY } from "../../constants.js";

const FILTERS = { all: "All", NEW: "New", ASSIGNED: "Assigned", IN_PROGRESS: "In Progress", COMPLETED: "Completed", CONFIRMED: "Confirmed" };

export default function AllRequests() {
  const navigate = useNavigate();
  const { data, error, loading } = useApi("/requests", { interval: 30000 });
  const [filter, setFilter] = useState("all");
  const [q, setQ] = useState(() => new URLSearchParams(window.location.search).get("q") || "");
  const [selected, setSelected] = useState(new Set());
  const [category, setCategory] = useState("all");
  const [priority, setPriority] = useState("all");
  const [dorm, setDorm] = useState("all");

  const query = q.trim().toLowerCase();
  const list = (data || []).filter((r) => (filter === "all" || r.status === filter)
    && (category === "all" || r.category === category)
    && (priority === "all" || r.priority === priority)
    && (dorm === "all" || r.dorm === dorm)
    && (!query || `${r.title} ${r.number} ${r.dorm} ${r.room} ${r.reporterName} ${CATEGORIES[r.category]?.name}`.toLowerCase().includes(query)));
  const pager = usePager(list, `${filter}|${category}|${priority}|${dorm}|${query}`);
  const dorms = [...new Set((data || []).map((r) => r.dorm).filter(Boolean))].sort();
  const filtering = filter !== "all" || category !== "all" || priority !== "all" || dorm !== "all" || query;
  const clearFilters = () => { setFilter("all"); setCategory("all"); setPriority("all"); setDorm("all"); setQ(""); };

  if (loading) return <Loading />;

  const toggle = (id) => {
    const next = new Set(selected);
    next.has(id) ? next.delete(id) : next.add(id);
    setSelected(next);
  };

  return (
    <>
      <PageHead title="All Requests" sub="Every report across the campus dormitories." />
      <ErrorBox error={error} />
      <div className="card">
        <h3>Campus request queue</h3>
        <p className="cs">{filtering ? `${list.length} of ${data?.length || 0}` : data?.length || 0} requests</p>
        <input className="search" placeholder="Search by title, room, student, category or number" value={q}
               onChange={(e) => setQ(e.target.value)} aria-label="Search" />
        <div className="toolbar">
          <select className="search" style={{ flex: "0 0 auto", width: "auto", minWidth: 130 }} aria-label="Category filter"
                  value={category} onChange={(e) => setCategory(e.target.value)}>
            <option value="all">All categories</option>
            {Object.entries(CATEGORIES).map(([k, c]) => <option key={k} value={k}>{c.name}</option>)}
          </select>
          <select className="search" style={{ flex: "0 0 auto", width: "auto", minWidth: 130 }} aria-label="Priority filter"
                  value={priority} onChange={(e) => setPriority(e.target.value)}>
            <option value="all">All priorities</option>
            {Object.entries(PRIORITY).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
          </select>
          <select className="search" style={{ flex: "0 0 auto", width: "auto", minWidth: 130 }} aria-label="Dormitory filter"
                  value={dorm} onChange={(e) => setDorm(e.target.value)}>
            <option value="all">All dorms</option>
            {dorms.map((d) => <option key={d} value={d}>Dorm {d}</option>)}
          </select>
          {filtering && <button type="button" className="linkbtn" onClick={clearFilters}>Clear filters</button>}
        </div>
        {selected.size > 0 ? (
          <div className="selbar">
            <span>{selected.size} report{selected.size > 1 ? "s" : ""} selected</span>
            <span style={{ display: "flex", gap: 8 }}>
              <button className="btn sm" onClick={() => navigate("/incidents/new", { state: { ids: [...selected] } })}>
                <Icon name="layers" />Group into incident
              </button>
              <button className="btn sm" style={{ background: "transparent", color: "#fff", borderColor: "rgba(255,255,255,.4)" }}
                      onClick={() => setSelected(new Set())}>Clear</button>
            </span>
          </div>
        ) : (
          <p className="note" style={{ margin: "-4px 0 12px" }}>Tick several reports that share one cause to group them into an incident.</p>
        )}
        <Chips options={FILTERS} value={filter} onChange={setFilter} />
        <RequestTable requests={pager.items} showReporter selectable selected={selected} onToggle={toggle} />
        <Pager pager={pager} noun="requests" />
      </div>
    </>
  );
}
