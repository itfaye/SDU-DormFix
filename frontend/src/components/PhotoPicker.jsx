import { useRef, useState } from "react";
import Icon from "./Icon.jsx";
import { fileUrl, uploadFiles } from "../api.js";

const MAX = 5;

/** Pick, upload, preview and remove up to 5 photos. `value` is an array of already-uploaded URLs. */
export default function PhotoPicker({ value, onChange }) {
  const inputRef = useRef(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const pick = () => inputRef.current?.click();

  const onFiles = async (e) => {
    const files = Array.from(e.target.files || []);
    e.target.value = "";
    if (!files.length) return;
    if (value.length + files.length > MAX) {
      setError(`Up to ${MAX} photos`);
      return;
    }
    setBusy(true);
    setError("");
    try {
      const urls = await uploadFiles(files);
      onChange([...value, ...urls]);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const remove = (url) => onChange(value.filter((u) => u !== url));

  return (
    <div>
      <div style={{ display: "flex", flexWrap: "wrap", gap: 8, marginBottom: 8 }}>
        {value.map((url) => (
          <div key={url} style={{ position: "relative" }}>
            <img src={fileUrl(url)} alt="" style={{ width: 72, height: 72, objectFit: "cover", borderRadius: 8 }} />
            <button type="button" onClick={() => remove(url)} aria-label="Remove photo"
                    style={{
                      position: "absolute", top: -6, right: -6, width: 20, height: 20, borderRadius: "50%",
                      border: "none", background: "var(--ink)", color: "var(--bg)", cursor: "pointer", lineHeight: 1,
                    }}>×</button>
          </div>
        ))}
        {value.length < MAX && (
          <button type="button" className="btn sec sm" onClick={pick} disabled={busy}>
            <Icon name="camera" />{busy ? "Uploading…" : "Add photo"}
          </button>
        )}
      </div>
      <input ref={inputRef} type="file" accept="image/*" multiple hidden onChange={onFiles} />
      {error && <p className="cs" style={{ color: "#c0392b" }}>{error}</p>}
    </div>
  );
}