import { useEffect, useMemo, useRef, useState } from "react";
import { ACTIVE } from "../constants.js";

/**
 * Pick the request a message is about. A long list would be tiresome to scroll, so it is a button that opens a small
 * panel with a search box and a short scrolling list (open requests first). The choice shows as a removable chip.
 */
export default function RequestPicker({ requests, value, onChange }) {
  const [open, setOpen] = useState(false);
  const [q, setQ] = useState("");
  const box = useRef(null);

  useEffect(() => {
    if (!open) return undefined;
    const away = (e) => { if (box.current && !box.current.contains(e.target)) setOpen(false); };
    const esc = (e) => { if (e.key === "Escape") setOpen(false); };
    document.addEventListener("mousedown", away);
    document.addEventListener("keydown", esc);
    return () => { document.removeEventListener("mousedown", away); document.removeEventListener("keydown", esc); };
  }, [open]);

  const sorted = useMemo(() => [...requests].sort((a, b) => Number(ACTIVE.includes(b.status)) - Number(ACTIVE.includes(a.status))), [requests]);
  const needle = q.trim().toLowerCase();
  const shown = sorted.filter((r) => !needle || `${r.number} ${r.title}`.toLowerCase().includes(needle));
  const chosen = requests.find((r) => String(r.id) === String(value));

  const pick = (id) => { onChange(id ? String(id) : ""); setOpen(false); setQ(""); };

  return (
    <div className="rpick" ref={box}>
      {chosen ? (
        <span className="mchip rchip">
          {chosen.number} · {chosen.title}
          <button type="button" aria-label="Remove linked request" onClick={() => pick("")}>×</button>
        </span>
      ) : (
        <button type="button" className="btn ghost sm" aria-expanded={open} onClick={() => setOpen(!open)}>
          + Link a request
        </button>
      )}
      {open && (
        <div className="rpanel" role="dialog" aria-label="Choose a request">
          <input className="search" autoFocus placeholder="Search by number or title" value={q} aria-label="Search requests"
                 onChange={(e) => setQ(e.target.value)} />
          <div className="rlist">
            {shown.map((r) => (
              <button key={r.id} type="button" onClick={() => pick(r.id)}>
                <b>{r.number}</b> {r.title}
                <small>{ACTIVE.includes(r.status) ? "open" : "finished"}</small>
              </button>
            ))}
            {shown.length === 0 && <p className="cs" style={{ margin: 8 }}>{requests.length ? "Nothing matches." : "No requests yet."}</p>}
          </div>
        </div>
      )}
    </div>
  );
}
