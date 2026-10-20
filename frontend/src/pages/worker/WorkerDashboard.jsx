import { useNavigate } from "react-router-dom";
import Icon from "../../components/Icon.jsx";
import { ErrorBox, Loading, PageHead, RequestTable, Stat } from "../../components/ui.jsx";
import { useAuth } from "../../auth.jsx";
import { useApi } from "../../hooks.js";
import { fmtDay, fmtRating, greeting, pad, ymd } from "../../constants.js";
import { WeekGrid } from "../admin/Workers.jsx";

export default function WorkerDashboard() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const { data, error, loading } = useApi("/requests", { interval: 30000 });
  const schedule = useApi("/workers/schedule?days=7");

  if (loading) return <Loading />;
  const mine = data || [];
  const today = ymd(new Date());
  const todays = mine.filter((r) => r.visitDate === today && r.status !== "CONFIRMED")
    .sort((a, b) => a.visitHour - b.visitHour);
  const open = mine.filter((r) => ["ASSIGNED", "IN_PROGRESS"].includes(r.status));
  const rated = mine.filter((r) => r.rating);
  const avg = rated.length ? rated.reduce((s, r) => s + r.rating, 0) / rated.length : null;
  const me = (schedule.data || []).filter((s) => s.worker.id === user.id);

  return (
    <>
      <PageHead title="Dashboard" sub={`${greeting()}, ${user.fullName.split(" ")[0]}. Here's your schedule.`}
                action={<button className="btn" onClick={() => navigate("/tasks")}><Icon name="list" />Assigned Tasks</button>} />
      <ErrorBox error={error} />
      <div className="stack">
        <div className="grid4">
          <Stat label="Today's visits" value={todays.length}
                note={todays[0] ? `Next at ${pad(todays[0].visitHour)}:00` : "Free day so far"} />
          <Stat label="Open tasks" value={open.length} note={`${open.filter((r) => r.status === "IN_PROGRESS").length} in progress`} />
          <Stat label="Awaiting student" value={mine.filter((r) => r.status === "COMPLETED").length} note="Completed, not yet confirmed" />
          <Stat label="Rating" value={fmtRating(avg)} note={`${rated.length} reviews`} />
        </div>
        <div className="card">
          <h3>Today's schedule</h3>
          <p className="cs">{fmtDay(new Date())}</p>
          {todays.length ? <RequestTable requests={todays} /> : <p className="cs">No visits booked for today.</p>}
        </div>
        <div className="card">
          <h3>Upcoming bookings</h3>
          <p className="cs">Next 7 days</p>
          {me.length ? <WeekGrid schedule={me} /> : <p className="cs">No schedule data.</p>}
        </div>
      </div>
    </>
  );
}
