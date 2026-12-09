import { useState } from "react";
import { useApi } from "../hooks.js";
import { useToast } from "../toast.jsx";
import { api } from "../api.js";
import { INCIDENT_STATUS } from "../constants.js";

/**
 * Unresolved problems in the student's dormitory (a Wi-Fi outage on a floor, no heating...).
 * "I have this problem too" links the student to the problem instead of sending a duplicate request.
 * Shows nothing when there is nothing to report.
 */
export default function KnownProblems({ category = null }) {
  // with a category (Create Request): what looks like the same problem; without: every open problem of the dorm
  const { data, reload } = useApi(category ? `/known-problems/similar?category=${category}` : "/known-problems", { interval: 20000 });
  const toast = useToast();
  const [busy, setBusy] = useState(null);

  if (!data || data.length === 0) return null;

  const join = async (p) => {
    setBusy(p.id);
    try {
      await api(p.kind === "REQUEST" ? `/known-problems/requests/${p.id}/same` : `/known-problems/${p.id}/same`, { method: "POST" });
      toast(p.kind === "REQUEST" ? "Thanks! No new request is needed: we'll keep you updated." : `Thanks! We'll keep you updated on ${p.code}.`);
      reload();
    } catch (e) {
      toast(e.message);
    } finally {
      setBusy(null);
    }
  };

  return (
    <div className="card" aria-label="Known problems in your dorm">
      <h3>{category ? "Is this already reported?" : "Known problems in your dorm"}</h3>
      <p className="cs">
        Is your problem one of these? Tell us here instead of sending a new request: the team is already working on it,
        and you will get the updates.
      </p>
      <div className="linked">
        {data.map((p) => {
          const st = INCIDENT_STATUS[p.status];
          return (
            <div key={`${p.kind}-${p.id}`}>
              <span>
                <b>{p.kind === "REQUEST" ? p.title : `${p.code} · ${p.title}`}</b>{" "}
                <span className={`pill ${st.css}`}>{st.label}</span>
                <small>{p.location} · {p.affected} student{p.affected === 1 ? "" : "s"} affected{p.kind === "REQUEST" ? "" : ""}</small>
                {p.description && <small>{p.description}</small>}
              </span>
              {p.joined
                ? <span className="pill done" style={{ alignSelf: "center", whiteSpace: "nowrap" }}>✓ You reported this</span>
                : <button className="btn sec sm" style={{ alignSelf: "center", whiteSpace: "nowrap" }} disabled={busy === p.id}
                          onClick={() => join(p)}>I have this problem too</button>}
            </div>
          );
        })}
      </div>
    </div>
  );
}
