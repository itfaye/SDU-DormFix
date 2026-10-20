import { useState } from "react";
import Icon from "../components/Icon.jsx";
import { ErrorBox, PageHead } from "../components/ui.jsx";
import { useAuth } from "../auth.jsx";
import { useToast } from "../toast.jsx";
import { api } from "../api.js";
import { CATEGORIES, ROLE } from "../constants.js";

export default function Profile() {
  const { user, setUser, logout } = useAuth();
  const toast = useToast();
  const [f, setF] = useState({ fullName: user.fullName, dorm: user.dorm || "", room: user.room || "" });
  const [error, setError] = useState("");
  const isStudent = user.role === "STUDENT";

  const save = async (e) => {
    e.preventDefault();
    setError("");
    try {
      setUser(await api("/auth/profile", { method: "PUT", body: f }));
      toast("Profile saved");
    } catch (err) {
      setError(err.message);
    }
  };

  return (
    <>
      <PageHead title="Profile" sub={isStudent ? "Your details are added to new requests automatically." : "Your account details."} />
      <div className="grid2">
        <form className="card" onSubmit={save}>
          <h3>Personal information</h3>
          <p className="cs">Only you and the dormitory office can see this</p>
          <ErrorBox error={error} />
          <label className="fbox"><span>Full name</span>
            <input required maxLength={100} value={f.fullName} onChange={(e) => setF({ ...f, fullName: e.target.value })} />
          </label>
          {isStudent && (
            <div className="fgrid">
              <label className="fbox"><span>Dorm</span><input required maxLength={10} value={f.dorm} onChange={(e) => setF({ ...f, dorm: e.target.value })} /></label>
              <label className="fbox"><span>Room</span><input required maxLength={20} value={f.room} onChange={(e) => setF({ ...f, room: e.target.value })} /></label>
            </div>
          )}
          <button className="btn">Save changes</button>
        </form>
        <div className="card">
          <h3>Account</h3>
          <p className="cs">Signed in with your SDU account</p>
          <dl className="kv">
            <dt>Email</dt><dd>{user.email}</dd>
            <dt>Role</dt><dd>{ROLE[user.role]}</dd>
            {user.role === "WORKER" && <><dt>Specialty</dt><dd>{user.specialty}</dd>
              <dt>Categories</dt><dd>{[...user.categories].map((c) => CATEGORIES[c]?.name).join(", ")}</dd></>}
          </dl>
          <button className="btn sec" style={{ marginTop: 16 }} onClick={logout}><Icon name="out" />Sign out</button>
        </div>
      </div>
    </>
  );
}
