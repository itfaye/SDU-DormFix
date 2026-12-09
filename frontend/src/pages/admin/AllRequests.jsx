import { useState } from "react";
import { useNavigate } from "react-router-dom";
import Icon from "../../components/Icon.jsx";
import { Chips, ErrorBox, Loading, PageHead, RequestTable } from "../../components/ui.jsx";
import { useApi } from "../../hooks.js";
import { api } from "../../api.js";
import { useToast } from "../../toast.jsx";
import { Pager, usePager } from "../../components/Pager.jsx";
import { CATEGORIES, PRIORITY, fmtDay, ymd } from "../../constants.js";
import { DORMS } from "../../rooms.js";

const FILTERS = { all: "All", NEW: "New", ASSIGNED: "Assigned", IN_PROGRESS: "In Progress", COMPLETED: "Completed", CONFIRMED: "Confirmed" };

export default function AllRequests() {
  const navigate = useNavigate();
  const toast = useToast();
  const { data, error, loading, reload } = useApi("/requests", { interval: 30000 });
  const [filter, setFilter] = useState("all");
  const [q, setQ] = useState(() => new URLSearchParams(window.location.search).get("q") || "");
  const [selected, setSelected] = useState(new Set());
  const [category, setCategory] = useState("all");
  const [priority, setPriority] = useState("all");
  const [dorm, setDorm] = useState("all");
  const [day, setDay] = useState(""); // show only requests created on this day (yyyy-mm-dd)
  const [days, setDays] = useState(30);
  const [cutoff, setCutoff] = useState(""); // clean-up: finished before this day
  const [withCompleted, setWithCompleted] = useState(false);
  const [busy, setBusy] = useState(false);

  const query = q.trim().toLowerCase();
  const today = ymd(new Date());
  const yesterday = ymd(new Date(Date.now() - 24 * 60 * 60 * 1000));
  const list = (data || []).filter((r) => (filter === "all" || r.status === filter)
    && (category === "all" || r.category === category)
    && (priority === "all" || r.priority === priority)
    && (dorm === "all" || r.dorm === dorm)
    && (!day || ymd(new Date(r.createdAt)) === day)
    && (!query || `${r.title} ${r.number} ${r.dorm} ${r.room} ${r.reporterName} ${CATEGORIES[r.category]?.name}`.toLowerCase().includes(query)));
  const pager = usePager(list, `${filter}|${category}|${priority}|${dorm}|${day}|${query}`);
  const filtering = filter !== "all" || category !== "all" || priority !== "all" || dorm !== "all" || day || query;
  const clearFilters = () => { setFilter("all"); setCategory("all"); setPriority("all"); setDorm("all"); setDay(""); setQ(""); };

  if (loading) return <Loading />;

  const toggle = (id) => {
    const next = new Set(selected);
    next.has(id) ? next.delete(id) : next.add(id);
    setSelected(next);
  };

  const finishedSelected = [...selected].every((id) => (data || []).find((r) => r.id === id)?.status === "COMPLETED"
    || (data || []).find((r) => r.id === id)?.status === "CONFIRMED");

  const purge = async (body, what) => {
    setBusy(true);
    try {
      const preview = await api("/requests/purge", { method: "POST", body: { ...body, dryRun: true } });
      if (preview.count === 0) { toast("Nothing to delete"); return; }
      if (!window.confirm(`Delete ${preview.count} finished request${preview.count > 1 ? "s" : ""} (${what}) for good? `
        + "Their comments, notifications and photos are removed too. This cannot be undone.")) return;
      const done = await api("/requests/purge", { method: "POST", body: { ...body, dryRun: false } });
      toast(`${done.count} request${done.count > 1 ? "s" : ""} deleted`);
      setSelected(new Set());
      reload();
    } catch (e) {
      toast(e.message);
    } finally {
      setBusy(false);
    }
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
            {DORMS.map((d) => <option key={d} value={d}>Dorm {d}</option>)}
          </select>
          <span className="dayfilter" role="group" aria-label="Show requests of one day">
            <button type="button" className="chip" aria-pressed={!day} onClick={() => setDay("")}>Any day</button>
            <button type="button" className="chip" aria-pressed={day === today} onClick={() => setDay(today)}>Today</button>
            <button type="button" className="chip" aria-pressed={day === yesterday} onClick={() => setDay(yesterday)}>Yesterday</button>
            <input type="date" className="search" aria-label="Pick a day" value={day} max={today}
                   onChange={(e) => setDay(e.target.value)} />
          </span>
          {filtering && <button type="button" className="linkbtn" onClick={clearFilters}>Clear filters</button>}
        </div>
        {selected.size > 0 ? (
          <div className="selbar">
            <span>{selected.size} report{selected.size > 1 ? "s" : ""} selected</span>
            <span style={{ display: "flex", gap: 8 }}>
              <button className="btn sm" onClick={() => navigate("/incidents/new", { state: { ids: [...selected] } })}>
                <Icon name="layers" />Group into incident
              </button>
              <button className="btn sm" disabled={busy || !finishedSelected}
                      title={finishedSelected ? "" : "Only Completed or Confirmed requests can be deleted this way"}
                      onClick={() => purge({ ids: [...selected] }, "selected")}>
                Delete selected
              </button>
              <button className="btn sm" style={{ background: "transparent", color: "#fff", borderColor: "rgba(255,255,255,.4)" }}
                      onClick={() => setSelected(new Set())}>Clear</button>
            </span>
          </div>
        ) : (
          <p className="note" style={{ margin: "-4px 0 12px" }}>Tick several reports that share one cause to group them into an incident.</p>
        )}
        <section className="cleanup" aria-label="Clean up finished requests">
          <div className="cl-t">
            <b>Clean up finished requests</b>
            <span>Only Completed and Confirmed requests can be deleted. New, Assigned and In Progress ones are never touched, and the students' ratings stay in the worker statistics.</span>
          </div>
          <div className="cl-row">
            <label>
              <span className="sr">Which finished requests to delete</span>
              <select className="search" aria-label="Which finished requests to delete" value={days}
                      onChange={(e) => setDays(e.target.value === "date" ? "date" : Number(e.target.value))}>
                {[7, 30, 90, 180].map((d) => <option key={d} value={d}>Finished more than {d} days ago</option>)}
                <option value={0}>All finished requests</option>
                <option value="date">Finished before a day I choose…</option>
              </select>
            </label>
            {days === "date" && (
              <input type="date" className="search" aria-label="Delete requests finished before this day" value={cutoff} max={today}
                     onChange={(e) => setCutoff(e.target.value)} />
            )}
            <label className="cl-check">
              <input type="checkbox" checked={withCompleted} onChange={(e) => setWithCompleted(e.target.checked)} />
              Also repairs the student has not confirmed yet
            </label>
            <button type="button" className="btn sm danger" disabled={busy || (days === "date" && !cutoff)}
                    onClick={() => {
                      if (days === "date") {
                        const age = Math.max(0, Math.ceil((Date.now() - new Date(`${cutoff}T00:00:00`).getTime()) / (24 * 60 * 60 * 1000)));
                        purge({ olderThanDays: age, includeCompleted: withCompleted }, `finished before ${fmtDay(cutoff)}`);
                      } else {
                        purge({ olderThanDays: days, includeCompleted: withCompleted },
                          days ? `finished more than ${days} days ago` : "all finished");
                      }
                    }}>
              Delete finished…
            </button>
          </div>
        </section>
        <Chips options={FILTERS} value={filter} onChange={setFilter} />
        <RequestTable requests={pager.items} showReporter selectable selected={selected} onToggle={toggle} />
        <Pager pager={pager} noun="requests" />
      </div>
    </>
  );
}
