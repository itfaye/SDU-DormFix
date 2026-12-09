import { useState } from "react";
import { Link } from "react-router-dom";
import { useAuth } from "../auth.jsx";
import { STEPS } from "../guide.js";

/** A short "how this works" card, shown on the dashboard until the user closes it. */
export function welcomeKey(user) { return `dormfix_welcome_${user.id}`; }

export default function Welcome() {
  const { user } = useAuth();
  const [hidden, setHidden] = useState(() => localStorage.getItem(welcomeKey(user)) === "off");
  if (hidden) return null;
  const close = () => { localStorage.setItem(welcomeKey(user), "off"); setHidden(true); };
  return (
    <section className="card welcome" aria-label="Welcome">
      <div className="welcome-head">
        <div>
          <h3>Welcome to DormFix, {user.fullName.split(" ")[0]}!</h3>
          <p className="cs">Here is how it works in three steps. The menu on the left has every section; hover over one to see what it does.</p>
        </div>
        <button type="button" className="btn sec sm" onClick={close}>Got it</button>
      </div>
      <ol className="gsteps">
        {STEPS[user.role].map(([n, t, d]) => (
          <li key={n}><span className="stepno">{n}</span><div><b>{t}</b><p>{d}</p></div></li>
        ))}
      </ol>
      <p className="note" style={{ margin: "12px 0 0" }}>
        Need more detail? Open <Link to="/help">How it works</Link> any time.
      </p>
    </section>
  );
}
