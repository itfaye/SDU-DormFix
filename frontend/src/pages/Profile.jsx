import { useState } from "react";
import { DormField, RoomField } from "../components/LocationFields.jsx";
import Icon from "../components/Icon.jsx";
import { ErrorBox, FieldError, PageHead, Segmented } from "../components/ui.jsx";
import RoomChange from "../components/RoomChange.jsx";
import { BLOCKS_FOR, GENDER } from "../rooms.js";
import { useAuth } from "../auth.jsx";
import { useToast } from "../toast.jsx";
import { api, setToken } from "../api.js";
import { CATEGORIES, ROLE } from "../constants.js";

export default function Profile() {
  const { user, setUser, logout } = useAuth();
  const toast = useToast();
  const [f, setF] = useState({ fullName: user.fullName, dorm: user.dorm || "", room: user.room || "", gender: user.gender || "", phone: user.phone || "" });
  const [error, setError] = useState("");
  const [fields, setFields] = useState({});
  const isStudent = user.role === "STUDENT";

  const save = async (e) => {
    e.preventDefault();
    setError("");
    setFields({});
    try {
      setUser(await api("/auth/profile", { method: "PUT", body: f }));
      toast("Profile saved");
    } catch (err) {
      const fe = err.fields || {};
      setFields(fe);
      setError(Object.keys(fe).length ? "" : err.message);
    }
  };

  return (
    <>
      <PageHead title="Profile" sub={isStudent ? "Your phone and room are added to new requests automatically." : "Your account details."} />
      <div className="grid2">
        <form className="card" onSubmit={save}>
          <h3>Personal information</h3>
          <p className="cs">Only you and the dormitory office can see this</p>
          <ErrorBox error={error} />
          <label className={`fbox ${fields.fullName ? "bad" : ""}`}><span>Full name</span>
            <input required maxLength={100} value={f.fullName} onChange={(e) => setF({ ...f, fullName: e.target.value })} />
            <FieldError error={fields.fullName} />
          </label>
          {isStudent && user.dorm && <RoomChange user={user} />}
          {isStudent && !user.dorm && (
            <>
              <div className={`fbox ${fields.gender ? "bad" : ""}`}><span>I am</span>
                <Segmented options={GENDER} value={f.gender || ""} onChange={(g) => setF({ ...f, gender: g, dorm: BLOCKS_FOR[g].includes(f.dorm) ? f.dorm : "" })} />
                <FieldError error={fields.gender} />
              </div>
              <div className="fgrid">
                <DormField label="Block" blocks={f.gender ? BLOCKS_FOR[f.gender] : []} value={f.dorm} onChange={(v) => setF({ ...f, dorm: v })} error={fields.dorm} />
                <RoomField living value={f.room} onChange={(v) => setF({ ...f, room: v })} error={fields.room} />
              </div>
            </>
          )}
          {user.role !== "ADMIN" && (
            <label className={`fbox ${fields.phone ? "bad" : ""}`}><span>Phone (optional)</span>
              <input type="tel" maxLength={20} placeholder="+7 701 555 0214" value={f.phone}
                     onChange={(e) => setF({ ...f, phone: e.target.value })} />
              <i className="hint">{isStudent ? "Your repair specialist sees it on the request." : "Students and the office can reach you on it."}</i>
              <FieldError error={fields.phone} />
            </label>
          )}
          <button className="btn">Save changes</button>
        </form>
        <div className="card">
          <h3>Account</h3>
          <p className="cs">Signed in with your SDU account</p>
          <dl className="kv">
            <dt>Email</dt><dd>{user.email}</dd>
            <dt>Role</dt><dd>{ROLE[user.role]}</dd>
            {user.role === "STUDENT" && user.gender && <><dt>Gender</dt><dd>{GENDER[user.gender]}</dd></>}
            {user.role === "WORKER" && <><dt>Specialty</dt><dd>{user.specialty}</dd>
              <dt>Categories</dt><dd>{[...user.categories].map((c) => CATEGORIES[c]?.name).join(", ")}</dd></>}
          </dl>
          <button className="btn sec" style={{ marginTop: 16 }} onClick={logout}><Icon name="out" />Sign out</button>
        </div>
        <ChangePassword />
      </div>
    </>
  );
}

/** Change your own password. Other devices are signed out; this one stays signed in with a fresh token. */
function ChangePassword() {
  const { setUser } = useAuth();
  const toast = useToast();
  const [f, setF] = useState({ currentPassword: "", newPassword: "" });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [fields, setFields] = useState({});

  const submit = async (e) => {
    e.preventDefault();
    setBusy(true);
    setError("");
    setFields({});
    try {
      const res = await api("/auth/change-password", { method: "POST", body: f });
      setToken(res.token);
      setUser(res.user);
      setF({ currentPassword: "", newPassword: "" });
      toast("Password changed. Other devices were signed out");
    } catch (err) {
      const fe = err.fields || {};
      setFields(fe);
      setError(Object.keys(fe).length ? "" : err.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <form className="card" onSubmit={submit}>
      <h3>Change password</h3>
      <p className="cs">Signed in with your SDU ID? That password is kept by SDU, change it on the SDU portal.</p>
      <ErrorBox error={error} />
      <label className={`fbox ${fields.currentPassword ? "bad" : ""}`}><span>Current password</span>
        <input type="password" required autoComplete="current-password" value={f.currentPassword}
               onChange={(e) => setF({ ...f, currentPassword: e.target.value })} />
        <FieldError error={fields.currentPassword} />
      </label>
      <label className={`fbox ${fields.newPassword ? "bad" : ""}`}><span>New password</span>
        <input type="password" required minLength={8} autoComplete="new-password" value={f.newPassword}
               onChange={(e) => setF({ ...f, newPassword: e.target.value })} />
        {!fields.newPassword && <i className="hint">At least 8 characters, not a common password.</i>}
        <FieldError error={fields.newPassword} />
      </label>
      <button className="btn" disabled={busy}>{busy ? "Saving…" : "Change password"}</button>
    </form>
  );
}
