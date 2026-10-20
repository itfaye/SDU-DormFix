import { useEffect, useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import Icon from "../../components/Icon.jsx";
import { BackButton, ErrorBox, Loading, PageHead, Segmented } from "../../components/ui.jsx";
import { useApi } from "../../hooks.js";
import { useToast } from "../../toast.jsx";
import { api } from "../../api.js";
import { CATEGORIES, PRIORITY, STATUS } from "../../constants.js";

export default function NewIncident() {
  const navigate = useNavigate();
  const toast = useToast();
  const ids = useLocation().state?.ids || [];
  const requests = useApi("/requests");
  const workers = useApi("/workers");
  const [f, setF] = useState(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  const selected = (requests.data || []).filter((r) => ids.includes(r.id));

  useEffect(() => {
    if (f || !requests.data || !workers.data) return;
    const first = selected[0];
    const worker = first?.worker || workers.data.find((w) => first && w.categories.includes(first.category)) || workers.data[0];
    setF({
      title: first ? `${CATEGORIES[first.category]?.name} problem in Dorm ${first.dorm}` : "",
      location: first ? `Dorm ${first.dorm}` : "",
      description: "",
      workerId: worker?.id,
      priority: selected.some((r) => r.priority === "URGENT") ? "URGENT" : "HIGH",
    });
  }, [requests.data, workers.data]); // eslint-disable-line react-hooks/exhaustive-deps

  if (!f) return <Loading />;

  const create = async () => {
    setBusy(true);
    setError("");
    try {
      const inc = await api("/incidents", { method: "POST", body: { ...f, requestIds: ids } });
      toast(`${inc.code} created`);
      navigate("/incidents");
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <BackButton to="/requests" />
      <PageHead title="Group reports" sub="One incident, one worker, one fix for every linked report." />
      <div className="split">
        <div className="card">
          <h3>Incident details</h3>
          <p className="cs">Students keep their own reports; they're updated together</p>
          <ErrorBox error={error} />
          <label className="fbox"><span>Title *</span><input maxLength={120} value={f.title} onChange={(e) => setF({ ...f, title: e.target.value })} /></label>
          <label className="fbox"><span>Location *</span><input maxLength={120} value={f.location} placeholder="e.g. Dorm B · Floor 2" onChange={(e) => setF({ ...f, location: e.target.value })} /></label>
          <label className="fbox"><span>Likely cause</span>
            <textarea rows={2} maxLength={1000} placeholder="e.g. Second-floor access point is offline" value={f.description}
                      onChange={(e) => setF({ ...f, description: e.target.value })} />
          </label>
          <label className="fbox"><span>Worker</span>
            <select value={f.workerId} onChange={(e) => setF({ ...f, workerId: Number(e.target.value) })}>
              {(workers.data || []).map((w) => <option key={w.id} value={w.id}>{w.fullName} — {w.specialty}</option>)}
            </select>
          </label>
          <span className="lbl">Priority</span>
          <Segmented options={PRIORITY} value={f.priority} onChange={(priority) => setF({ ...f, priority })} />
          <div>
            <button className="btn" disabled={busy || !ids.length || !f.title.trim() || !f.location.trim()} onClick={create}>
              <Icon name="layers" />{busy ? "Creating…" : "Create incident"}
            </button>
          </div>
        </div>
        <div className="card">
          <h3>Selected reports</h3>
          <p className="cs">{selected.length} report{selected.length === 1 ? "" : "s"}</p>
          <div className="linked">
            {selected.map((r) => (
              <div key={r.id}><span>{r.number} · {r.title}<small>{r.reporterName} · Dorm {r.dorm} / {r.room} · {STATUS[r.status].label}</small></span></div>
            ))}
            {!selected.length && <p className="cs">Nothing selected. Go back and tick reports in All Requests.</p>}
          </div>
        </div>
      </div>
    </>
  );
}
