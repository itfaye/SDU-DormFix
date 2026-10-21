import { useEffect, useState } from "react";
import { useNavigate, useParams } from "react-router-dom";
import Icon from "../components/Icon.jsx";
import {
  BackButton, ErrorBox, Loading, PageHead, PriorityLabel, Segmented, SlotPicker, StatusLabel,
} from "../components/ui.jsx";
import { useAuth } from "../auth.jsx";
import { useApi } from "../hooks.js";
import { useToast } from "../toast.jsx";
import { api, fileUrl } from "../api.js";
import {
  CATEGORIES, PRIORITY, ROLE, STATUS, STATUS_ORDER, fmtTime, fmtVisit, initials, stars, ymd,
} from "../constants.js";

import PhotoPicker from "../components/PhotoPicker.jsx";

export default function RequestDetails() {
  const { id } = useParams();
  const { user } = useAuth();
  const navigate = useNavigate();
  const toast = useToast();
  const req = useApi(`/requests/${id}`, { interval: 20000 });
  const updates = useApi(`/requests/${id}/updates`, { interval: 20000 });
  const [comment, setComment] = useState("");
  const [commentPhotos, setCommentPhotos] = useState([]);
  const [rating, setRating] = useState(0);
  const [busy, setBusy] = useState(false);

  if (req.loading) return <Loading />;
  if (req.error || !req.data) {
    return (
      <>
        <BackButton />
        <div className="card"><div className="empty"><b>Request not found</b>It may have been cancelled.</div></div>
      </>
    );
  }
  const r = req.data;
  const step = STATUS_ORDER.indexOf(r.status);
  const isReporter = r.reporterId === user.id;
  const isMyTask = user.role === "WORKER" && r.worker?.id === user.id;

  const run = async (fn, message) => {
    setBusy(true);
    try {
      const result = await fn();
      if (result && result.id) req.setData(result);
      await updates.reload();
      if (message) toast(message);
    } catch (e) {
      toast(e.message);
    } finally {
      setBusy(false);
    }
  };

  const setStatus = (status, message) =>
    run(() => api(`/requests/${id}/status`, { method: "PATCH", body: { status } }), message);

  const confirm = () =>
    run(() => api(`/requests/${id}/confirm`, { method: "POST", body: { rating } }), "Repair confirmed. Thank you!");

  const remove = async () => {
    if (!window.confirm(user.role === "ADMIN" ? "Delete this request?" : "Cancel this request? The booked time will be released.")) return;
    try {
      await api(`/requests/${id}`, { method: "DELETE" });
      toast(user.role === "ADMIN" ? "Request deleted" : "Request cancelled");
      navigate("/requests");
    } catch (e) {
      toast(e.message);
    }
  };

  const postComment = async () => {
  if (!comment.trim()) return;
  try {
    await api(`/requests/${id}/updates`, { method: "POST", body: { text: comment, photoUrls: commentPhotos } });
    setComment("");
    setCommentPhotos([]);
    updates.reload();
  } catch (e) {
    toast(e.message);
  }
};

  // ---------- role actions ----------
  let headerActions = null;
  let banner = null;
  if (isReporter && r.status === "COMPLETED") {
    banner = (
      <div className="banner">
        <b>Is everything fixed?</b>
        <p>Rate the service and confirm the repair.</p>
        <div className="stars" role="group" aria-label="Rating">
          {[1, 2, 3, 4, 5].map((i) => (
            <button key={i} className={i <= rating ? "on" : ""} onClick={() => setRating(i)} aria-label={`${i} stars`}>★</button>
          ))}
        </div>
        <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
          <button className="btn" disabled={!rating || busy} onClick={confirm}><Icon name="check" />Confirm repair</button>
          <button className="btn sec" disabled={busy} onClick={() => setStatus("IN_PROGRESS", "We told the worker it's not fixed yet")}>
            Not fixed yet
          </button>
        </div>
      </div>
    );
  } else if (isReporter && ["NEW", "ASSIGNED"].includes(r.status)) {
    headerActions = <button className="btn danger" onClick={remove}>Cancel request</button>;
  }
  if (isMyTask && r.status === "ASSIGNED") {
    headerActions = <button className="btn" disabled={busy} onClick={() => setStatus("IN_PROGRESS", "Marked in progress")}>Start work</button>;
  }
  if (isMyTask && r.status === "IN_PROGRESS") {
    headerActions = (
      <button className="btn" disabled={busy} onClick={() => setStatus("COMPLETED", "Marked completed. The student will be asked to confirm")}>
        <Icon name="check" />Mark completed
      </button>
    );
  }

  return (
    <>
      <BackButton />
      <PageHead title={r.title}
                sub={`${r.number} · ${CATEGORIES[r.category]?.name} · reported ${fmtTime(r.createdAt)}`}
                action={headerActions} />
      <div className="split">
        <div className="stack">
          {banner}
          {r.incidentCode && (
            <div className="banner info">
              <b>Part of {r.incidentCode}</b>
              <p>This report shares a cause with other reports. It will be updated when the incident is resolved.</p>
              {user.role === "ADMIN" && <button className="btn sec sm" onClick={() => navigate("/incidents")}>Open incidents</button>}
            </div>
          )}
          <div className="card">
            <h3 style={{ marginBottom: 14 }}>Progress</h3>
            <div className="steps">
              {STATUS_ORDER.map((s, i) => (
                <div key={s} className={i <= step ? "on" : ""}>{STATUS[s].label}<small>{STATUS[s].hint}</small></div>
              ))}
            </div>
          </div>
          <div className="card">
            <h3>Issue</h3>
            <p className="cs"><StatusLabel status={r.status} /> · <PriorityLabel priority={r.priority} /></p>
            <p style={{ margin: 0, whiteSpace: "pre-wrap" }}>
              {r.description || <span style={{ color: "var(--ink-2)" }}>No description.</span>}
            </p>
            {r.rating && <p className="note">Student rating: {stars(r.rating)}</p>}
            {r.photoUrls?.length > 0 && (
            <div style={{ display: "flex", flexWrap: "wrap", gap: 8, marginTop: 10 }}>
              {r.photoUrls.map((url) => (
                <a key={url} href={fileUrl(url)} target="_blank" rel="noreferrer">
                  <img src={fileUrl(url)} alt="" style={{ width: 90, height: 90, objectFit: "cover", borderRadius: 8 }} />
                </a>
                ))}
            </div>
            )}
          </div>
          <div className="card">
            <h3>Comments & updates</h3>
            <p className="cs">Visible to the student, the worker and dormitory staff</p>
            <div className="thread">
              {(updates.data || []).map((u) => (
                <div key={u.id} className={`upd ${u.type === "STATUS" ? "sys" : ""}`}>
                  <div className="ava">{initials(u.authorName)}</div>
                  <div>
                    <div className="h"><b>{u.authorName}</b> · {ROLE[u.authorRole]} · {fmtTime(u.createdAt)}</div>
                    <div className="txt">{u.text}</div>
                    {u.photoUrls?.length > 0 && (
                    <div style={{ display: "flex", flexWrap: "wrap", gap: 8, marginTop: 6 }}>
                    {u.photoUrls.map((url) => (
                    <a key={url} href={fileUrl(url)} target="_blank" rel="noreferrer">
                    <img src={fileUrl(url)} alt="" style={{ width: 72, height: 72, objectFit: "cover", borderRadius: 8 }} />
                    </a>
                    ))}
                    </div>
                    )}
                  </div>
                </div>
              ))}
              {updates.data?.length === 0 && <p className="cs">No updates yet.</p>}
            </div>
            <textarea className="box" maxLength={2000} placeholder="Add a comment or question" value={comment}
                      onChange={(e) => setComment(e.target.value)} aria-label="Comment" />
            
            <PhotoPicker value={commentPhotos} onChange={setCommentPhotos} />
<button className="btn sec sm" style={{ marginTop: 8 }} onClick={postComment} disabled={!comment.trim()}>
  Post comment
</button>
            {/* <button className="btn sec sm" style={{ marginTop: 8 }} onClick={postComment} disabled={!comment.trim()}>
              Post comment
            </button> */}
          </div>
        </div>

        <div className="stack">
          <div className="card">
            <h3 style={{ marginBottom: 12 }}>Request information</h3>
            <dl className="kv">
              <dt>Location</dt><dd>Dorm {r.dorm} · Room {r.room}</dd>
              <dt>Reporter</dt><dd>{r.reporterName}</dd>
              <dt>Worker</dt>
              <dd>{r.worker ? <>{r.worker.fullName}<br /><span style={{ fontWeight: 400, color: "var(--ink-2)" }}>{r.worker.specialty}</span></> : "Not assigned yet"}</dd>
              <dt>Visit</dt><dd>{fmtVisit(r)}</dd>
              <dt>Updated</dt><dd>{fmtTime(r.updatedAt)}</dd>
            </dl>
          </div>
          {user.role === "ADMIN" && (
            <AdminPanel r={r} busy={busy} onSaved={(d) => { req.setData(d); updates.reload(); }}
                        onStatus={(s) => setStatus(s, "Status updated")} onDelete={remove} />
          )}
        </div>
      </div>
    </>
  );
}

function AdminPanel({ r, busy, onSaved, onStatus, onDelete }) {
  const toast = useToast();
  const workers = useApi("/workers");
  const [a, setA] = useState({
    workerId: r.worker?.id ?? null, date: r.visitDate || ymd(new Date()), hour: r.visitHour ?? null, priority: r.priority,
  });
  const [error, setError] = useState("");
  const [saving, setSaving] = useState(false);

  // pick the right specialist by default for unassigned requests
  useEffect(() => {
    if (a.workerId == null && workers.data?.length) {
      const match = workers.data.find((w) => w.categories.includes(r.category)) || workers.data[0];
      setA((prev) => ({ ...prev, workerId: match.id }));
    }
  }, [workers.data, a.workerId, r.category]);

  const ownSlot = r.worker?.id === a.workerId && r.visitDate ? { date: r.visitDate, hour: r.visitHour } : null;

  const save = async () => {
    setSaving(true);
    setError("");
    try {
      const body = { workerId: a.workerId, priority: a.priority };
      if (a.hour != null) Object.assign(body, { visitDate: a.date, visitHour: a.hour });
      const d = await api(`/requests/${r.id}/assignment`, { method: "PUT", body });
      onSaved(d);
      toast("Assignment saved");
    } catch (e) {
      setError(e.message);
    } finally {
      setSaving(false);
    }
  };

  return (
    <>
      <div className="card">
        <h3>Assign & schedule</h3>
        <p className="cs">Leave the time empty to let the worker agree it with the student</p>
        <label className="fbox"><span>Worker</span>
          <select value={a.workerId ?? ""} onChange={(e) => setA({ ...a, workerId: Number(e.target.value), hour: null })}>
            {(workers.data || []).map((w) => <option key={w.id} value={w.id}>{w.fullName} — {w.specialty}</option>)}
          </select>
        </label>
        {a.workerId && (
          <SlotPicker workerId={a.workerId} date={a.date} hour={a.hour} ownSlot={ownSlot}
                      onDate={(date) => setA({ ...a, date, hour: null })}
                      onHour={(hour) => setA({ ...a, hour: a.hour === hour ? null : hour })} />
        )}
        <span className="lbl" style={{ marginTop: 12 }}>Priority</span>
        <Segmented options={PRIORITY} value={a.priority} onChange={(priority) => setA({ ...a, priority })} />
        <ErrorBox error={error} />
        <button className="btn block" disabled={saving || busy || !a.workerId} onClick={save}>
          <Icon name="cal" />{saving ? "Saving…" : "Save assignment"}
        </button>
      </div>
      <div className="card">
        <h3>Status</h3>
        <p className="cs">Override when needed</p>
        <label className="fbox"><span>Current status</span>
          <select value={r.status} disabled={busy} onChange={(e) => onStatus(e.target.value)}>
            {STATUS_ORDER.map((s) => <option key={s} value={s}>{STATUS[s].label}</option>)}
          </select>
        </label>
        <button className="btn danger block" onClick={onDelete}>Delete request</button>
      </div>
    </>
  );
}
