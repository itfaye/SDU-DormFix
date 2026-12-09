import { useEffect, useRef, useState } from "react";

/** Administrators: find a student by name, e-mail or room and start a conversation. Shows a short scrolling list while typing. */
export default function StudentPicker({ students, onPick }) {
  const [q, setQ] = useState("");
  const [open, setOpen] = useState(false);
  const box = useRef(null);

  useEffect(() => {
    const away = (e) => { if (box.current && !box.current.contains(e.target)) setOpen(false); };
    document.addEventListener("mousedown", away);
    return () => document.removeEventListener("mousedown", away);
  }, []);

  const needle = q.trim().toLowerCase();
  const room = (s) => (s.dorm ? `Dorm ${s.dorm} / ${s.room}` : "room not set");
  const shown = students
    .filter((s) => !needle || `${s.fullName} ${s.email || ""} ${s.dorm || ""} ${s.room || ""}`.toLowerCase().includes(needle))
    .slice(0, 50);

  const pick = (s) => { onPick(String(s.id)); setQ(""); setOpen(false); };

  return (
    <div className="spick" ref={box}>
      <input className="search" style={{ margin: 0 }} placeholder="Find a student to message…" value={q}
             aria-label="Find a student to message" autoComplete="off"
             onFocus={() => setOpen(true)} onChange={(e) => { setQ(e.target.value); setOpen(true); }}
             onKeyDown={(e) => { if (e.key === "Escape") setOpen(false); if (e.key === "Enter" && shown[0]) { e.preventDefault(); pick(shown[0]); } }} />
      {open && (
        <div className="spanel" role="listbox" aria-label="Students">
          {shown.map((s) => (
            <button key={s.id} type="button" role="option" onClick={() => pick(s)}>
              <b>{s.fullName}</b><small>{room(s)}</small>
            </button>
          ))}
          {shown.length === 0 && <p className="cs" style={{ margin: 8 }}>No student matches.</p>}
        </div>
      )}
    </div>
  );
}
