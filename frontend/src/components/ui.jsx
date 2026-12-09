import { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import Icon from "./Icon.jsx";
import { api } from "../api.js";
import { useAuth } from "../auth.jsx";
import {
  CATEGORIES, PRIORITY, ROLE, STATUS, fmtShort, fmtVisit, month, nextDays, pad, weekday, ymd,
} from "../constants.js";

export function PageHead({ title, sub, action }) {
  const { user } = useAuth();
  return (
    <>
      <div className="crumb">{ROLE[user.role].toUpperCase()} · {user.fullName}</div>
      <div className="phead">
        <div>
          <h1>{title}</h1>
          {sub && <p>{sub}</p>}
        </div>
        {action}
      </div>
    </>
  );
}

export const StatusLabel = ({ status }) => (
  <span className={`st st-${STATUS[status]?.css}`}>{STATUS[status]?.label || status}</span>
);

export const PriorityLabel = ({ priority }) => (
  <span className={`pr pr-${priority?.toLowerCase()}`}>{PRIORITY[priority]} priority</span>
);

export const Stat = ({ label, value, note }) => (
  <div className="stat">
    <span>{label}</span>
    <b>{value}</b>
    <small>{note}</small>
  </div>
);

/** A centred dialog. Closes with the x, Escape, or a click on the dark background. */
export function Modal({ title, sub, onClose, children }) {
  useEffect(() => {
    const onKey = (e) => { if (e.key === "Escape") onClose(); };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [onClose]);
  return (
    <div className="modal-back" onMouseDown={(e) => { if (e.target === e.currentTarget) onClose(); }}>
      <div className="modal" role="dialog" aria-modal="true" aria-label={title}>
        <div className="modal-h">
          <div><h3>{title}</h3>{sub && <p className="cs" style={{ margin: "2px 0 0" }}>{sub}</p>}</div>
          <button type="button" className="modal-x" aria-label="Close" onClick={onClose}>×</button>
        </div>
        {children}
      </div>
    </div>
  );
}

export const Loading = () => <div className="loading">Loading…</div>;

export const ErrorBox = ({ error }) => (error ? <div className="error-box">{error}</div> : null);

/** A message about one field, shown right under its input (put it inside the field's label). */
export const FieldError = ({ error }) => (error ? <small className="ferr" role="alert">{error}</small> : null);

export const Empty = ({ title, children, action }) => (
  <div className="empty">
    <b>{title}</b>
    {children}
    {action && <><br />{action}</>}
  </div>
);

export function Chips({ options, value, onChange }) {
  return (
    <div className="chips">
      {Object.entries(options).map(([k, v]) => (
        <button key={k} className="chip" aria-pressed={value === k} onClick={() => onChange(k)}>
          {v}
        </button>
      ))}
    </div>
  );
}

export function Segmented({ options, value, onChange }) {
  return (
    <div className="seg" role="group">
      {Object.entries(options).map(([k, v]) => (
        <button key={k} type="button" aria-pressed={value === k} onClick={() => onChange(k)}>
          {v}
        </button>
      ))}
    </div>
  );
}

export function RequestTable({ requests, showReporter, selectable, selected, onToggle }) {
  const navigate = useNavigate();
  if (!requests.length) {
    return <Empty title="Nothing here yet">Requests will show up here as soon as they are created.</Empty>;
  }
  return (
    <div className="scroll">
      <table className="tbl">
        <thead>
          <tr>
            {selectable && <th style={{ width: 28 }}><span className="sr">Select</span></th>}
            <th>REQUEST / CATEGORY</th>
            <th>LOCATION / WORKER</th>
            <th>STATUS</th>
            <th>PRIORITY / VISIT</th>
            <th className="go-h"><span className="sr">Open</span></th>
          </tr>
        </thead>
        <tbody>
          {requests.map((r) => (
            <tr key={r.id} className="click" tabIndex={0} title="Open request details"
                onClick={() => navigate(`/requests/${r.id}`)}
                onKeyDown={(e) => e.key === "Enter" && navigate(`/requests/${r.id}`)}>
              {selectable && (
                <td className="cb" onClick={(e) => e.stopPropagation()}>
                  <input type="checkbox" checked={selected.has(r.id)} onChange={() => onToggle(r.id)}
                         aria-label={`Select ${r.title}`} />
                </td>
              )}
              <td className="main">
                <div className="t1">
                  {r.title} {r.incidentCode && <span className="pill open">{r.incidentCode}</span>}
                </div>
                <div className="t2">
                  {r.number} · {CATEGORIES[r.category]?.name}{showReporter && ` · ${r.reporterName}`}
                </div>
              </td>
              <td data-label="Location">
                <div>Dorm {r.dorm} · Room {r.room}</div>
                <div className="t2">{r.worker ? r.worker.fullName : "Not assigned"}</div>
              </td>
              <td data-label="Status"><StatusLabel status={r.status} /></td>
              <td data-label="Priority / visit">
                <PriorityLabel priority={r.priority} />
                <div className="t2">{fmtVisit(r)}</div>
              </td>
              <td className="go" aria-hidden="true"><span>Open</span><Icon name="arrow" /></td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

export function MiniCard({ r }) {
  const navigate = useNavigate();
  return (
    <button className="mini" onClick={() => navigate(`/requests/${r.id}`)}>
      <div className="n">{r.number} · {fmtShort(r.createdAt)}</div>
      <b>{r.title}</b>
      <div className="m">{CATEGORIES[r.category]?.name} · Dorm {r.dorm} · Room {r.room}</div>
      <div className="m"><StatusLabel status={r.status} /> · <PriorityLabel priority={r.priority} /></div>
      {r.worker && r.visitDate && <div className="m">{r.worker.fullName} · {fmtVisit(r)}</div>}
      <span className="l">View details →</span>
    </button>
  );
}

/**
 * Day + hour picker for a worker. Loads booked hours from the backend.
 * `ownSlot` ({date, hour}) is the request's current booking, shown as available when rescheduling.
 */
export function SlotPicker({ workerId, date, hour, onDate, onHour, ownSlot }) {
  const [slots, setSlots] = useState(null);

  useEffect(() => {
    if (!workerId || !date) return;
    let alive = true;
    setSlots(null);
    api(`/workers/${workerId}/slots?date=${date}`)
      .then((s) => alive && setSlots(s))
      .catch(() => alive && setSlots({ hours: [], booked: [] }));
    return () => { alive = false; };
  }, [workerId, date]);

  return (
    <>
      <div className="days" role="group" aria-label="Day">
        {nextDays(7).map((d) => {
          const v = ymd(d);
          return (
            <button key={v} type="button" className="day" aria-pressed={date === v} onClick={() => onDate(v)}>
              {weekday(d)}<b>{d.getDate()}</b>{month(d)}
            </button>
          );
        })}
      </div>
      {!slots ? (
        <p className="note">Loading free times…</p>
      ) : (
        <div className="slots" role="group" aria-label="Time">
          {slots.hours.map((h) => {
            const mine = ownSlot && ownSlot.date === date && ownSlot.hour === h;
            const off = slots.booked.includes(h) && !mine;
            return (
              <button key={h} type="button" className="slot" disabled={off} aria-pressed={hour === h}
                      onClick={() => onHour(h)} aria-label={`${pad(h)}:00${off ? ", unavailable" : ""}`}>
                {pad(h)}:00
              </button>
            );
          })}
        </div>
      )}
      <p className="note">Crossed-out times are already booked or have passed.</p>
    </>
  );
}

export function BackButton({ to }) {
  const navigate = useNavigate();
  return (
    <button className="btn ghost" style={{ marginBottom: 8 }} onClick={() => (to ? navigate(to) : navigate(-1))}>
      <Icon name="back" />Back
    </button>
  );
}

export function Bars({ rows, color }) {
  const max = Math.max(1, ...rows.map((r) => r.value));
  return (
    <div className="bars">
      {rows.map((r) => (
        <div key={r.label} style={{ display: "contents" }}>
          <span>{r.label}</span>
          <div className="track">
            <div className="fill" style={{ width: `${(r.value / max) * 100}%`, background: color }} />
          </div>
          <span className="v">{r.display ?? r.value}</span>
        </div>
      ))}
    </div>
  );
}

const STATUS_COLORS = {
  NEW: "var(--s-new)", ASSIGNED: "var(--s-assigned)", IN_PROGRESS: "var(--s-progress)",
  COMPLETED: "var(--s-completed)", CONFIRMED: "var(--s-confirmed)",
};

export function StatusDonut({ byStatus }) {
  const total = Object.values(byStatus).reduce((s, v) => s + v, 0);
  let acc = 0;
  const parts = Object.keys(STATUS).map((s) => {
    const start = acc;
    acc += total ? ((byStatus[s] || 0) / total) * 360 : 0;
    return `${STATUS_COLORS[s]} ${start}deg ${acc}deg`;
  });
  return (
    <>
      <div className="donut" style={{ background: total ? `conic-gradient(${parts.join(",")})` : "var(--line-2)" }}>
        <div><span><b>{total}</b><br /><small>requests</small></span></div>
      </div>
      <div className="legend">
        {Object.keys(STATUS).map((s) => (
          <div key={s}><StatusLabel status={s} /><span>{byStatus[s] || 0}</span></div>
        ))}
      </div>
    </>
  );
}
