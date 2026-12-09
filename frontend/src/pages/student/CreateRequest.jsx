import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { RoomField } from "../../components/LocationFields.jsx";
import { roomError } from "../../rooms.js";
import Icon from "../../components/Icon.jsx";
import { ErrorBox, FieldError, Loading, PageHead, Segmented, SlotPicker } from "../../components/ui.jsx";
import { useAuth } from "../../auth.jsx";
import { useApi } from "../../hooks.js";
import { useToast } from "../../toast.jsx";
import { api } from "../../api.js";
import { PRIORITY_HINT } from "../../guide.js";
import { CATEGORIES, PRIORITY, fmtDay, initials, pad, ymd } from "../../constants.js";
import PhotoPicker from "../../components/PhotoPicker.jsx";
import KnownProblems from "../../components/KnownProblems.jsx";

export default function CreateRequest() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const toast = useToast();
  const categories = useApi("/categories");
  const [f, setF] = useState({
    category: null, title: "", description: "", priority: "MEDIUM",
    dorm: user.dorm || "", room: user.room || "", when: "book", date: ymd(new Date()), hour: null,
    photos: [],
  });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [fields, setFields] = useState({});

  if (categories.loading) return <Loading />;
  const set = (patch) => setF((prev) => ({ ...prev, ...patch }));
  const worker = categories.data?.find((c) => c.id === f.category)?.worker;
  const booking = worker && f.when === "book";
  const valid = f.category && f.title.trim() && f.dorm && !roomError(f.room) && (!booking || f.hour != null);

  const submit = async () => {
    setBusy(true);
    setError("");
    setFields({});
    try {
      const created = await api("/requests", {
        method: "POST",
        body: {
          title: f.title, description: f.description, category: f.category, priority: f.priority,
          dorm: f.dorm, room: f.room, photoUrls: f.photos,
          ...(booking ? { workerId: worker.id, visitDate: f.date, visitHour: f.hour } : {}),
        },
      });
      toast(booking ? `Booked: ${fmtDay(f.date)}, ${pad(f.hour)}:00` : "Request submitted");
      navigate(`/requests/${created.id}`);
    } catch (e) {
      const f = e.fields || {};
      setFields(f);
      setError(Object.keys(f).length ? "" : e.message);
      if (booking) set({ hour: null }); // the slot may have just been taken
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHead title="Create Request" sub="Tell us what needs fixing and pick a time that suits you." />
      <div className="stack" style={{ marginBottom: 16 }}><KnownProblems category={f.category} /></div>
      <div className="split">
        <div className="card">
          <h3>Issue details</h3>
          <p className="cs">Fields marked * are required</p>
          <span className="lbl">Category *</span>
          <div className="catgrid">
            {(categories.data || []).map((c) => (
              <button key={c.id} type="button" className="cat" aria-pressed={f.category === c.id}
                      onClick={() => set({ category: c.id, hour: null, when: c.worker ? "book" : "later" })}>
                <Icon name={CATEGORIES[c.id]?.icon} />{CATEGORIES[c.id]?.name || c.name}
              </button>
            ))}
          </div>
          <label className={`fbox ${fields.title ? "bad" : ""}`}><span>Request title *</span>
            <input maxLength={120} placeholder="e.g. Radiator making a loud noise" value={f.title}
                   onChange={(e) => set({ title: e.target.value })} />
            <i className="hint">A short summary helps us find the right specialist.</i>
            <FieldError error={fields.title} />
          </label>
          <label className={`fbox ${fields.description ? "bad" : ""}`}><span>Description</span>
            <textarea rows={3} maxLength={2000} placeholder="What happened, when it started, anything you've already tried"
                      value={f.description} onChange={(e) => set({ description: e.target.value })} />
          </label>
          <div className="fgrid">
            <label className="fbox"><span>Dorm</span><input value={`Dorm ${f.dorm}`} readOnly aria-readonly="true" /></label>
            <RoomField label="Room *" value={f.room} onChange={(v) => set({ room: v })} error={fields.room} />
          </div>
          <p className="cs" style={{ margin: "-4px 0 8px" }}>
            Requests are for your own dorm. To report in another dorm, request a room change first.
          </p>
          <span className="lbl">Photos (optional)</span>
          <p className="cs" style={{ marginTop: 0 }}>A photo helps the specialist bring the right tools.</p>
          <PhotoPicker value={f.photos} onChange={(photos) => set({ photos })} />
          <span className="lbl">How urgent is it?</span>
          <Segmented options={PRIORITY} value={f.priority} onChange={(priority) => set({ priority })} />
          <p className="cs" style={{ margin: "6px 0 0" }}>{PRIORITY_HINT[f.priority]}</p>

          <h3 style={{ marginTop: 8 }}>Book a visit</h3>
          <p className="cs">Choose when the specialist should come to your room</p>
          {!f.category ? <p className="cs">Pick a category first.</p>
            : !worker ? (
              <div className="banner info"><p>Dormitory staff will review this request, assign the right person and agree a time with you.</p></div>
            ) : (
              <>
                <div className="who">
                  <div className="ava">{initials(worker.fullName)}</div>
                  <div><b>{worker.fullName}</b><small>{worker.specialty} · visits 09:00–18:00</small></div>
                </div>
                <Segmented options={{ book: "Pick a time", later: "Let staff schedule" }} value={f.when}
                           onChange={(when) => set({ when })} />
                {booking && (
                  <SlotPicker workerId={worker.id} date={f.date} hour={f.hour}
                              onDate={(date) => set({ date, hour: null })} onHour={(hour) => set({ hour })} />
                )}
              </>
            )}

          <div style={{ marginTop: 18 }}><ErrorBox error={error} /></div>
          <p className="cs" style={{ margin: "0 0 14px" }}>By submitting, you allow the maintenance team to contact you to arrange room access.</p>
          <div style={{ display: "flex", gap: 10, flexWrap: "wrap" }}>
            <button className="btn" disabled={!valid || busy} onClick={submit}>
              <Icon name="check" />
              {busy ? "Submitting…" : booking && f.hour != null ? `Book ${pad(f.hour)}:00 and submit` : "Submit request"}
            </button>
            <button className="btn sec" type="button" onClick={() => navigate(-1)}>Cancel</button>
          </div>
          {!valid && !busy && (
            <p className="note" role="status">To submit: {[
              !f.category && "choose a category",
              !f.title.trim() && "write a short title",
              !f.dorm && "choose your dorm",
              roomError(f.room) && "enter a valid room",
              booking && f.hour == null && "pick a time (or choose “Let staff schedule”)",
            ].filter(Boolean).join(", ")}.</p>
          )}
        </div>

        <div className="stack">
          <div className="card">
            <h3 style={{ marginBottom: 12 }}>What happens next?</h3>
            <ol className="next">
              <li>The specialist gets your booking<span>They see the issue, your room and the time you picked.</span></li>
              <li>You follow the repair<span>Status updates appear as the work moves on.</span></li>
              <li>You confirm the fix<span>Review the work and rate the service.</span></li>
            </ol>
          </div>
          <div className="banner warn">
            <b>For emergencies, call first</b>
            <p>Gas smell, exposed wires or flooding? Call campus security: +7 727 307 9565. Don't wait for a request update.</p>
          </div>
        </div>
      </div>
    </>
  );
}
