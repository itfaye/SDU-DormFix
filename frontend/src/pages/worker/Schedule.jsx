import { useState } from "react";
import { useNavigate } from "react-router-dom";
import Icon from "../../components/Icon.jsx";
import { ErrorBox, Loading, PageHead, Stat } from "../../components/ui.jsx";
import { api, download } from "../../api.js";
import { useApi } from "../../hooks.js";
import { useToast } from "../../toast.jsx";
import { CATEGORIES, PRIORITY, STATUS, fmtDay, pad, parseDate, ymd } from "../../constants.js";

const VIEWS = { day: "Today", week: "Week", month: "Month" };
const MONTHS = ["January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"];
const WEEKDAYS = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"];

const addDays = (d, n) => { const x = new Date(d); x.setDate(x.getDate() + n); return x; };
const mondayOf = (d) => addDays(d, -((d.getDay() + 6) % 7));

/** The dates the view covers around {@code anchor}: a day, a Monday-to-Sunday week, or the whole weeks of a month. */
export function periodFor(view, anchor) {
  if (view === "day") return { from: anchor, to: anchor };
  if (view === "week") { const m = mondayOf(anchor); return { from: m, to: addDays(m, 6) }; }
  const first = new Date(anchor.getFullYear(), anchor.getMonth(), 1);
  const last = new Date(anchor.getFullYear(), anchor.getMonth() + 1, 0);
  return { from: mondayOf(first), to: addDays(mondayOf(last), 6) };
}

/** Moves the anchor by one step of the view (a day, a week, a month). */
export function stepAnchor(view, anchor, dir) {
  if (view === "day") return addDays(anchor, dir);
  if (view === "week") return addDays(anchor, 7 * dir);
  return new Date(anchor.getFullYear(), anchor.getMonth() + dir, 1);
}

function label(view, anchor, today) {
  if (view === "day") return anchor.getTime() === today.getTime() ? `Today · ${fmtDay(anchor)}` : fmtDay(anchor);
  if (view === "month") return `${MONTHS[anchor.getMonth()]} ${anchor.getFullYear()}`;
  const { from, to } = periodFor("week", anchor);
  return `${fmtDay(from)} – ${fmtDay(to)}`;
}

const HOURS = [9, 10, 11, 12, 14, 15, 16, 17];
const DONE = ["COMPLETED", "CONFIRMED"];

/** Where to go, big and scannable: a block badge, then floor and room. */
function Where({ item }) {
  return (
    <div className="where" aria-label={item.address}>
      <span className="wblock" aria-hidden="true">{item.dorm}</span>
      <span className="wtext">
        <b>{item.floor != null ? `Floor ${item.floor} · ` : ""}Room {item.room}</b>
        <small>Dorm {item.dorm}{item.placeType ? ` · ${item.placeType}` : ""}</small>
      </span>
    </div>
  );
}

/** One visit: where to go first, then what to do, then who asked and what they wrote. */
export function VisitCard({ item, now, onChange }) {
  const navigate = useNavigate();
  const toast = useToast();
  const [declining, setDeclining] = useState(false);
  const [reason, setReason] = useState("");
  const [busy, setBusy] = useState(false);
  const act = async (fn, message) => {
    setBusy(true);
    try { await fn(); toast(message); setDeclining(false); setReason(""); onChange?.(); }
    catch (e) { toast(e.message); }
    finally { setBusy(false); }
  };
  const start = () => act(() => api(`/requests/${item.id}/status`, { method: "PATCH", body: { status: "IN_PROGRESS" } }), "Visit started");
  const decline = () => act(() => api(`/requests/${item.id}/decline-visit`, { method: "POST", body: { reason } }), "The office and the student were told");
  const st = STATUS[item.status];
  const cat = CATEGORIES[item.category];
  const live = item.hour != null && now && item.date === now.date && item.hour <= now.hour && now.hour < item.endHour && !DONE.includes(item.status);
  return (
    <article className={`vcard ${live ? "live" : ""} ${DONE.includes(item.status) ? "finished" : ""}`}>
      <div className="vhead">
        <Where item={item} />
        <div className="vstate">
          <span className={`pill ${st.css}`}>{st.label}</span>
          {live && <span className="pill done">Now</span>}
        </div>
      </div>
      <h4>{item.title}</h4>
      <p className="vmeta">
        <span className="pill open">{cat ? cat.name : item.categoryLabel}</span>
        {["HIGH", "URGENT"].includes(item.priority) && <span className="pill hi">{PRIORITY[item.priority]} priority</span>}
        {item.incidentCode && <span className="pill prog">{item.incidentCode}</span>}
      </p>
      {item.description && <p className="vdesc">{item.description}</p>}
      <p className="vwho">Reported by <b>{item.reporterName}</b>{item.reporterPhone ? ` · ${item.reporterPhone}` : ""}</p>
      {item.comments.length > 0 && (
        <ul className="vnotes" aria-label="Comments">
          {item.comments.slice(-3).map((c, i) => <li key={i}>{c}</li>)}
        </ul>
      )}
      <div className="vact">
        {item.status === "ASSIGNED" && <button className="btn sm" disabled={busy} onClick={start}>Start visit</button>}
        <button className="btn sec sm" onClick={() => navigate(`/requests/${item.id}`)}>{item.status === "IN_PROGRESS" ? "Finish task" : "Open task"}</button>
        {item.status === "ASSIGNED" && !declining && <button className="btn sec sm" onClick={() => setDeclining(true)}>Can't come</button>}
      </div>
      {declining && (
        <div className="vdecline">
          <label className="fbox"><span>Why can't you come?</span>
            <input value={reason} maxLength={300} placeholder="e.g. I am at another call, please move it" onChange={(e) => setReason(e.target.value)} />
          </label>
          <button className="btn sm" disabled={busy || !reason.trim()} onClick={decline}>Tell the office</button>
          <button className="btn sec sm" onClick={() => setDeclining(false)}>Cancel</button>
        </div>
      )}
    </article>
  );
}

/** A day as a rail of working hours: a visit where there is one, a quiet "Free" where there is not. */
export function Timeline({ date, items, now, onChange }) {
  const byHour = {};
  items.forEach((i) => { (byHour[i.hour] ||= []).push(i); });
  const extra = items.filter((i) => !HOURS.includes(i.hour));
  const isToday = date === now.date;
  const row = (h) => {
    const list = byHour[h] || [];
    const past = date < now.date || (isToday && h < now.hour);
    const current = isToday && h === now.hour;
    return (
      <div key={h} className={`trow ${past ? "past" : ""} ${current ? "current" : ""}`}>
        <div className="thour">{pad(h)}:00</div>
        <div className="tline"><span className="tdot" /></div>
        <div className="tbody">
          {list.length ? list.map((i) => <VisitCard key={i.id} item={i} now={now} onChange={onChange} />)
            : <span className="tfree">Free</span>}
        </div>
      </div>
    );
  };
  return (
    <div className="timeline">
      {HOURS.filter((h) => h < 13).map(row)}
      <div className="trow lunch"><div className="thour">13:00</div><div className="tline"><span className="tdot" /></div><div className="tbody"><span className="tfree">Lunch break</span></div></div>
      {HOURS.filter((h) => h > 13).map(row)}
      {extra.map((i) => (
        <div key={i.id} className="trow"><div className="thour">{pad(i.hour)}:00</div><div className="tline"><span className="tdot" /></div>
          <div className="tbody"><VisitCard item={i} now={now} onChange={onChange} /></div></div>
      ))}
    </div>
  );
}

function Summary({ items, now }) {
  const open = items.filter((i) => !DONE.includes(i.status));
  const next = open.find((i) => i.hour >= now.hour) || open[0];
  return (
    <div className="grid4 sumrow">
      <Stat label="Visits" value={items.length} note={items.length ? `${items.length - open.length} finished` : "Nothing booked"} />
      <Stat label="Still to do" value={open.length} note={open.some((i) => i.priority === "URGENT" || i.priority === "HIGH") ? "Includes high priority" : "No urgent ones"} />
      <Stat label="Next visit" value={next ? `${pad(next.hour)}:00` : "—"} note={next ? `Dorm ${next.dorm} · Room ${next.room}` : "Free for the rest of the day"} />
      <Stat label="First / last" value={items.length ? `${pad(items[0].hour)}–${pad(items[items.length - 1].endHour)}` : "—"} note="Start and end of your day" />
    </div>
  );
}

function WeekColumns({ dates, byDay, today, onPick }) {
  const navigate = useNavigate();
  return (
    <div className="wcols">
      {dates.map((d) => {
        const key = ymd(d);
        const list = byDay[key] || [];
        return (
          <section key={key} className={`wcol ${key === ymd(today) ? "today" : ""}`} aria-label={fmtDay(d)}>
            <button className="wday" onClick={() => onPick(key)}><b>{WEEKDAYS[(d.getDay() + 6) % 7]}</b><span>{d.getDate()}</span></button>
            {list.length === 0 && <p className="wempty">Free</p>}
            {list.map((i) => (
              <button key={i.id} className={`wmini s-${STATUS[i.status].css}`} onClick={() => navigate(`/requests/${i.id}`)}
                      title={`${i.title} · ${i.address}`}>
                <b>{pad(i.hour)}:00</b>
                <span>{i.dorm}-{i.room}</span>
                <small>{i.title}</small>
              </button>
            ))}
          </section>
        );
      })}
    </div>
  );
}

function MonthGrid({ dates, byDay, selected, onSelect, today, month }) {
  return (
    <div className="cal month">
      {WEEKDAYS.map((w) => <div key={w} className="calh">{w}</div>)}
      {dates.map((d) => {
        const key = ymd(d);
        const list = byDay[key] || [];
        return (
          <button key={key} className={`calc ${key === selected ? "sel" : ""} ${key === ymd(today) ? "today" : ""} ${d.getMonth() !== month ? "out" : ""}`}
                  aria-pressed={key === selected} aria-label={`${fmtDay(d)}: ${list.length} visit${list.length === 1 ? "" : "s"}`}
                  onClick={() => onSelect(key)}>
            <span className="calnum">{d.getDate()}</span>
            {list.length > 0 && <span className="calcount">{list.length} visit{list.length === 1 ? "" : "s"}</span>}
          </button>
        );
      })}
    </div>
  );
}

export default function Schedule() {
  const [view, setView] = useState("day");
  const todayDate = parseDate(ymd(new Date()));
  const [anchor, setAnchor] = useState(todayDate);
  const [selected, setSelected] = useState(ymd(todayDate));
  const { from, to } = periodFor(view, anchor);
  const { data, error, loading, reload } = useApi(`/worker/agenda?from=${ymd(from)}&to=${ymd(to)}`, { interval: 30000 });

  const now = { date: ymd(new Date()), hour: new Date().getHours() };
  const byDay = {};
  (data?.items || []).forEach((i) => { (byDay[i.date] ||= []).push(i); });
  const dates = [];
  for (let d = from; d <= to; d = addDays(d, 1)) dates.push(d);

  const shown = view === "day" ? ymd(anchor) : selected;
  const step = (dir) => {
    const a = stepAnchor(view, anchor, dir);
    setAnchor(a);
    setSelected(ymd(view === "week" ? periodFor("week", a).from : a));
  };
  const toToday = () => { setAnchor(todayDate); setSelected(ymd(todayDate)); };
  const pick = (v) => {
    setView(v);
    const a = v === "day" ? parseDate(shown) : anchor;
    setAnchor(a);
    setSelected(ymd(a));
  };
  const openDay = (key) => { setView("day"); setAnchor(parseDate(key)); setSelected(key); };

  const toast = useToast();
  const exportCalendar = () => download("/worker/agenda.ics", "dormfix-visits.ics").then(() => toast("Calendar file saved. Open it to add your visits to Google Calendar or Outlook.")).catch((e) => toast(e.message));
  const unscheduled = data?.unscheduled || [];
  const dayItems = byDay[shown] || [];
  const total = (data?.items || []).length;

  return (
    <>
      <PageHead title="My Schedule" sub="Your visits in time order: when to come, where to go and what to do." />
      <ErrorBox error={error} />
      <div className="sbar">
        <div className="chips" role="group" aria-label="Period">
          {Object.entries(VIEWS).map(([k, v]) => <button key={k} className="chip" aria-pressed={view === k} onClick={() => pick(k)}>{v}</button>)}
        </div>
        <div className="snav">
          <button className="btn sec sm" aria-label="Previous" onClick={() => step(-1)}>‹</button>
          <strong className="slabel">{label(view, anchor, todayDate)}</strong>
          <button className="btn sec sm" aria-label="Next" onClick={() => step(1)}>›</button>
          <button className="btn sec sm" onClick={toToday}>Today</button>
          <button className="btn sec sm" onClick={exportCalendar} title="Download your visits as a calendar file (.ics)"><Icon name="download" />Add to calendar</button>
        </div>
      </div>
      {loading && !data ? <Loading /> : (
        <div className="stack">
          {view === "day" && <Summary items={dayItems} now={now} />}
          {view === "week" && <WeekColumns dates={dates} byDay={byDay} today={todayDate} onPick={openDay} />}
          {view === "month" && <div className="card"><MonthGrid dates={dates} byDay={byDay} selected={shown} onSelect={setSelected} today={todayDate} month={anchor.getMonth()} /></div>}
          {view !== "week" && (
            <div className="card">
              <h3>{view === "day" ? "Your day" : fmtDay(shown)}</h3>
              <p className="cs">{dayItems.length} visit{dayItems.length === 1 ? "" : "s"} · updates automatically</p>
              {view === "month" && dayItems.length === 0 ? <p className="cs">No visits on this day.</p> : <Timeline date={shown} items={dayItems} now={now} onChange={reload} />}
            </div>
          )}
          {view === "week" && <p className="cs">{total} visit{total === 1 ? "" : "s"} this week · click a day to see it hour by hour · updates automatically</p>}
          {unscheduled.length > 0 && (
            <div className="card">
              <h3>Waiting for a time</h3>
              <p className="cs">Assigned to you, but the visit time is not set yet. The office will agree it with the student.</p>
              <div className="vlist">{unscheduled.map((i) => <VisitCard key={i.id} item={i} now={now} onChange={reload} />)}</div>
            </div>
          )}
        </div>
      )}
    </>
  );
}
