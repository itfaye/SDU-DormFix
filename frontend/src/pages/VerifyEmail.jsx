import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { api } from "../api.js";

/** The page the "confirm your e-mail" link opens. */
export default function VerifyEmail() {
  const token = new URLSearchParams(window.location.hash.replace("#", "?")).get("token") || "";
  const [state, setState] = useState(token ? "working" : "bad"); // working | ok | bad
  const [message, setMessage] = useState("");

  useEffect(() => {
    if (!token) return;
    api("/auth/verify-email", { method: "POST", body: { token } })
      .then(() => setState("ok"))
      .catch((e) => { setMessage(e.message); setState("bad"); });
  }, [token]);

  return (
    <div className="login">
      <div className="login-grid">
        <div className="signin">
          {state === "working" && <><h1>Confirming…</h1><p className="sub">One moment.</p></>}
          {state === "ok" && (
            <>
              <h1>E-mail confirmed</h1>
              <p className="sub">Your account is active. You can sign in now.</p>
              <Link className="btn block" to="/login" style={{ textDecoration: "none" }}>Sign in</Link>
            </>
          )}
          {state === "bad" && (
            <>
              <h1>Link not valid</h1>
              <p className="sub">{message || "This confirmation link is missing its token."} Sign in to get a new link.</p>
              <Link className="btn block" to="/login" style={{ textDecoration: "none" }}>Back to sign in</Link>
            </>
          )}
        </div>
      </div>
    </div>
  );
}
