import { useRef, useState } from "react";
import Icon from "./Icon.jsx";
import { fileUrl, uploadFiles } from "../api.js";

const MAX = 5;
const MAX_MB = 10;

/** The small previews of chosen photos, with a remove button on each. */
export function PhotoThumbs({ value, onChange }) {
  if (!value.length) return null;
  const remove = (url) => onChange(value.filter((u) => u !== url));
  return (
    <div style={{ display: "flex", flexWrap: "wrap", gap: 8, marginBottom: 10 }}>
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
    </div>
  );
}

/** Pick, upload and preview up to 5 photos. With `thumbsAbove` the previews are drawn by the caller (above the text box). */
export default function PhotoPicker({ value, onChange, thumbsAbove = false }) {
  const inputRef = useRef(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const [drag, setDrag] = useState(false);

  const pick = () => inputRef.current?.click();

  const handle = async (files) => {
    files = files.filter((f) => f.type.startsWith("image/"));
    if (!files.length) return;
    if (files.some((f) => f.size > MAX_MB * 1024 * 1024)) {
      setError(`Each photo must be under ${MAX_MB} MB`);
      return;
    }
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

  const onFiles = (e) => {
    const files = Array.from(e.target.files || []);
    e.target.value = "";
    handle(files);
  };

  const onDrop = (e) => {
    e.preventDefault();
    setDrag(false);
    if (value.length < MAX && !busy) handle(Array.from(e.dataTransfer.files || []));
  };

  return (
    <div>
      {!thumbsAbove && <PhotoThumbs value={value} onChange={onChange} />}
      {value.length < MAX && (
        <div role="button" tabIndex={0} onClick={busy ? undefined : pick}
             onKeyDown={(e) => { if (e.key === "Enter" || e.key === " ") { e.preventDefault(); pick(); } }}
             onDragOver={(e) => { e.preventDefault(); setDrag(true); }}
             onDragLeave={() => setDrag(false)} onDrop={onDrop}
             style={{
               display: "flex", flexDirection: "column", alignItems: "center", gap: 6, padding: "30px 16px",
               border: `1.5px dashed ${drag ? "var(--primary)" : "var(--line)"}`, borderRadius: 12,
               background: drag ? "var(--primary-soft)" : "var(--line-2)", color: "var(--primary)", cursor: busy ? "default" : "pointer", textAlign: "center",
             }}>
          <Icon name="upload" size={32} />
          <b style={{ fontSize: 13, fontWeight: 500 }}>{busy ? "Uploading…" : "Click to upload or drag photos here"}</b>
          <small style={{ fontSize: 11, color: "var(--ink-3)" }}>JPG, PNG, WEBP or GIF · Up to {MAX} photos · 10 MB each</small>
        </div>
      )}
      <input ref={inputRef} type="file" accept="image/*" multiple hidden onChange={onFiles} />
      {error && <p className="cs" style={{ color: "#c0392b" }}>{error}</p>}
    </div>
  );
}