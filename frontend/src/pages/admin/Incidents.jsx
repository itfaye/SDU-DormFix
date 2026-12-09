import { useState } from "react";
import { useNavigate } from "react-router-dom";
import Icon from "../../components/Icon.jsx";
import { Empty, ErrorBox, Loading, PageHead, Stat } from "../../components/ui.jsx";
import { useApi } from "../../hooks.js";
import { useToast } from "../../toast.jsx";
import { api } from "../../api.js";
import { INCIDENT_STATUS, PRIORITY, STATUS, fmtTime } from "../../constants.js";

export default function Incidents() {
  const navigate = useNavigate();
  const incidents = useApi("/incidents", { interval: 30000 });
  const candidates = useApi("/incidents/candidates");
  const workers = useApi("/workers");

  if (incidents.loading) return <Loading />;
  const all = incidents.data || [];
  const open = all.filter((i) => i.status !== "RESOLVED");
  const resolved = all.filter((i) => i.status === "RESOLVED");
  const reload = () => { incidents.reload(); candidates.reload(); };

  return (
    <>
      <PageHead title="Incidents" sub="Group related reports. Fix the cause, not each symptom."
                action={<button className="btn" onClick={() => navigate("/requests")}><Icon name="layers" />Group reports</button>} />
      <ErrorBox error={incidents.error} />
      <div className="stack">
        <div className="grid2">
          <Stat label="Open incidents" value={open.length} note={`${open.filter((i) => i.status === "IN_PROGRESS").length} in progress`} />
          <Stat label="Linked reports" value={open.reduce((s, i) => s + i.requests.length, 0)} note="Across open incidents" />
        </div>

        {open.length ? open.map((i) => (
          <IncidentCard key={i.id} inc={i} workers={workers.data || []} candidates={candidates.data || []} onChange={reload} />
        )) : (
          <div className="card">
            <Empty title="No open incidents"
                   action={<button className="btn" onClick={() => navigate("/requests")}><Icon name="layers" />Go to All Requests</button>}>
              When several students report the same problem, select their reports in All Requests and group them.
            </Empty>
          </div>
        )}

        {open.length > 0 && (
          <div className="banner info">
            <b>Resolve once, update everyone</b>
            <p>Resolving an incident moves every linked report to Completed. Each student then confirms their own report.</p>
          </div>
        )}

        {resolved.length > 0 && (
          <div className="card">
            <h3>Resolved incidents</h3>
            <p className="cs">{resolved.length} resolved</p>
            <div className="linked">
              {resolved.map((i) => (
                <div key={i.id}><span>{i.code} · {i.title}
                  <small>{i.location} · {i.requests.length} reports · resolved {i.resolvedAt ? fmtTime(i.resolvedAt) : ""}</small></span></div>
              ))}
            </div>
          </div>
        )}
      </div>
    </>
  );
}

function IncidentCard({ inc, workers, candidates, onChange }) {
  const navigate = useNavigate();
  const toast = useToast();
  const [pick, setPick] = useState("");
  const [busy, setBusy] = useState(false);

  const run = async (fn, message) => {
    setBusy(true);
    try {
      await fn();
      toast(message);
      onChange();
    } catch (e) {
      toast(e.message);
    } finally {
      setBusy(false);
    }
  };

  const setStatus = (status) => {
    if (status === "RESOLVED" && !window.confirm(`Resolve ${inc.code}? All ${inc.requests.length} linked reports move to Completed.`)) return;
    run(() => api(`/incidents/${inc.id}/status`, { method: "PATCH", body: { status } }),
      status === "RESOLVED" ? `${inc.code} resolved` : `${inc.code} in progress`);
  };

  const st = INCIDENT_STATUS[inc.status];
  return (
    <div className="card">
      <h3>{inc.code} · {inc.title}{inc.auto && <span className="pill open" style={{ marginLeft: 8 }} title="Created by the system from duplicate reports">Grouped automatically</span>}</h3>
      <p className="cs">
        Created {fmtTime(inc.createdAt)} · {inc.requests.length} linked report{inc.requests.length === 1 ? "" : "s"}
        {inc.sameProblem?.length > 0 && ` · ${inc.sameProblem.length} more student${inc.sameProblem.length === 1 ? "" : "s"} affected`}
      </p>
      <p style={{ margin: "0 0 10px" }}>
        <span className={`pill ${st.css}`}>{st.label}</span>
        <span className={`pill ${["HIGH", "URGENT"].includes(inc.priority) ? "hi" : "open"}`}>{PRIORITY[inc.priority]}</span>
      </p>
      {inc.description && <p style={{ margin: "0 0 10px" }}>{inc.description}</p>}
      <p style={{ margin: "0 0 14px", fontSize: 13 }}>
        Location: <b>{inc.location}</b><br />
        Assigned to <b>{inc.worker ? `${inc.worker.fullName} · ${inc.worker.specialty}` : "nobody yet"}</b>
      </p>
      <div className="fgrid">
        <label className="fbox"><span>Worker</span>
          <select value={inc.worker?.id ?? ""} disabled={busy}
                  onChange={(e) => run(() => api(`/incidents/${inc.id}/worker`, { method: "PUT", body: { workerId: Number(e.target.value) } }), "Worker changed")}>
            {!inc.worker && <option value="" disabled>Choose a worker…</option>}
            {workers.map((w) => <option key={w.id} value={w.id}>{w.fullName} — {w.specialty}</option>)}
          </select>
        </label>
      </div>
      <div style={{ display: "flex", gap: 8, flexWrap: "wrap", marginBottom: 16 }}>
        {inc.status === "OPEN" && <button className="btn sec" disabled={busy} onClick={() => setStatus("IN_PROGRESS")}>Start work</button>}
        <button className="btn" disabled={busy} onClick={() => setStatus("RESOLVED")}><Icon name="check" />Resolve incident</button>
      </div>
      <span className="lbl">Linked reports</span>
      <div className="linked">
        {inc.requests.map((r) => (
          <div key={r.id}>
            <span>
              <button className="linkbtn" onClick={() => navigate(`/requests/${r.id}`)}>{r.number} · {r.title}</button>
              <small>{r.reporterName} · Dorm {r.dorm} / {r.room} · {STATUS[r.status].label}</small>
            </span>
            <button className="btn ghost sm" disabled={busy}
                    onClick={() => run(() => api(`/incidents/${inc.id}/requests/${r.id}`, { method: "DELETE" }), "Report unlinked")}>
              Unlink
            </button>
          </div>
        ))}
      </div>
      {inc.sameProblem?.length > 0 && (
        <>
          <span className="lbl" style={{ marginTop: 14 }}>
            Also reported "the same problem" ({inc.sameProblem.length}) · no request of their own
          </span>
          <div className="linked">
            {inc.sameProblem.map((s) => (
              <div key={s.studentId}>
                <span>{s.studentName}<small>Dorm {s.dorm} / {s.room} · {fmtTime(s.joinedAt)}</small></span>
              </div>
            ))}
          </div>
        </>
      )}
      {candidates.length > 0 && (
        <div style={{ display: "flex", gap: 8, marginTop: 12, flexWrap: "wrap" }}>
          <select className="search" style={{ margin: 0, flex: 1, minWidth: 200 }} value={pick} onChange={(e) => setPick(e.target.value)}
                  aria-label="Report to link">
            <option value="">Choose a report to link…</option>
            {candidates.map((r) => <option key={r.id} value={r.id}>{r.number} · {r.title} · Dorm {r.dorm} {r.room}</option>)}
          </select>
          <button className="btn sec" disabled={!pick || busy}
                  onClick={() => run(() => api(`/incidents/${inc.id}/requests/${pick}`, { method: "POST" }), "Report linked").then(() => setPick(""))}>
            <Icon name="link" />Link another report
          </button>
        </div>
      )}
    </div>
  );
}
