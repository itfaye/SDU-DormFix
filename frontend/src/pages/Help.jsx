import { Link } from "react-router-dom";
import { useAuth } from "../auth.jsx";
import { PageHead } from "../components/ui.jsx";
import Icon from "../components/Icon.jsx";
import { PRIORITY_HINT, SECTIONS, STATUSES, STEPS } from "../guide.js";
import { PRIORITY } from "../constants.js";
import { welcomeKey } from "../components/Welcome.jsx";
import { useNavigate } from "react-router-dom";

export default function Help() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const again = () => { localStorage.removeItem(welcomeKey(user)); navigate("/dashboard"); };
  return (
    <>
      <PageHead title="How it works" sub="What every section is for and how to use the main functions." />
      <div className="stack">
        <div className="card">
          <h3>The short version</h3>
          <ol className="gsteps">
            {STEPS[user.role].map(([n, t, d]) => (
              <li key={n}><span className="stepno">{n}</span><div><b>{t}</b><p>{d}</p></div></li>
            ))}
          </ol>
          <button type="button" className="btn sec sm" onClick={again}>Show the welcome card again</button>
        </div>

        <div className="card">
          <h3>Sections</h3>
          <p className="cs">Click a name to open it.</p>
          <dl className="helpgrid">
            {SECTIONS[user.role].map(([to, name, text]) => (
              <div key={to} className="helprow"><dt><Link to={to}>{name}</Link></dt><dd>{text}</dd></div>
            ))}
          </dl>
        </div>

        <div className="card">
          <h3>What the statuses mean</h3>
          <dl className="helpgrid">
            {STATUSES.map(([name, text]) => <div key={name} className="helprow"><dt>{name}</dt><dd>{text}</dd></div>)}
          </dl>
        </div>

        {user.role === "STUDENT" && (
          <div className="card">
            <h3>How urgent is it?</h3>
            <dl className="helpgrid">
              {Object.entries(PRIORITY).map(([k, v]) => <div key={k} className="helprow"><dt>{v}</dt><dd>{PRIORITY_HINT[k]}</dd></div>)}
            </dl>
          </div>
        )}

        <div className="banner warn">
          <b>Emergency?</b>
          <p>Gas smell, exposed wires, flooding or fire: call campus security first at +7 727 307 9565. Do not wait for a request update.</p>
        </div>
        {user.role === "STUDENT" && (
          <button className="btn" style={{ alignSelf: "flex-start" }} onClick={() => navigate("/requests/new")}>
            <Icon name="plus" />Create a request
          </button>
        )}
      </div>
    </>
  );
}
