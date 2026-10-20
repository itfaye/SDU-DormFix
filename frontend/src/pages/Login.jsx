import { useState } from "react";
import { useNavigate } from "react-router-dom";
import Icon from "../components/Icon.jsx";
import { ErrorBox } from "../components/ui.jsx";
import { useAuth } from "../auth.jsx";
import campus from "../assets/campus.jpg";

const DEMO = {
  STUDENT: "maya.chen@sdu.edu.kz",
  WORKER: "priya.nair@sdu.edu.kz",
  ADMIN: "admin@sdu.edu.kz",
};

export default function Login() {
  const { login, register } = useAuth();
  const navigate = useNavigate();
  const [mode, setMode] = useState("login");
  const [role, setRole] = useState("STUDENT");
  const [form, setForm] = useState({ email: "", password: "", fullName: "", dorm: "", room: "" });
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value });

  const submit = async (e) => {
    e.preventDefault();
    setBusy(true);
    setError("");
    try {
      if (mode === "login") await login(form.email, form.password);
      else await register(form);
      navigate("/dashboard");
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const fillDemo = () => setForm({ ...form, email: DEMO[role], password: "password123" });

  return (
    <div className="login">
      <div className="login-top">
        <div className="logo"><Icon name="wrench" />SDU DormFix</div>
        <span style={{ fontSize: 13, color: "var(--ink-2)" }}>Need help? +7 727 307 9565</span>
      </div>
      <div className="login-grid">
        <section className="hero" style={{ backgroundImage: `url(${campus})` }}>
          <small>SDU UNIVERSITY · DORMITORY SERVICES</small>
          <h2>A better place<br />to call home.</h2>
          <p>Report an issue. Book a specialist. Talk to your neighbours.</p>
          <div className="sec"><Icon name="shield" />One secure workspace for our campus community.</div>
        </section>

        <form className="signin" onSubmit={submit}>
          <h1>{mode === "login" ? "Welcome back" : "Create your account"}</h1>
          <p className="sub">
            {mode === "login" ? "Sign in with your university account." : "For SDU students living in the dormitory."}
          </p>

          {mode === "login" && (
            <div className="roletabs" role="group" aria-label="Role">
              {[["STUDENT", "Student"], ["WORKER", "Worker"], ["ADMIN", "Administrator"]].map(([k, v]) => (
                <button key={k} type="button" aria-pressed={role === k} onClick={() => setRole(k)}>{v}</button>
              ))}
            </div>
          )}

          <ErrorBox error={error} />

          {mode === "register" && (
            <label className="fbox"><span>Full name</span>
              <input required value={form.fullName} onChange={set("fullName")} autoComplete="name" />
            </label>
          )}
          <label className="fbox"><span>University email</span>
            <input type="email" required value={form.email} onChange={set("email")}
                   placeholder={DEMO[role]} autoComplete="username" />
          </label>
          <label className="fbox"><span>Password</span>
            <input type="password" required minLength={mode === "register" ? 6 : undefined}
                   value={form.password} onChange={set("password")}
                   autoComplete={mode === "login" ? "current-password" : "new-password"} />
          </label>
          {mode === "register" && (
            <div className="fgrid">
              <label className="fbox"><span>Dorm</span><input required value={form.dorm} onChange={set("dorm")} placeholder="A" /></label>
              <label className="fbox"><span>Room</span><input required value={form.room} onChange={set("room")} placeholder="214" /></label>
            </div>
          )}

          <button className="btn block" disabled={busy}>
            <Icon name="arrow" />{busy ? "Please wait…" : mode === "login" ? "Sign in" : "Create account"}
          </button>

          <p className="authswitch">
            {mode === "login" ? "New student? " : "Already have an account? "}
            <button type="button" className="linkbtn" onClick={() => { setMode(mode === "login" ? "register" : "login"); setError(""); }}>
              {mode === "login" ? "Create an account" : "Sign in"}
            </button>
          </p>

          {mode === "login" && (
            <div className="demo">
              Demo account for this role: <b>{DEMO[role]}</b> / <b>password123</b>{" "}
              <button type="button" onClick={fillDemo}>Fill in</button>
            </div>
          )}
          <p className="fine">Access is provided by SDU University. Workers and administrators get their accounts from the dormitory office.</p>
        </form>
      </div>
      <div className="login-foot"><span>© 2026 SDU DormFix</span><span>Privacy · Help</span></div>
    </div>
  );
}
