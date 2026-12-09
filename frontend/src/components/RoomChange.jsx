import { useState } from "react";
import { DormField, RoomField } from "./LocationFields.jsx";
import { ErrorBox } from "./ui.jsx";
import { useApi } from "../hooks.js";
import { useToast } from "../toast.jsx";
import { api } from "../api.js";
import { BLOCKS_FOR } from "../rooms.js";
import { fmtTime } from "../constants.js";

const STATUS = { PENDING: "Waiting for the dormitory office", APPROVED: "Approved", REJECTED: "Declined", CANCELLED: "Withdrawn" };

/**
 * A student's room: shown as it is, and changed by sending a request that the dormitory office approves.
 * Only the blocks meant for the student's gender can be chosen.
 */
export default function RoomChange({ user }) {
  const toast = useToast();
  const mine = useApi("/room-change");
  const [form, setForm] = useState({ dorm: "", room: "" });
  const [open, setOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [fields, setFields] = useState({});
  const blocks = BLOCKS_FOR[user.gender] || ["A", "B", "C", "D"];
  const latest = mine.data?.[0];
  const pending = latest?.status === "PENDING" ? latest : null;

  const send = async (e) => {
    e.preventDefault();
    setBusy(true);
    setError("");
    setFields({});
    try {
      await api("/room-change", { method: "POST", body: form });
      toast("Request sent to the dormitory office");
      setOpen(false);
      setForm({ dorm: "", room: "" });
      mine.reload();
    } catch (err) {
      const fe = err.fields || {};
      setFields(fe);
      setError(Object.keys(fe).length ? "" : err.message);
    } finally {
      setBusy(false);
    }
  };

  const withdraw = async () => {
    try {
      await api(`/room-change/${pending.id}`, { method: "DELETE" });
      mine.reload();
    } catch (err) {
      toast(err.message);
    }
  };

  return (
    <div className="roomcard">
      <span className="lbl">Your room</span>
      <p className="roomnow"><b>Block {user.dorm} · Room {user.room}</b></p>
      {pending ? (
        <div className="banner info">
          <b>Move to block {pending.toDorm}, room {pending.toRoom}</b>
          <p>{STATUS.PENDING}. Your room changes once the office approves it.</p>
          <button type="button" className="btn sec sm" onClick={withdraw}>Withdraw request</button>
        </div>
      ) : open ? (
        <form onSubmit={send}>
          <ErrorBox error={error} />
          <div className="fgrid">
            <DormField label="New block" blocks={blocks} value={form.dorm} onChange={(v) => setForm({ ...form, dorm: v })} error={fields.dorm} />
            <RoomField living label="New room" value={form.room} onChange={(v) => setForm({ ...form, room: v })} error={fields.room} />
          </div>
          <p className="cs" style={{ margin: "0 0 10px" }}>
            {user.gender === "FEMALE" ? "Blocks A and B are for women." : user.gender === "MALE" ? "Blocks C and D are for men." : ""}{" "}
            The move happens only after the dormitory office approves it.
          </p>
          <div style={{ display: "flex", gap: 8 }}>
            <button className="btn" disabled={busy}>{busy ? "Sending…" : "Send request"}</button>
            <button type="button" className="btn sec" onClick={() => setOpen(false)}>Cancel</button>
          </div>
        </form>
      ) : (
        <>
          <button type="button" className="btn sec sm" onClick={() => setOpen(true)}>Request a room change</button>
          {latest && latest.status !== "CANCELLED" && (
            <p className="note" style={{ marginTop: 8 }}>
              Last request: block {latest.toDorm}, room {latest.toRoom}: {STATUS[latest.status].toLowerCase()}
              {latest.decidedAt ? ` (${fmtTime(latest.decidedAt)})` : ""}.
            </p>
          )}
        </>
      )}
    </div>
  );
}
