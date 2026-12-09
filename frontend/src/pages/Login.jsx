import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { DormField, RoomField } from "../components/LocationFields.jsx";
import { BLOCKS_FOR, GENDER } from "../rooms.js";
import { Segmented } from "../components/ui.jsx";
import Icon from "../components/Icon.jsx";
import { ErrorBox, FieldError } from "../components/ui.jsx";
import { api } from "../api.js";
import { useAuth } from "../auth.jsx";
import campus from "../assets/campus.jpg";

// Passwords of SDU-ID accounts belong to the SDU portal, so they are also reset there.
const SDU_RESET_URL = "https://my.sdu.edu.kz/passwForgot/";

const DEMO = {
  STUDENT: "maya.chen@sdu.edu.kz",
  WORKER: "priya.nair@sdu.edu.kz",
  ADMIN: "admin@sdu.edu.kz",
};

export default function Login() {
  const { login, register, sduLogin, sduVerifyCode } = useAuth();
  const navigate = useNavigate();
  const [mode, setMode] = useState("login"); // login | register | verify-sent | sdu | sdu-code | sdu-forgot | forgot | forgot-sent
  const [role, setRole] = useState("STUDENT");
  const [form, setForm] = useState({ email: "", password: "", fullName: "", dorm: "", room: "", gender: "" });
  const [sdu, setSdu] = useState({ sduId: "", password: "", code: "" });
  const [pendingId, setPendingId] = useState(null);
  const [error, setError] = useState("");
  const [fields, setFields] = useState({}); // messages next to single inputs (registration)
  const [busy, setBusy] = useState(false);
  const [needsConfirm, setNeedsConfirm] = useState(false); // the account exists but its e-mail is not confirmed
  const [resent, setResent] = useState(false);

  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value });
  const setS = (k) => (e) => setSdu({ ...sdu, [k]: e.target.value });

  const submit = async (e) => {
    e.preventDefault();
    setBusy(true);
    setError("");
    setFields({});
    try {
      if (mode === "login") {
        await login(form.email, form.password);
        navigate("/dashboard");
      } else if (mode === "register") {
        const res = await register(form);
        if (res.status === "VERIFICATION_REQUIRED") {
          setResent(false);
          setMode("verify-sent");
        } else {
          navigate("/dashboard");
        }
      } else if (mode === "sdu") {
        const res = await sduLogin(sdu.sduId.trim(), sdu.password);
        if (res.status === "TWO_FACTOR_REQUIRED") {
          setPendingId(res.pendingId);
          setMode("sdu-code");
        } else {
          navigate("/dashboard");
        }
      } else if (mode === "sdu-code") {
        await sduVerifyCode(pendingId, sdu.code.trim());
        navigate("/dashboard");
      } else if (mode === "forgot") {
        await api("/auth/forgot-password", { method: "POST", body: { email: form.email } });
        setMode("forgot-sent");
      }
    } catch (err) {
      const f = err.fields || {};
      setFields(f);
      setError(Object.keys(f).length ? "" : err.message); // a message at a field replaces the box at the top
      setNeedsConfirm(mode === "login" && err.message.startsWith("Please confirm your e-mail"));
    } finally {
      setBusy(false);
    }
  };

  const resend = async () => {
    setBusy(true);
    try {
      await api("/auth/resend-verification", { method: "POST", body: { email: form.email } });
      setResent(true);
      setError("");
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const fillDemo = () => setForm({ ...form, email: DEMO[role], password: "password123" });

  const backToSdu = () => {
    setMode("sdu");
    setPendingId(null);
    setSdu({ ...sdu, code: "" });
    setError("");
  };

  return (
    <div className="login">
      <div className="login-top">
        <Link to="/" className="logo" aria-label="SDU DormFix home"><Icon name="wrench" />SDU DormFix</Link>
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
          {mode === "sdu-code" ? (
            <>
              <h1>Confirm it's you</h1>
              <p className="sub">We've sent a code to your SDU email. Enter it below.</p>
              <ErrorBox error={error} />
              <label className="fbox"><span>Confirmation code</span>
                <input required value={sdu.code} onChange={setS("code")} autoFocus
                       inputMode="numeric" autoComplete="one-time-code" />
              </label>
              <button className="btn block" disabled={busy}>
                <Icon name="arrow" />{busy ? "Checking…" : "Confirm"}
              </button>
              <p className="authswitch">
                <button type="button" className="linkbtn" onClick={backToSdu}>Back</button>
              </p>
            </>
          ) : mode === "verify-sent" ? (
            <>
              <h1>Check your e-mail</h1>
              <p className="sub">
                We sent a confirmation link to <b>{form.email}</b>. Open it to activate your account (valid for 24 hours).
                Check the spam folder too.
              </p>
              <ErrorBox error={error} />
              {resent && <p className="sub">Done. If that address is waiting for confirmation, a new link is on its way.</p>}
              <button type="button" className="btn sec block" onClick={resend} disabled={busy}>
                {busy ? "Sending…" : "Send the link again"}
              </button>
              <p className="authswitch">
                <button type="button" className="linkbtn" onClick={() => { setMode("login"); setError(""); }}>Back to sign in</button>
              </p>
            </>
          ) : mode === "sdu-forgot" ? (
            <>
              <h1>Reset your SDU password</h1>
              <p className="sub">
                Your SDU ID password is kept by the university, so it is reset on the SDU portal.
                It only takes a minute.
              </p>
              <ol className="next" style={{ marginBottom: 18 }}>
                <li>Open the SDU recovery page<span>The button below opens my.sdu.edu.kz in a new tab.</span></li>
                <li>Enter your SDU ID and the code from the picture<span>SDU uses it to check that you are a person.</span></li>
                <li>Follow the steps SDU sends you<span>You will be asked to choose a new password.</span></li>
                <li>Come back and sign in<span>Use your SDU ID and the new password.</span></li>
              </ol>
              <a className="btn block" href={SDU_RESET_URL} target="_blank" rel="noopener noreferrer"
                 style={{ textDecoration: "none" }}>
                <Icon name="link" />Open SDU password recovery
              </a>
              <p className="authswitch">
                <button type="button" className="linkbtn" onClick={() => { setMode("sdu"); setError(""); }}>
                  Back to SDU ID sign in
                </button>
              </p>
            </>
          ) : mode === "forgot" || mode === "forgot-sent" ? (
            <>
              <h1>Reset your password</h1>
              {mode === "forgot-sent" ? (
                <p className="sub">If that email is registered, we've sent a reset link to it. Check your inbox.</p>
              ) : (
                <>
                  <p className="sub">Enter your university email and we'll send you a reset link.</p>
                  <ErrorBox error={error} />
                  <label className="fbox"><span>University email</span>
                    <input type="email" required value={form.email} onChange={set("email")} autoFocus />
                  </label>
                  <button className="btn block" disabled={busy}>{busy ? "Sending…" : "Send reset link"}</button>
                </>
              )}
              <p className="authswitch">
                Sign in with your SDU ID? Your password is kept by SDU, so{" "}
                <button type="button" className="linkbtn" onClick={() => { setMode("sdu-forgot"); setError(""); }}>
                  reset it with SDU
                </button>.
              </p>
              <p className="authswitch">
                <button type="button" className="linkbtn" onClick={() => { setMode("login"); setError(""); }}>
                  Back to sign in
                </button>
              </p>
            </>
          ) : (
            <>
              <h1>{mode === "login" ? "Welcome back" : mode === "register" ? "Create your account" : "Sign in with SDU ID"}</h1>
              <p className="sub">
                {mode === "sdu"
                  ? "Use your my.sdu.edu.kz student ID and password."
                  : mode === "login" ? "Sign in with your university account." : "For SDU students living in the dormitory."}
              </p>

              {mode === "login" && (
                <div className="roletabs" role="group" aria-label="Role">
                  {[["STUDENT", "Student"], ["WORKER", "Worker"], ["ADMIN", "Administrator"]].map(([k, v]) => (
                    <button key={k} type="button" aria-pressed={role === k} onClick={() => setRole(k)}>{v}</button>
                  ))}
                </div>
              )}

              <ErrorBox error={error} />
              {needsConfirm && (
                <p className="authswitch" style={{ marginTop: -6 }}>
                  <button type="button" className="linkbtn" onClick={resend} disabled={busy}>Send the confirmation link again</button>
                  {resent && " · Sent, check your inbox."}
                </p>
              )}

              {mode === "register" && (
                <label className={`fbox ${fields.fullName ? "bad" : ""}`}><span>Full name</span>
                  <input required value={form.fullName} onChange={set("fullName")} autoComplete="name" />
                  <FieldError error={fields.fullName} />
                </label>
              )}

              {mode === "sdu" ? (
                <>
                  <label className="fbox"><span>SDU student ID</span>
                    <input required value={sdu.sduId} onChange={setS("sduId")} placeholder="250118024" autoFocus />
                  </label>
                  <label className="fbox"><span>Password</span>
                    <input type="password" required value={sdu.password} onChange={setS("password")}
                           autoComplete="current-password" />
                  </label>
                  <p className="authswitch" style={{ marginTop: -4 }}>
                    <button type="button" className="linkbtn" onClick={() => { setMode("sdu-forgot"); setError(""); }}>
                      Forgot your SDU password?
                    </button>
                  </p>
                </>
              ) : (
                <>
                  <label className={`fbox ${fields.email ? "bad" : ""}`}><span>University email</span>
                    <input type="email" required value={form.email} onChange={set("email")}
                           placeholder={DEMO[role]} autoComplete="username" />
                    <FieldError error={fields.email} />
                  </label>
                  <label className={`fbox ${fields.password ? "bad" : ""}`}><span>Password</span>
                    <input type="password" required minLength={mode === "register" ? 8 : undefined}
                           value={form.password} onChange={set("password")}
                           autoComplete={mode === "login" ? "current-password" : "new-password"} />
                    {mode === "register" && !fields.password && <i className="hint">At least 8 characters, not a common password.</i>}
                    <FieldError error={fields.password} />
                  </label>
                </>
              )}

              {mode === "login" && (
                <p className="authswitch" style={{ marginTop: -4 }}>
                  <button type="button" className="linkbtn" onClick={() => { setMode("forgot"); setError(""); }}>
                    Forgot password?
                  </button>
                </p>
              )}

              {mode === "register" && (
                <>
                <div className={`fbox ${fields.gender ? "bad" : ""}`}>
                  <span>I am *</span>
                  <Segmented options={GENDER} value={form.gender}
                             onChange={(g) => setForm({ ...form, gender: g, dorm: BLOCKS_FOR[g].includes(form.dorm) ? form.dorm : "" })} />
                  <i className="hint">{form.gender ? `Blocks ${BLOCKS_FOR[form.gender].join(" and ")} are for ${form.gender === "FEMALE" ? "women" : "men"}.` : "Women live in blocks A and B, men in C and D."}</i>
                  <FieldError error={fields.gender} />
                </div>
                <div className="fgrid">
                  <DormField value={form.dorm} onChange={(v) => setForm({ ...form, dorm: v })} error={fields.dorm}
                             blocks={form.gender ? BLOCKS_FOR[form.gender] : []} label="Block" />
                  <RoomField living value={form.room} onChange={(v) => setForm({ ...form, room: v })} error={fields.room} />
                </div>
                </>
              )}

              <button className="btn block" disabled={busy}>
                <Icon name="arrow" />{busy ? "Please wait…" : mode === "login" ? "Sign in" : mode === "register" ? "Create account" : "Continue"}
              </button>

              {mode === "login" && role === "STUDENT" && (
                <p className="authswitch">
                  <button type="button" className="linkbtn" onClick={() => { setMode("sdu"); setError(""); }}>
                    Sign in with SDU ID
                  </button>
                </p>
              )}
              {mode === "sdu" && (
                <p className="authswitch">
                  <button type="button" className="linkbtn" onClick={() => { setMode("login"); setError(""); }}>
                    Back to email sign in
                  </button>
                </p>
              )}

              {mode === "login" && role === "STUDENT" && (
                <p className="authswitch">
                  New student?{" "}
                  <button type="button" className="linkbtn" onClick={() => { setMode("register"); setError(""); }}>
                    Create an account
                  </button>
                </p>
              )}
              {mode === "register" && (
                <p className="authswitch">
                  Already have an account?{" "}
                  <button type="button" className="linkbtn" onClick={() => { setMode("login"); setError(""); }}>
                    Sign in
                  </button>
                </p>
              )}

              {mode === "login" && (
                <div className="demo">
                  Demo account for this role: <b>{DEMO[role]}</b> / <b>password123</b>{" "}
                  <button type="button" onClick={fillDemo}>Fill in</button>
                </div>
              )}
              <p className="fine">Access is provided by SDU University. Workers and administrators get their accounts from the dormitory office.</p>
            </>
          )}
        </form>
      </div>
      <div className="login-foot"><span>© 2026 SDU DormFix</span><span>Privacy · Help</span></div>
    </div>
  );
}