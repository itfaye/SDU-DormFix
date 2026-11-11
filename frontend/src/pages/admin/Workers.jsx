import { useState } from "react";
import { ErrorBox, FieldError, Loading, Modal, PageHead } from "../../components/ui.jsx";
import { useToast } from "../../toast.jsx";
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
  const roster = useApi("/admin/workers"); // every worker, also the ones switched off
  const [showForm, setShowForm] = useState(false);
  const [editing, setEditing] = useState(null);

  if (schedule.loading) return <Loading />;
  const team = schedule.data || [];
  const all = roster.data || [];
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
          <p className="cs">{all.length} specialists · performance over the last 30 days</p>
          <div className="scroll">
            <table className="tbl">
              <thead><tr><th>WORKER</th><th>CATEGORIES</th><th>STATUS</th><th>ASSIGNED</th><th>RESOLVED</th><th>AVG. TIME</th><th>RATING</th><th>ACTIONS</th></tr></thead>
              <tbody>
                {all.map((w) => {
                  const p = perf[w.id];
                  return (
                    <tr key={w.id} className={w.active ? "" : "off"}>
                      <td className="main"><div className="t1">{w.fullName}</div><div className="t2">{w.specialty} · {w.email}</div></td>
                      <td data-label="Categories">{[...w.categories].map((c) => CATEGORIES[c]?.name).join(", ")}</td>
                      <td data-label="Status">
                        {!w.active ? <span className="pill off">Deactivated</span>
                          : !w.available ? <span className="pill hi">Not available</span>
                          : <span className="pill done">Available</span>}
                      </td>
                      <td data-label="Assigned">{p?.assigned ?? 0}</td>
                      <td data-label="Resolved">{p?.resolved ?? 0}</td>
                      <td data-label="Avg. time">{fmtHours(p?.avgHours)}</td>
                      <td data-label="Rating">{fmtRating(p?.avgRating)}</td>
                      <td data-label="Actions"><button className="btn ghost sm" onClick={() => setEditing(w)}>Edit →</button></td>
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
            <AddWorkerForm onDone={() => { setShowForm(false); schedule.reload(); roster.reload(); }} onCancel={() => setShowForm(false)} />
          )}
        </div>
      </div>
      {editing && (
        <EditWorker worker={editing} onClose={() => setEditing(null)}
                    onSaved={() => { setEditing(null); schedule.reload(); roster.reload(); stats.reload(); }} />
      )}
    </>
  );
}

/** Edit a worker: name, specialty, categories, availability for booking, account on/off and a new temporary password. */
function EditWorker({ worker, onClose, onSaved }) {
  const toast = useToast();
  const [f, setF] = useState({
    fullName: worker.fullName, specialty: worker.specialty, categories: [...worker.categories],
    available: worker.available, active: worker.active,
  });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [fields, setFields] = useState({});
  const [temp, setTemp] = useState("");

  const toggleCat = (c) => setF((p) => ({
    ...p, categories: p.categories.includes(c) ? p.categories.filter((x) => x !== c) : [...p.categories, c],
  }));

  const save = async (e) => {
    e.preventDefault();
    setBusy(true);
    setError("");
    setFields({});
    try {
      await api(`/admin/workers/${worker.id}`, { method: "PUT", body: f });
      toast("Worker saved");
      onSaved();
    } catch (err) {
      const fe = err.fields || {};
      setFields(fe);
      setError(Object.keys(fe).length ? "" : err.message);
    } finally {
      setBusy(false);
    }
  };

  const resetPassword = async () => {
    if (!window.confirm(`Give ${worker.fullName} a new temporary password? Their current password stops working and they are signed out.`)) return;
    try {
      const res = await api(`/admin/workers/${worker.id}/reset-password`, { method: "POST" });
      setTemp(res.tempPassword);
    } catch (err) {
      setError(err.message);
    }
  };

  return (
    <Modal title="Edit worker" sub={worker.email} onClose={onClose}>
      <form onSubmit={save}>
        <ErrorBox error={error} />
        <label className={`fbox ${fields.fullName ? "bad" : ""}`}><span>Full name</span>
          <input required maxLength={100} value={f.fullName} onChange={(e) => setF({ ...f, fullName: e.target.value })} />
          <FieldError error={fields.fullName} />
        </label>
        <label className={`fbox ${fields.specialty ? "bad" : ""}`}><span>Specialty</span>
          <input required maxLength={60} value={f.specialty} onChange={(e) => setF({ ...f, specialty: e.target.value })} />
          <FieldError error={fields.specialty} />
        </label>
        <span className="lbl">Categories</span>
        <div className="catgrid">
          {Object.entries(CATEGORIES).map(([id, c]) => (
            <button key={id} type="button" className="cat" aria-pressed={f.categories.includes(id)} onClick={() => toggleCat(id)}>{c.name}</button>
          ))}
        </div>
        <FieldError error={fields.categories} />
        <div className="fgrid" style={{ marginTop: 12 }}>
          <label className="fbox"><span>Available for booking</span>
            <select value={f.available ? "yes" : "no"} onChange={(e) => setF({ ...f, available: e.target.value === "yes" })}>
              <option value="yes">Yes</option>
              <option value="no">No (holiday, sick leave)</option>
            </select>
          </label>
          <label className="fbox"><span>Account</span>
            <select value={f.active ? "on" : "off"} onChange={(e) => setF({ ...f, active: e.target.value === "on" })}>
              <option value="on">Active</option>
              <option value="off">Deactivated</option>
            </select>
          </label>
        </div>
        <p className="cs" style={{ margin: "0 0 12px" }}>
          Students cannot book someone who is not available, but you can still assign them by hand.
          A deactivated worker cannot sign in; their request history is kept.
        </p>
        {temp && (
          <div className="banner info" style={{ marginBottom: 12 }}>
            <b>New temporary password</b>
            <p style={{ fontFamily: "monospace", fontSize: 18, fontWeight: 700, margin: "4px 0" }}>{temp}</p>
            <p>Share it with {worker.fullName}; it is not shown again. They can change it in their profile.</p>
          </div>
        )}
        <div className="modal-actions">
          <button type="button" className="btn sec" onClick={onClose}>Cancel</button>
          <button className="btn" disabled={busy || !f.categories.length}>{busy ? "Saving…" : "Save worker"}</button>
          <button type="button" className="btn ghost" onClick={resetPassword}>New temporary password</button>
        </div>
      </form>
    </Modal>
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