import { roomInfo } from "../rooms.js";
import { useEffect, useRef, useState } from "react";
import { useNavigate, useParams } from "react-router-dom";
import Icon from "../components/Icon.jsx";
import {
  BackButton, ErrorBox, FieldError, Loading, Modal, PageHead, PriorityLabel, Segmented, SlotPicker, StatusLabel,
} from "../components/ui.jsx";
import { useAuth } from "../auth.jsx";
import { useApi } from "../hooks.js";
import { useToast } from "../toast.jsx";
import { api, fileUrl } from "../api.js";
import {
  CATEGORIES, PRIORITY, ROLE, STATUS, STATUS_ORDER, fmtTime, fmtVisit, initials, stars, ymd,
} from "../constants.js";

import PhotoPicker, { PhotoThumbs } from "../components/PhotoPicker.jsx";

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
  const [feedback, setFeedback] = useState(""); // the student's words with the rating, or why it is not fixed
  const [completing, setCompleting] = useState(false);
  const [busy, setBusy] = useState(false);
  const commentRef = useRef(null);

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

  const setStatus = (status, message, extra = {}) =>
    run(() => api(`/requests/${id}/status`, { method: "PATCH", body: { status, ...extra } }), message);

  const confirm = () =>
    run(() => api(`/requests/${id}/confirm`, { method: "POST", body: { rating, feedback } }), "Repair confirmed. Thank you!");

  // The worker says what was done (and may attach a photo) before the task is closed.
  const complete = async (note, photoUrls) => {
    const d = await api(`/requests/${id}/status`, { method: "PATCH", body: { status: "COMPLETED", note, photoUrls } });
    req.setData(d);
    await updates.reload();
    setCompleting(false);
    toast("Marked completed. The student will be asked to confirm");
  };

  const contactStudent = () => {
    commentRef.current?.scrollIntoView({ behavior: "smooth", block: "center" });
    commentRef.current?.focus();
  };

  // One dated step of the progress timeline: the day the request moved to that status.
  const stepDate = (s, i) => {
    if (i > step) return "Pending";
    if (s === "NEW") return fmtTime(r.createdAt);
    const u = (updates.data || []).find((x) => x.toStatus === s);
    if (u) return fmtTime(u.createdAt);
    if (s === "COMPLETED" && r.completedAt) return fmtTime(r.completedAt);
    return STATUS[s].hint; // older requests were not dated
  };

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

  const removeComment = async (u) => {
    if (!window.confirm("Delete this comment? This cannot be undone.")) return;
    try {
      await api(`/requests/${id}/updates/${u.id}`, { method: "DELETE" });
      updates.reload();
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
        <label className="fbox" style={{ marginTop: 8 }}><span>Comment (optional)</span>
          <textarea rows={2} maxLength={500} value={feedback} onChange={(e) => setFeedback(e.target.value)}
                    placeholder="How was the repair? If it is not fixed, say what is still wrong." />
        </label>
        <div className="stars" role="group" aria-label="Rating">
          {[1, 2, 3, 4, 5].map((i) => (
            <button key={i} className={i <= rating ? "on" : ""} onClick={() => setRating(i)} aria-label={`${i} stars`}>★</button>
          ))}
        </div>
        <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
          <button className="btn" disabled={!rating || busy} onClick={confirm}><Icon name="check" />Confirm repair</button>
          <button className="btn sec" disabled={busy} onClick={() => setStatus("IN_PROGRESS", "We told the worker it's not fixed yet", { note: feedback })}>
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
      <button className="btn" disabled={busy} onClick={() => setCompleting(true)}>
        <Icon name="check" />Mark completed
      </button>
    );
  }
  if (isMyTask) {
    headerActions = (
      <span style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
        {headerActions}
        <button className="btn sec" onClick={contactStudent}><Icon name="chat" />Contact student</button>
      </span>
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
                <div key={s} className={i <= step ? "on" : ""}>{STATUS[s].label}<small>{stepDate(s, i)}</small></div>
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
            {r.ratingFeedback && <p className="note" style={{ fontStyle: "italic" }}>“{r.ratingFeedback}”</p>}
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
                    {u.photoUrls?.length > 0 && (
                      <div style={{ display: "flex", flexWrap: "wrap", gap: 8, margin: "6px 0" }}>
                        {u.photoUrls.map((url) => (
                          <a key={url} href={fileUrl(url)} target="_blank" rel="noreferrer">
                            <img src={fileUrl(url)} alt="Attached photo" style={{ width: 120, height: 120, objectFit: "cover", borderRadius: 10 }} />
                          </a>
                        ))}
                      </div>
                    )}
                    <div className="txt">{u.text}</div>
                    {user.role === "ADMIN" && u.type === "COMMENT" && (
                      <button type="button" className="msgdel" style={{ marginLeft: 0 }} onClick={() => removeComment(u)}>Delete comment</button>
                    )}
                  </div>
                </div>
              ))}
              {updates.data?.length === 0 && <p className="cs">No updates yet.</p>}
            </div>
            <PhotoThumbs value={commentPhotos} onChange={setCommentPhotos} />
            <textarea ref={commentRef} className="box" maxLength={2000} placeholder="Add a comment or question" value={comment}
                      onChange={(e) => setComment(e.target.value)} aria-label="Comment" />
            <div style={{ marginTop: 8 }}>
              <PhotoPicker value={commentPhotos} onChange={setCommentPhotos} thumbsAbove />
            </div>
            <button className="btn sec sm" style={{ marginTop: 8 }} onClick={postComment} disabled={!comment.trim()}>
              Post comment
            </button>
          </div>
        </div>

        <div className="stack">
          <div className="card">
            <h3 style={{ marginBottom: 12 }}>Request information</h3>
            <dl className="kv">
              <dt>Location</dt><dd>Dorm {r.dorm} · Room {r.room}{roomInfo(r.room) ? ` (${roomInfo(r.room).label.toLowerCase()})` : ""}</dd>
              <dt>Reporter</dt>
              <dd>{r.reporterName}{r.reporterPhone && <><br /><span style={{ fontWeight: 400, color: "var(--ink-2)" }}>{r.reporterPhone}</span></>}</dd>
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
      {completing && <CompleteTask r={r} onClose={() => setCompleting(false)} onSubmit={complete} />}
    </>
  );
}

/** "Mark task completed": what was repaired (required) and an optional photo of the result. */
function CompleteTask({ r, onClose, onSubmit }) {
  const [note, setNote] = useState("");
  const [photos, setPhotos] = useState([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [fields, setFields] = useState({});

  const submit = async (e) => {
    e.preventDefault();
    setBusy(true);
    setError("");
    setFields({});
    try {
      await onSubmit(note, photos);
    } catch (err) {
      const fe = err.fields || {};
      setFields(fe);
      setError(Object.keys(fe).length ? "" : err.message);
      setBusy(false);
    }
  };

  return (
    <Modal title="Mark task completed" sub={`${r.number} · ${r.title}`} onClose={onClose}>
      <form onSubmit={submit}>
        <ErrorBox error={error} />
        <label className={`fbox ${fields.note ? "bad" : ""}`}><span>Repair summary *</span>
          <textarea required rows={4} maxLength={1000} value={note} autoFocus onChange={(e) => setNote(e.target.value)}
                    placeholder="What was wrong and what you did, for example: replaced the thermostatic valve and tested the heating." />
          <FieldError error={fields.note} />
        </label>
        <span className="lbl">Photo of the result (optional)</span>
        <PhotoPicker value={photos} onChange={setPhotos} />
        <p className="cs" style={{ margin: "10px 0 14px" }}>
          {r.reporterName} receives a confirmation request. The status changes from In Progress to Completed.
        </p>
        <div className="modal-actions">
          <button type="button" className="btn sec" onClick={onClose}>Cancel</button>
          <button className="btn" disabled={busy || !note.trim()}>{busy ? "Saving…" : "Mark completed"}</button>
        </div>
      </form>
    </Modal>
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

  // Only people who handle this kind of repair are offered; "Other" has no specialty, so everybody is offered,
  // the ones who take "Other" (the handyman) first. The current worker always stays in the list.
  const all = workers.data || [];
  const isOther = r.category === "OTHER";
  const handlesIt = (w) => w.categories.includes(r.category);
  const eligible = (isOther ? all : all.filter((w) => handlesIt(w) || w.id === r.worker?.id))
    .slice().sort((x, y) => (handlesIt(y) - handlesIt(x)) || (x.categories.length - y.categories.length));
  const generalists = isOther ? eligible.filter(handlesIt) : [];
  const others = isOther ? eligible.filter((w) => !handlesIt(w)) : [];
  const catName = CATEGORIES[r.category]?.name;
  const finished = r.status === "COMPLETED" || r.status === "CONFIRMED";
  const changing = r.worker && a.workerId != null && a.workerId !== r.worker.id;

  // pick the right specialist by default for unassigned requests
  useEffect(() => {
    if (a.workerId == null && eligible.length) {
      setA((prev) => ({ ...prev, workerId: eligible[0].id }));
    }
  }, [workers.data, a.workerId, r.category]); // eslint-disable-line react-hooks/exhaustive-deps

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
        <h3>{r.worker ? "Worker & schedule" : "Assign & schedule"}</h3>
        <p className="cs">
          {finished ? "This repair is finished, so its worker can no longer be changed."
            : isOther ? "“Other” has no specialty: any worker can take it, the handyman is listed first."
              : `Only ${catName} specialists are listed. Leave the time empty to let the worker agree it with the student.`}
        </p>
        {r.worker && (
          <p className="curworker">Currently assigned: <b>{r.worker.fullName}</b></p>
        )}
        <label className="fbox"><span>{r.worker ? "Change worker" : "Worker"}</span>
          <select value={a.workerId ?? ""} disabled={finished}
                  onChange={(e) => setA({ ...a, workerId: Number(e.target.value), hour: null })}>
            {isOther ? (
              <>
                {generalists.length > 0 && (
                  <optgroup label="Handles “Other”">
                    {generalists.map((w) => <option key={w.id} value={w.id}>{w.fullName} — {w.specialty}{w.available ? "" : " (not available)"}</option>)}
                  </optgroup>
                )}
                {others.length > 0 && (
                  <optgroup label="Other workers">
                    {others.map((w) => <option key={w.id} value={w.id}>{w.fullName} — {w.specialty}{w.available ? "" : " (not available)"}</option>)}
                  </optgroup>
                )}
              </>
            ) : eligible.map((w) => (
              <option key={w.id} value={w.id}>{w.fullName} — {w.specialty}{w.available ? "" : " (not available)"}</option>
            ))}
          </select>
        </label>
        {changing && (
          <p className="note" role="status" style={{ margin: "8px 0 0" }}>
            {r.worker.fullName} will be told the task was given to someone else. The student's rating will count for whoever finishes the repair.
            {r.visitDate ? " Pick a new time below, or leave it empty." : ""}
          </p>
        )}
        {a.workerId && (
          <SlotPicker workerId={a.workerId} date={a.date} hour={a.hour} ownSlot={ownSlot}
                      onDate={(date) => setA({ ...a, date, hour: null })}
                      onHour={(hour) => setA({ ...a, hour: a.hour === hour ? null : hour })} />
        )}
        <span className="lbl" style={{ marginTop: 12 }}>Priority</span>
        <Segmented options={PRIORITY} value={a.priority} onChange={(priority) => setA({ ...a, priority })} />
        <ErrorBox error={error} />
        <button className="btn block" disabled={saving || busy || finished || !a.workerId} onClick={save}>
          <Icon name="cal" />{saving ? "Saving…" : changing ? "Replace worker" : r.worker ? "Save changes" : "Save assignment"}
        </button>
      </div>
      <div className="card">
        <h3>Status</h3>
        <p className="cs">Override when needed</p>
        <label className="fbox"><span>Current status</span>
          <select value={r.status} disabled={busy} onChange={(e) => onStatus(e.target.value)}>
            {STATUS_ORDER.filter((s) => s !== "CONFIRMED" || r.status === "CONFIRMED").map((s) => (
              <option key={s} value={s} disabled={s === "CONFIRMED"}>{STATUS[s].label}</option>
            ))}
          </select>
        </label>
        <button className="btn danger block" onClick={onDelete}>Delete request</button>
      </div>
    </>
  );
}
