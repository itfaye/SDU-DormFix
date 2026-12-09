import { useApi } from "../hooks.js";
import { useToast } from "../toast.jsx";
import { api } from "../api.js";
import { fmtTime } from "../constants.js";

/** Administrators: room change requests waiting for a decision. Shows nothing when there are none. */
export default function RoomChangeInbox({ onDecided }) {
  const { data, reload } = useApi("/admin/room-changes", { interval: 30000 });
  const toast = useToast();
  const pending = (data || []).filter((r) => r.status === "PENDING");
  if (!pending.length) return null;

  const decide = async (r, what) => {
    try {
      await api(`/admin/room-changes/${r.id}/${what}`, { method: "POST" });
      toast(what === "approve" ? `${r.studentName} moved to ${r.toDorm}-${r.toRoom}` : "Request declined");
      reload();
      onDecided?.();
    } catch (e) {
      toast(e.message);
    }
  };

  return (
    <div className="card">
      <h3>Room change requests <span className="count" style={{ position: "static", marginLeft: 6 }}>{pending.length}</span></h3>
      <p className="cs">Students ask to move; the room changes only when you approve.</p>
      <div className="rcrows">
        {pending.map((r) => (
          <div key={r.id} className="rcrow">
            <div>
              <b>{r.studentName}</b>
              <span className="cs" style={{ margin: 0 }}> {r.fromDorm}-{r.fromRoom} → <b>{r.toDorm}-{r.toRoom}</b> · {fmtTime(r.createdAt)}</span>
            </div>
            <span style={{ display: "flex", gap: 8 }}>
              <button className="btn sm" onClick={() => decide(r, "approve")}>Approve</button>
              <button className="btn sec sm" onClick={() => decide(r, "reject")}>Decline</button>
            </span>
          </div>
        ))}
      </div>
    </div>
  );
}
