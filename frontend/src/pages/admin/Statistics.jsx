import { useState } from "react";
import Icon from "../../components/Icon.jsx";
import { Bars, Chips, ErrorBox, Loading, PageHead, Stat, StatusDonut } from "../../components/ui.jsx";
import { useApi } from "../../hooks.js";
import { useToast } from "../../toast.jsx";
import { download } from "../../api.js";
import { CATEGORIES, fmtHours, fmtRating, parseDate, weekday } from "../../constants.js";

export default function Statistics() {
  const toast = useToast();
  const [days, setDays] = useState("7");
  const { data: s, error, loading } = useApi(`/admin/stats?days=${days}`);
  const all = useApi("/admin/overview", { interval: 30000 }).data; // totals since the start, live from the database

  const exportCsv = () =>
    download(`/admin/stats/export.xlsx?days=${days}`, `dormfix-report-${days}-days.xlsx`).catch((e) => toast(e.message));

  if (loading && !s) return <Loading />;
  if (!s) return <ErrorBox error={error} />;

  const maxDay = Math.max(1, ...s.perDay.map((d) => d.count));
  const catRows = Object.entries(s.byCategory).filter(([, v]) => v > 0)
    .map(([k, v]) => ({ label: CATEGORIES[k]?.name || k, value: v })).sort((a, b) => b.value - a.value);
  const hourRows = Object.entries(s.avgHoursByCategory)
    .map(([k, v]) => ({ label: CATEGORIES[k]?.name || k, value: v, display: fmtHours(v) })).sort((a, b) => b.value - a.value);
  const dayLabel = (d, i) => {
    const date = parseDate(d.date);
    if (s.perDay.length <= 14) return `${weekday(date)} ${date.getDate()}`;
    return i % 5 === 0 ? date.getDate() : "";
  };

  return (
    <>
      <PageHead title="Statistics" sub="Understand demand, repair speed and the campus service experience."
                action={<button className="btn sec" onClick={exportCsv}><Icon name="download" />Export to Excel</button>} />
      <ErrorBox error={error} />
      <div className="stack">
        {all && (
          <div className="grid4">
            <Stat label="Total requests" value={all.requests} note="All dorms" />
            <Stat label="Active requests" value={all.active}
                  note={`${all.awaiting} new · ${all.byStatus.ASSIGNED} assigned · ${all.inProgress} in progress`} />
            <Stat label="Awaiting assignment" value={all.awaiting} note="New reports need a worker" />
            <Stat label="Satisfaction" value={fmtRating(all.avgRating)} note={`${all.ratedCount} rated repairs`} />
          </div>
        )}
        <Chips options={{ 7: "Last 7 days", 14: "Last 14 days", 30: "Last 30 days", 90: "Last 90 days" }} value={days} onChange={setDays} />
        <div className="grid4">
          <Stat label="Requests submitted" value={s.submitted} note={`Last ${s.days} days`} />
          <Stat label="Resolved requests" value={s.resolved} note={`${s.completed} completed + ${s.confirmed} confirmed`} />
          <Stat label="Resolution rate" value={`${Math.round(s.resolutionRate * 100)}%`} note={`${s.resolved} of ${s.submitted} resolved`} />
          <Stat label="Avg. resolution" value={fmtHours(s.avgResolutionHours)} note="From report to completed" />
        </div>
        <div className="card">
          <h3>Request volume</h3>
          <p className="cs">New reports per day</p>
          <div className="vbars">
            {s.perDay.map((d, i) => (
              <div key={d.date}>
                <b>{d.count || ""}</b>
                <i style={{ height: `${(d.count / maxDay) * 130}px` }} />
                <span>{dayLabel(d, i)}</span>
              </div>
            ))}
          </div>
        </div>
        <div className="grid2">
          <div className="card"><h3>Requests by category</h3><p className="cs">{s.submitted} requests</p>
            {catRows.length ? <Bars rows={catRows} /> : <p className="cs">No data for this period.</p>}</div>
          <div className="card"><h3>Requests by status</h3><p className="cs">Created in this period</p><StatusDonut byStatus={s.byStatus} /></div>
        </div>
        <div className="grid2">
          <div className="card"><h3>Average resolution time</h3><p className="cs">Hours from report to completed</p>
            {hourRows.length ? <Bars rows={hourRows} color="var(--s-assigned)" /> : <p className="cs">No completed repairs in this period.</p>}</div>
          <div className="card"><h3>Service snapshot</h3><p className="cs">{s.ratedCount} rated repairs · average {fmtRating(s.avgRating)}</p>
            <div className="scroll">
              <table className="tbl">
                <thead><tr><th>WORKER</th><th>ASSIGNED</th><th>RESOLVED</th><th>AVG. TIME</th><th>RATING</th></tr></thead>
                <tbody>
                  {s.workers.map((w) => (
                    <tr key={w.id}>
                      <td className="main"><div className="t1">{w.name}</div><div className="t2">{w.specialty}</div></td>
                      <td data-label="Assigned">{w.assigned}</td><td data-label="Resolved">{w.resolved}</td>
                      <td data-label="Avg. time">{fmtHours(w.avgHours)}</td><td data-label="Rating">{fmtRating(w.avgRating)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      </div>
    </>
  );
}
