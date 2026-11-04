import { useState } from "react";
import { ErrorBox, Loading, PageHead, FieldError } from "../../components/ui.jsx";
import { useApi } from "../../hooks.js";
import { api } from "../../api.js";
import { CATEGORIES, fmtHours, fmtRating, parseDate, weekday } from "../../constants.js";

/** Table of booked slots per worker per day. Also used on the worker dashboard. */
export function WeekGrid({ schedule }) {
  const days = schedule[0]?.days || [];
  return (
    <div className="scroll">
      <table className="sched">
        <thead>
          <tr>
            <th style={{ textAlign: "left" }}>Worker</th>
            {days.map((d) => {
              const date = parseDate(d.date);
              return <th key={d.date}>{weekday(date)} {date.getDate()}</th>;
            })}
          </tr>
        </thead>
        <tbody>
          {schedule.map((s) => (
            <tr key={s.worker.id}>
              <td className="w">{s.worker.fullName}<div className="t2" style={{ fontWeight: 400, color: "var(--ink-2)" }}>{s.worker.specialty}</div></td>
              {s.days.map((d) => {
                const pct = d.booked / d.capacity;
                return (
                  <td key={d.date} title={`${d.booked} of ${d.capacity} slots booked`}>
                    <span className="load" style={{
                      background: d.booked ? `color-mix(in srgb, var(--primary) ${Math.round(15 + pct * 70)}%, transparent)` : "transparent",
                      color: pct > 0.5 ? "var(--primary-ink)" : d.booked ? "var(--ink)" : "var(--ink-3)",
                      fontWeight: d.booked ? 600 : 400,
                    }}>{d.booked}/{d.capacity}</span>
                  </td>
                );
              })}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

export default function Workers() {
  const schedule = useApi("/workers/schedule?days=7", { interval: 60000 });
  const stats = useApi("/admin/stats?days=30");
  const [showForm, setShowForm] = useState(false);

  if (schedule.loading) return <Loading />;
  const team = schedule.data || [];
  const perf = Object.fromEntries((stats.data?.workers || []).map((w) => [w.id, w]));

  return (
    <>
      <PageHead title="Workers & Schedule" sub="Who is on the maintenance team and how busy their week is." />
      <ErrorBox error={schedule.error} />
      <div className="stack">
        <div className="card">
          <h3>Booked slots this week</h3>
          <p className="cs">Each cell shows booked visits out of the daily slots</p>
          <WeekGrid schedule={team} />
        </div>
        <div className="card">
          <h3>Maintenance team</h3>
          <p className="cs">{team.length} specialists · performance over the last 30 days</p>
          <div className="scroll">
            <table className="tbl">
              <thead><tr><th>WORKER</th><th>CATEGORIES</th><th>ASSIGNED</th><th>RESOLVED</th><th>AVG. TIME</th><th>RATING</th></tr></thead>
              <tbody>
                {team.map(({ worker: w }) => {
                  const p = perf[w.id];
                  return (
                    <tr key={w.id}>
                      <td className="main"><div className="t1">{w.fullName}</div><div className="t2">{w.specialty}</div></td>
                      <td data-label="Categories">{[...w.categories].map((c) => CATEGORIES[c]?.name).join(", ")}</td>
                      <td data-label="Assigned">{p?.assigned ?? 0}</td>
                      <td data-label="Resolved">{p?.resolved ?? 0}</td>
                      <td data-label="Avg. time">{fmtHours(p?.avgHours)}</td>
                      <td data-label="Rating">{fmtRating(p?.avgRating)}</td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </div>
        <div className="card">
          <h3>Add a worker</h3>
          <p className="cs">Workers don't self-register — create their account here.</p>
          {!showForm ? (
            <button className="btn sec" onClick={() => setShowForm(true)}>Add worker</button>
          ) : (
            <AddWorkerForm onDone={() => { setShowForm(false); schedule.reload(); }} onCancel={() => setShowForm(false)} />
          )}
        </div>
      </div>
    </>
  );
}

function AddWorkerForm({ onDone, onCancel }) {
  const [f, setF] = useState({ fullName: "", email: "", specialty: "", categories: [] });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [fields, setFields] = useState({});
  const [created, setCreated] = useState(null); // { user, tempPassword }
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value });

  const toggleCat = (c) => setF((p) => ({
    ...p, categories: p.categories.includes(c) ? p.categories.filter((x) => x !== c) : [...p.categories, c],
  }));

  const submit = async (e) => {
    e.preventDefault();
    setBusy(true);
    setError("");
    setFields({});
    try {
      const res = await api("/admin/workers", { method: "POST", body: f });
      setCreated(res);
    } catch (err) {
      const fe = err.fields || {};
      setFields(fe);
      setError(Object.keys(fe).length ? "" : err.message);
    } finally {
      setBusy(false);
    }
  };

  if (created) {
    return (
      <div className="card" style={{ background: "var(--surface-2, #f6f8fb)" }}>
        <h3>{created.user.fullName} added</h3>
        <p className="cs">Share this temporary password with them — they can't see it again.</p>
        <p style={{ fontFamily: "monospace", fontSize: 18, fontWeight: 700, margin: "8px 0" }}>{created.tempPassword}</p>
        <button className="btn sec" onClick={onDone}>Done</button>
      </div>
    );
  }

  return (
    <form onSubmit={submit}>
      <ErrorBox error={error} />
      <label className={`fbox ${fields.fullName ? "bad" : ""}`}><span>Full name</span><input required value={f.fullName} onChange={set("fullName")} /><FieldError error={fields.fullName} /></label>
      <label className={`fbox ${fields.email ? "bad" : ""}`}><span>Email</span><input type="email" required value={f.email} onChange={set("email")} /><FieldError error={fields.email} /></label>
      <label className={`fbox ${fields.specialty ? "bad" : ""}`}><span>Specialty</span><input required placeholder="e.g. Plumber" value={f.specialty} onChange={set("specialty")} /><FieldError error={fields.specialty} /></label>
      <FieldError error={fields.categories} />
      <span className="lbl">Categories</span>
      <div className="catgrid">
        {Object.entries(CATEGORIES).map(([id, c]) => (
          <button key={id} type="button" className="cat" aria-pressed={f.categories.includes(id)} onClick={() => toggleCat(id)}>
            {c.name}
          </button>
        ))}
      </div>
      <div style={{ display: "flex", gap: 10, marginTop: 12 }}>
        <button className="btn" disabled={busy || !f.fullName || !f.email || !f.specialty || !f.categories.length}>
          {busy ? "Creating…" : "Create account"}
        </button>
        <button className="btn sec" type="button" onClick={onCancel}>Cancel</button>
      </div>
    </form>
  );
}