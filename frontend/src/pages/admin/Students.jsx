import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { Empty, ErrorBox, FieldError, Loading, Modal, PageHead, Stat } from "../../components/ui.jsx";
import { api, download } from "../../api.js";
import Icon from "../../components/Icon.jsx";
import { Pager, usePager } from "../../components/Pager.jsx";
import { useApi } from "../../hooks.js";
import { useToast } from "../../toast.jsx";

/** Edit a student account: dormitory, room and account status. Request history is never deleted. */
function EditStudent({ student, dorms, onClose, onSaved }) {
  const [f, setF] = useState({ dorm: student.dorm || "", room: student.room || "", active: student.active });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [fields, setFields] = useState({});

  const save = async (e) => {
    e.preventDefault();
    if (!f.dorm.trim() || !f.room.trim()) {
      setFields({ dorm: f.dorm.trim() ? undefined : "Enter the dormitory", room: f.room.trim() ? undefined : "Enter the room" });
      return;
    }
    setBusy(true);
    setError("");
    setFields({});
    try {
      await api(`/admin/students/${student.id}`, {
        method: "PUT",
        body: { dorm: f.dorm.trim(), room: f.room.trim(), active: f.active },
      });
      onSaved(f.active === student.active ? "Account saved" : f.active ? "Account reactivated" : "Account deactivated");
    } catch (err) {
      const fe = err.fields || {};
      setFields(fe);
      setError(Object.keys(fe).length ? "" : err.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <Modal title="Edit student account" sub={`Administrator · ${student.fullName} · ${student.email}`} onClose={onClose}>
      <form onSubmit={save}>
        <ErrorBox error={error} />
        <div className="fgrid">
          <label className={`fbox ${fields.dorm ? "bad" : ""}`}><span>Dormitory</span>
            <input value={f.dorm} maxLength={10} list="dorm-options" onChange={(e) => setF({ ...f, dorm: e.target.value })} />
            <datalist id="dorm-options">{dorms.map((d) => <option key={d} value={d} />)}</datalist>
            <FieldError error={fields.dorm} />
          </label>
          <label className={`fbox ${fields.room ? "bad" : ""}`}><span>Room</span>
            <input value={f.room} maxLength={20} onChange={(e) => setF({ ...f, room: e.target.value })} />
            <FieldError error={fields.room} />
          </label>
        </div>
        <label className="fbox"><span>Account status</span>
          <select value={f.active ? "active" : "off"} onChange={(e) => setF({ ...f, active: e.target.value === "active" })}>
            <option value="active">Active</option>
            <option value="off">Deactivated</option>
          </select>
        </label>
        {f.active ? (
          <button type="button" className="btn danger-solid" onClick={() => setF({ ...f, active: false })}>
            Deactivate account
          </button>
        ) : (
          <button type="button" className="btn sec" onClick={() => setF({ ...f, active: true })}>
            Reactivate account
          </button>
        )}
        <p className="cs" style={{ margin: "8px 0 16px" }}>
          {f.active
            ? "Request history is retained when an account is deactivated."
            : "The student will not be able to sign in. Request history is kept. Press Save account to confirm."}
        </p>
        <div className="modal-actions">
          <button type="button" className="btn sec" onClick={onClose}>Cancel</button>
          <button className="btn" disabled={busy}>{busy ? "Saving…" : "Save account"}</button>
        </div>
      </form>
    </Modal>
  );
}

export default function Students() {
  const navigate = useNavigate();
  const toast = useToast();
  const { data, error, loading, reload } = useApi("/admin/students");
  const [q, setQ] = useState("");
  const [dormFilter, setDormFilter] = useState("all");
  const [status, setStatus] = useState("active");
  const [editing, setEditing] = useState(null);

  const all = data || [];
  const activeOnes = all.filter((s) => s.active);
  const query = q.trim().toLowerCase();
  const list = all.filter((s) =>
    (status === "all" || (status === "active") === s.active) &&
    (dormFilter === "all" || s.dorm === dormFilter) &&
    (!query || `${s.fullName} ${s.email} ${s.dorm} ${s.room}`.toLowerCase().includes(query)));
  const dorms = [...new Set(all.map((s) => s.dorm).filter(Boolean))].sort();
  const deactivated = all.length - activeOnes.length;

  const pager = usePager(list, `${q}|${dormFilter}|${status}`);
  const exportCsv = () => download("/admin/students/export", "dormfix-students.csv").catch((e) => toast(e.message));
  if (loading) return <Loading />;

  const saved = (message) => {
    setEditing(null);
    toast(message);
    reload();
  };

  return (
    <>
      <PageHead title="Students" sub="Resident accounts, room assignments and request history."
                action={<button className="btn sec" onClick={exportCsv}><Icon name="download" />Export CSV</button>} />
      <ErrorBox error={error} />
      <div className="stack">
        <div className="grid4">
          <Stat label="Residents" value={activeOnes.length} note={deactivated ? `${deactivated} deactivated` : "Active student accounts"} />
          <Stat label="Dormitories" value={dorms.length} note={dorms.map((d) => `Dorm ${d}`).join(" · ") || "—"} />
          <Stat label="Students reporting" value={all.filter((s) => s.totalRequests > 0).length} note="Have at least one request" />
          <Stat label="Student reports" value={all.reduce((x, s) => x + s.totalRequests, 0)} note="All time" />
        </div>
        <div className="card">
          <h3>Resident directory</h3>
          <p className="cs">
            {list.length} {status === "off" ? "deactivated " : status === "active" ? "active " : ""}student {list.length === 1 ? "account" : "accounts"} shown
          </p>
          <div className="toolbar">
            <input className="search" placeholder="Search student, email or room…" value={q} onChange={(e) => setQ(e.target.value)}
                   aria-label="Search students" />
            <select className="search" style={{ flex: "0 0 auto", width: "auto", minWidth: 120, margin: 0 }} aria-label="Dormitory filter"
                    value={dormFilter} onChange={(e) => setDormFilter(e.target.value)}>
              <option value="all">All dorms</option>
              {dorms.map((d) => <option key={d} value={d}>Dorm {d}</option>)}
            </select>
            <select className="search" style={{ flex: "0 0 auto", width: "auto", minWidth: 150, margin: 0 }} aria-label="Account status filter"
                    value={status} onChange={(e) => setStatus(e.target.value)}>
              <option value="active">Active accounts</option>
              <option value="off">Deactivated accounts</option>
              <option value="all">All accounts</option>
            </select>
          </div>
          {list.length ? (
            <div className="scroll">
              <table className="tbl">
                <thead><tr><th>STUDENT / EMAIL</th><th>DORM / ROOM / REQUESTS</th><th>ACTIONS</th></tr></thead>
                <tbody>
                  {pager.items.map((s) => (
                    <tr key={s.id} className={s.active ? "" : "off"}>
                      <td className="main">
                        <div className="t1">{s.fullName}{!s.active && <span className="pill off" style={{ marginLeft: 8 }}>Deactivated</span>}</div>
                        <div className="t2">{s.email}</div>
                      </td>
                      <td data-label="Dorm / room">
                        <div>Dorm {s.dorm} · {s.room}</div>
                        <div className="t2">{s.activeRequests} active · {s.totalRequests} total</div>
                      </td>
                      <td data-label="Actions">
                        <button className="btn ghost sm" onClick={() => navigate(`/requests?q=${encodeURIComponent(s.fullName)}`)}>
                          View history
                        </button>
                        <span aria-hidden="true"> · </span>
                        <button className="btn ghost sm" onClick={() => setEditing(s)}>Edit →</button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ) : <Empty title="No students found">Try another name, room or filter.</Empty>}
          <Pager pager={pager} noun="students" />
          <p className="cs" style={{ margin: "14px 0 0" }}>Deactivated accounts retain their request history.</p>
        </div>
      </div>
      {editing && <EditStudent student={editing} dorms={dorms} onClose={() => setEditing(null)} onSaved={saved} />}
    </>
  );
}
