import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { ErrorBox } from "../components/ui.jsx";
import { api } from "../api.js";

export default function ResetPassword() {
  const navigate = useNavigate();
  const token = new URLSearchParams(window.location.hash.replace("#", "?")).get("token") || "";
  const [password, setPassword] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [done, setDone] = useState(false);

  const submit = async (e) => {
    e.preventDefault();
    setBusy(true);
    setError("");
    try {
      await api("/auth/reset-password", { method: "POST", body: { token, newPassword: password } });
      setDone(true);
      setTimeout(() => navigate("/login"), 2000);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  if (!token) {
    return (
      <div className="login">
        <div className="login-grid">
          <form className="signin">
            <h1>Invalid link</h1>
            <p className="sub">This reset link is missing its token.</p>
          </form>
        </div>
      </div>
    );
  }

  return (
    <div className="login">
      <div className="login-grid">
        <form className="signin" onSubmit={submit}>
          <h1>Set a new password</h1>
          {done ? (
            <p className="sub">Password updated. Redirecting to sign in…</p>
          ) : (
            <>
              <ErrorBox error={error} />
              <label className="fbox"><span>New password</span>
                <input type="password" required minLength={6} value={password}
                       onChange={(e) => setPassword(e.target.value)} autoFocus />
              </label>
              <button className="btn block" disabled={busy}>{busy ? "Saving…" : "Reset password"}</button>
            </>
          )}
        </form>
      </div>
    </div>
  );
}