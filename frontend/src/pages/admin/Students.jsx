import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { Empty, ErrorBox, Loading, PageHead, Stat } from "../../components/ui.jsx";
import { useApi } from "../../hooks.js";

export default function Students() {
  const navigate = useNavigate();
  const { data, error, loading } = useApi("/admin/students");
  const [q, setQ] = useState("");

  if (loading) return <Loading />;
  const all = data || [];
  const query = q.trim().toLowerCase();
  const list = all.filter((s) => !query || `${s.fullName} ${s.email} ${s.dorm} ${s.room}`.toLowerCase().includes(query));
  const dorms = [...new Set(all.map((s) => s.dorm).filter(Boolean))].sort();

  return (
    <>
      <PageHead title="Students" sub="Resident accounts, room assignments and request history." />
      <ErrorBox error={error} />
      <div className="stack">
        <div className="grid4">
          <Stat label="Residents" value={all.length} note="Registered students" />
          <Stat label="Dormitories" value={dorms.length} note={dorms.map((d) => `Dorm ${d}`).join(" · ") || "—"} />
          <Stat label="Students reporting" value={all.filter((s) => s.totalRequests > 0).length} note="Have at least one request" />
          <Stat label="Student reports" value={all.reduce((x, s) => x + s.totalRequests, 0)} note="All time" />
        </div>
        <div className="card">
          <h3>Resident directory</h3>
          <p className="cs">{all.length} student accounts</p>
          <input className="search" placeholder="Search student, email or room…" value={q} onChange={(e) => setQ(e.target.value)}
                 aria-label="Search students" />
          {list.length ? (
            <div className="scroll">
              <table className="tbl">
                <thead><tr><th>STUDENT / EMAIL</th><th>DORM / ROOM</th><th>REQUESTS</th><th>ACTIONS</th></tr></thead>
                <tbody>
                  {list.map((s) => (
                    <tr key={s.id}>
                      <td><div className="t1">{s.fullName}</div><div className="t2">{s.email}</div></td>
                      <td>Dorm {s.dorm} · {s.room}</td>
                      <td>{s.activeRequests} active · {s.totalRequests} total</td>
                      <td>
                        <button className="btn ghost sm" onClick={() => navigate(`/requests?q=${encodeURIComponent(s.fullName)}`)}>
                          View history →
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ) : <Empty title="No students found">Try another name or room.</Empty>}
        </div>
      </div>
    </>
  );
}
