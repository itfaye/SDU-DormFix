import { FieldError } from "./ui.jsx";
import { DORMS, cleanRoom, describeRoom, roomError } from "../rooms.js";

/** Dormitory A, B, C or D. */
export function DormField({ value, onChange, error, label = "Dorm", required = true, blocks = DORMS }) {
  return (
    <label className={`fbox ${error ? "bad" : ""}`}><span>{label}</span>
      <select required={required} value={value} onChange={(e) => onChange(e.target.value)}>
        <option value="">Choose…</option>
        {blocks.map((d) => <option key={d} value={d}>Dorm {d}</option>)}
      </select>
      <FieldError error={error} />
    </label>
  );
}

/**
 * A three-digit room number. Letters cannot be typed. It shows the floor and the kind of room as soon as the number is
 * complete and a message when it is not a real room. `living` is for a student's own room (01-24 on a floor).
 */
export function RoomField({ value, onChange, error, living = false, label = "Room", required = true }) {
  const problem = value.length === 3 ? roomError(value, { living }) : null;
  const shown = error || problem;
  const hint = !shown && value.length === 3 ? describeRoom(value) : "";
  return (
    <label className={`fbox ${shown ? "bad" : ""}`}><span>{label}</span>
      <input required={required} inputMode="numeric" autoComplete="off" maxLength={3} placeholder="214"
             pattern="[0-9]{3}" title="Three digits, for example 214"
             value={value} onChange={(e) => onChange(cleanRoom(e.target.value))} />
      {hint && <i className="hint">{hint}</i>}
      {!hint && !shown && <i className="hint">{living ? "Your living room, for example 214" : "Floor and place, for example 214 or 129"}</i>}
      <FieldError error={shown} />
    </label>
  );
}
