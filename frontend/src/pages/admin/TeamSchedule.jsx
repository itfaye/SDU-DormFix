import { useState } from "react";
import { Link } from "react-router-dom";
import { ErrorBox, Loading, Modal, StatusLabel } from "../../components/ui.jsx";
import { useApi } from "../../hooks.js";
import { api } from "../../api.js";
import { useToast } from "../../toast.jsx";
import { month, pad, parseDate, weekday } from "../../constants.js";

const hh = (h) => `${pad(h)}:00`;

/** "in 45 min", "in 2 h 15 min", "in 3 days" */
export function untilText(minutes) {
  if (minutes == null) return "";
  if (minutes < 1) return "now";
  if (minutes < 60) return `in ${minutes} min`;
  if (minutes < 24 * 60) {
    const h = Math.floor(minutes / 60), m = minutes % 60;
    return `in ${h} h${m ? ` ${m} min` : ""}`;
  }
  const d = Math.round(minutes / (24 * 60));
  return `in ${d} day${d > 1 ? "s" : ""}`;
}

const dayName = (iso) => { const d = parseDate(iso); return `${weekday(d)} ${d.getDate()} ${month(d)}`; };

/** What a worker is doing right now and when they are free again. */
function nowState(o, todayIso) {
  if (!o.worker.available) return { cls: "off", text: "Not taking bookings" };
  const nf = o.nextFree;
  const freeAt = nf ? (nf.date === todayIso ? `free from ${hh(nf.hour)}` : `free ${dayName(nf.date)}, ${hh(nf.hour)}`) : "no free time this week";
  if (o.busyNow) return { cls: "busy", text: "Busy now", sub: freeAt };
  if (o.blockedNow) return { cls: "off", text: "Off now", sub: freeAt };
  return { cls: "free", text: "Free now", sub: o.next ? `next visit ${untilText(o.minutesToNext)}` : "nothing booked" };
}

function dayClass(d) {
  if (d.blocked >= d.capacity) return "off";
  const usable = d.capacity - d.blocked;
  const p = usable ? d.booked / usable : 1;
  return p === 0 ? "none" : p < 0.4 ? "low" : p < 0.75 ? "mid" : "high";
}

/** The team at a glance: who is busy, how loaded the week is, the next visit, and a way into each worker's hours. */
export default function TeamSchedule() {
  const overview = useApi("/workers/overview", { interval: 60000 });
  const [open, setOpen] = useState(null); // { worker, date }

  if (overview.loading && !overview.data) return <Loading />;
  const rows = overview.data || [];
  const todayIso = rows[0]?.days[0]?.date;

  return (
    <div className="card">
      <h3>Team schedule</h3>
      <p className="cs">
        Load for the next 7 days. Click a day, or “Hours”, to see every hour of a worker, free up their time or block a sick day.
      </p>
      <ErrorBox error={overview.error} />
      <div className="scroll">
        <table className="team">
          <thead>
            <tr><th>Worker</th><th>Now</th><th>This week</th><th>Next visit</th><th>Days</th><th /></tr>
          </thead>
          <tbody>
            {rows.map((o) => {
              const st = nowState(o, todayIso);
              const usable = o.days.reduce((s, d) => s + d.capacity - d.blocked, 0);
              const pct = usable ? Math.round((o.weekBooked / usable) * 100) : 100;
              return (
                <tr key={o.worker.id}>
                  <td className="wname" data-label="Worker">
                    <b>{o.worker.fullName}</b>
                    <span>{o.worker.specialty}</span>
                  </td>
                  <td data-label="Now">
                    <span className={`pill2 ${st.cls}`}>{st.text}</span>
                    {st.sub && <span className="sub">{st.sub}</span>}
                  </td>
                  <td data-label="This week">
                    <div className="meter" role="img" aria-label={`${pct}% of the week is booked`}>
                      <span className={pct >= 75 ? "hi" : pct >= 40 ? "mid" : ""} style={{ width: `${Math.min(100, pct)}%` }} />
                    </div>
                    <span className="sub">{o.weekBooked} booked · {o.weekFree} free{o.weekBlocked ? ` · ${o.weekBlocked} off` : ""}</span>
                  </td>
                  <td data-label="Next visit">
                    {o.next ? (
                      <>
                        <b className="nv">{untilText(o.minutesToNext)}</b>
                        <span className="sub">{dayName(o.next.date)}, {hh(o.next.hour)} · <Link to={`/requests/${o.next.requestId}`}>{o.next.number}</Link></span>
                      </>
                    ) : <span className="sub">No visits booked</span>}
                  </td>
                  <td data-label="Days">
                    <div className="dcells">
                      {o.days.map((d) => {
                        const dt = parseDate(d.date);
                        return (
                          <button key={d.date} type="button" className={`dcell ${dayClass(d)}`}
                                  title={`${dayName(d.date)}: ${d.booked} booked, ${d.capacity - d.booked - d.blocked} free${d.blocked ? `, ${d.blocked} off` : ""}`}
                                  aria-label={`${o.worker.fullName}, ${dayName(d.date)}: ${d.booked} of ${d.capacity} booked`}
                                  onClick={() => setOpen({ worker: o.worker, date: d.date })}>
                            <i>{weekday(dt).slice(0, 2)}</i>
                            <b>{d.booked}</b>
                          </button>
                        );
                      })}
                    </div>
                  </td>
                  <td className="act">
                    <button type="button" className="btn sec sm" onClick={() => setOpen({ worker: o.worker, date: todayIso })}>Hours</button>
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
      <p className="legend">
        <span><i className="dcell none" />nothing booked</span>
        <span><i className="dcell low" />light</span>
        <span><i className="dcell mid" />busy</span>
        <span><i className="dcell high" />almost full</span>
        <span><i className="dcell off" />day off</span>
        <span>The number is booked visits (of 8 a day).</span>
      </p>
      {open && (
        <WorkerHours worker={open.worker} startDate={open.date} onClose={() => setOpen(null)} onChanged={overview.reload} />
      )}
    </div>
  );
}

/** One worker, hour by hour, for the coming week. Free hours can be blocked, blocked ones released, bookings opened. */
export function WorkerHours({ worker, startDate, onClose, onChanged }) {
  const toast = useToast();
  const week = useApi(`/workers/${worker.id}/week`);
  const [date, setDate] = useState(startDate);
  const [busy, setBusy] = useState(false);
  const [note, setNote] = useState("");

  const days = week.data?.days || [];
  const day = days.find((d) => d.date === date) || days[0];

  const change = async (hours, blocked) => {
    setBusy(true);
    setNote("");
    try {
      const res = await api(`/workers/${worker.id}/blocks`, { method: "PUT", body: { date: day.date, hours, blocked } });
      if (res.skipped.length) {
        setNote(`${res.skipped.length} hour${res.skipped.length > 1 ? "s" : ""} could not be blocked because a visit is booked there. Open the visit to move it to another time or worker.`);
      }
      await week.reload();
      onChanged();
    } catch (e) {
      toast(e.message);
    } finally {
      setBusy(false);
    }
  };

  const blockDay = () => {
    const booked = day.booked;
    if (!window.confirm(`Mark ${worker.fullName} as unavailable on ${dayName(day.date)}?`
      + (booked ? ` ${booked} booked visit${booked > 1 ? "s stay" : " stays"} and must be moved.` : ""))) return;
    change(day.slots.filter((s) => s.state === "FREE").map((s) => s.hour), true);
  };

  return (
    <Modal title={`${worker.fullName} · hours`} sub={worker.specialty} onClose={onClose}>
      <div className="whours">
        <ErrorBox error={week.error} />
        {!week.data ? <Loading /> : (
          <>
            <div className="days" role="group" aria-label="Day">
              {days.map((d) => {
                const dt = parseDate(d.date);
                return (
                  <button key={d.date} type="button" className="day" aria-pressed={day.date === d.date} onClick={() => { setDate(d.date); setNote(""); }}>
                    {weekday(dt)}<b>{dt.getDate()}</b>
                    <small>{d.booked}/{d.slots.length}</small>
                  </button>
                );
              })}
            </div>
            <p className="cs" style={{ margin: "10px 0" }}>
              {dayName(day.date)}: <b>{day.booked}</b> booked · <b>{day.free}</b> free{day.blocked ? <> · <b>{day.blocked}</b> off</> : ""}
            </p>
            <ul className="hourlist">
              {day.slots.map((s) => (
                <li key={s.hour} className={`hr ${s.state.toLowerCase()} ${s.past ? "past" : ""}`}>
                  <span className="t">{hh(s.hour)}–{hh(s.hour + 1)}</span>
                  {s.state === "BOOKED" && (
                    <>
                      <span className="what">
                        <b>{s.request.title}</b>
                        <small>{s.request.number} · {s.request.reporterName} · Dorm {s.request.dorm}, room {s.request.room}</small>
                      </span>
                      <StatusLabel status={s.request.status} />
                      <Link className="btn ghost sm" to={`/requests/${s.request.id}`}>Open / move</Link>
                    </>
                  )}
                  {s.state === "BLOCKED" && (
                    <>
                      <span className="what"><b>Time off</b><small>Can't be booked</small></span>
                      <button type="button" className="btn sec sm" disabled={busy} onClick={() => change([s.hour], false)}>Make available</button>
                    </>
                  )}
                  {s.state === "FREE" && (
                    <>
                      <span className="what"><b>Free</b></span>
                      <button type="button" className="btn ghost sm" disabled={busy} onClick={() => change([s.hour], true)}>Block</button>
                    </>
                  )}
                  {s.state === "PAST" && <span className="what"><small>Passed</small></span>}
                </li>
              ))}
            </ul>
            {note && <p className="note" role="status">{note}</p>}
            <div className="modal-actions">
              {day.blocked > 0 && (
                <button type="button" className="btn sec" disabled={busy}
                        onClick={() => change(day.slots.filter((s) => s.state === "BLOCKED").map((s) => s.hour), false)}>Release the day</button>
              )}
              {day.free > 0 && <button type="button" className="btn danger" disabled={busy} onClick={blockDay}>Block free hours (day off)</button>}
              <button type="button" className="btn" onClick={onClose}>Done</button>
            </div>
          </>
        )}
      </div>
    </Modal>
  );
}
