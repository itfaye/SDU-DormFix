import { useNavigate } from "react-router-dom";
import Icon from "../../components/Icon.jsx";
import KnownProblems from "../../components/KnownProblems.jsx";
import { Empty, ErrorBox, Loading, MiniCard, PageHead, RequestTable, Stat } from "../../components/ui.jsx";
import { useAuth } from "../../auth.jsx";
import { useApi } from "../../hooks.js";
import { Pager, usePager } from "../../components/Pager.jsx";
import { ACTIVE, greeting } from "../../constants.js";

export default function StudentDashboard() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const requests = useApi("/requests", { interval: 30000 });

  const list = requests.data || [];
  const active = list.filter((r) => ACTIVE.includes(r.status));
  const pager = usePager(active);
  if (requests.loading) return <Loading />;
  const waiting = list.filter((r) => r.status === "COMPLETED");
  const done = list.filter((r) => r.status === "CONFIRMED");
  const count = (s) => active.filter((r) => r.status === s).length;
  const create = <button className="btn" onClick={() => navigate("/requests/new")}><Icon name="plus" />Create Request</button>;

  return (
    <>
      <PageHead title="Dashboard" sub={`${greeting()}, ${user.fullName.split(" ")[0]}. Here's what's happening in your dorm.`} action={create} />
      <ErrorBox error={requests.error} />
      <div className="stack">
        <div className="grid4">
          <Stat label="Active requests" value={active.length}
                note={`${count("NEW")} new · ${count("ASSIGNED")} booked · ${count("IN_PROGRESS")} in progress`} />
          <Stat label="Awaiting confirmation" value={waiting.length}
                note={waiting.length ? "A repair is ready for your review" : "Nothing to review"} />
          <Stat label="Confirmed repairs" value={done.length} note="All time" />
          <Stat label="Your dorm" value={`${user.dorm} · ${user.room}`} note="SDU campus, Kaskelen" />
        </div>

        {waiting.map((r) => (
          <div className="banner" key={r.id}>
            <b>{r.title}: fixed!</b>
            <p>{r.worker?.fullName || "The worker"} completed request {r.number}. Check the repair and confirm when you're happy.</p>
            <button className="btn sec sm" onClick={() => navigate(`/requests/${r.id}`)}>Review & confirm</button>
          </div>
        ))}

        <KnownProblems />

        <div className="card">
          <h3>Active requests</h3>
          <p className="cs">Follow your {active.length} ongoing repair{active.length === 1 ? "" : "s"}</p>
          {active.length ? <><RequestTable requests={pager.items} /><Pager pager={pager} noun="requests" /></> : (
            <Empty title="No active requests" action={create}>Something broken? Book a specialist in under a minute.</Empty>
          )}
        </div>

        <div className="card">
          <h3>Recent requests</h3>
          <p className="cs">Your latest confirmed repairs</p>
          {done.length ? <div className="cards">{done.slice(0, 2).map((r) => <MiniCard key={r.id} r={r} />)}</div>
            : <p className="cs">Confirmed repairs will appear here.</p>}
          <button className="btn sec sm" style={{ marginTop: 12 }} onClick={() => navigate("/requests")}>
            View all {list.length} requests
          </button>
        </div>
      </div>
    </>
  );
}
