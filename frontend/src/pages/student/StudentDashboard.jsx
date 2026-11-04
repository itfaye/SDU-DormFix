import { useNavigate } from "react-router-dom";
import Icon from "../../components/Icon.jsx";
import KnownProblems from "../../components/KnownProblems.jsx";
import { Empty, ErrorBox, Loading, MiniCard, PageHead, RequestTable, Stat } from "../../components/ui.jsx";
import { useAuth } from "../../auth.jsx";
import { useApi } from "../../hooks.js";
import { ACTIVE, fmtTime, greeting } from "../../constants.js";

export default function StudentDashboard() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const requests = useApi("/requests", { interval: 30000 });
  const notices = useApi("/notices");

  if (requests.loading) return <Loading />;
  const list = requests.data || [];
  const active = list.filter((r) => ACTIVE.includes(r.status));
  const waiting = list.filter((r) => r.status === "COMPLETED");
  const done = list.filter((r) => r.status === "CONFIRMED");
  const count = (s) => active.filter((r) => r.status === s).length;
  const notice = notices.data?.[0];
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
          {active.length ? <RequestTable requests={active} /> : (
            <Empty title="No active requests" action={create}>Something broken? Book a specialist in under a minute.</Empty>
          )}
        </div>

        <div className="split">
          <div className="card">
            <h3>Recent requests</h3>
            <p className="cs">Your latest confirmed repairs</p>
            {done.length ? <div className="cards">{done.slice(0, 2).map((r) => <MiniCard key={r.id} r={r} />)}</div>
              : <p className="cs">Confirmed repairs will appear here.</p>}
            <button className="btn sec sm" style={{ marginTop: 12 }} onClick={() => navigate("/requests")}>
              View all {list.length} requests
            </button>
          </div>
          <div className="stack">
            <div className="card">
              <h3>Campus notice</h3>
              {notice ? (
                <>
                  <p style={{ margin: "10px 0 4px", fontWeight: 500 }}>{notice.title}</p>
                  <p style={{ margin: 0, color: "var(--ink-2)", fontSize: 13 }}>{notice.body}</p>
                  <p className="note">{fmtTime(notice.createdAt)}</p>
                </>
              ) : <p className="cs" style={{ marginTop: 8 }}>No notices right now.</p>}
            </div>
            <div className="banner info">
              <b>Dorm chat</b>
              <p>Ask your neighbours, share news and talk to dorm staff.</p>
              <button className="btn sec sm" onClick={() => navigate("/chat")}><Icon name="chat" />Open chat</button>
            </div>
          </div>
        </div>
      </div>
    </>
  );
}
