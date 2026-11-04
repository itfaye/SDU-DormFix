// Small wrapper around fetch that adds the JWT and turns API errors into exceptions.
const BASE = import.meta.env.VITE_API_URL || "";
const TOKEN_KEY = "dormfix_token";


/** An error answer of the API. `fields` maps request fields to messages, so a form can show them next to the input. */
export class ApiError extends Error {
  constructor(message, status, fields) {
    super(message);
    this.status = status;
    this.fields = fields || {};
  }
}

let token = localStorage.getItem(TOKEN_KEY);

export function setToken(value) {
  token = value;
  if (value) localStorage.setItem(TOKEN_KEY, value);
  else localStorage.removeItem(TOKEN_KEY);
}

export function hasToken() {
  return !!token;
}

export async function api(path, { method = "GET", body } = {}) {
  const headers = {};
  if (body !== undefined) headers["Content-Type"] = "application/json";
  if (token) headers.Authorization = `Bearer ${token}`;

  let res;
  try {
    res = await fetch(`${BASE}/api${path}`, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
  } catch {
    throw new Error("Can't reach the server. Is the backend running?");
  }

  if (res.status === 401 && token) {
    setToken(null);
    window.dispatchEvent(new Event("dormfix:logout"));
  }
  if (!res.ok) {
    let message = `Request failed (${res.status})`;
    let fields;
    try {
      const data = await res.json();
      if (data.message) message = data.message;
      fields = data.fieldErrors;
    } catch {
      /* not JSON */
    }
    throw new ApiError(message, res.status, fields);
  }
  if (res.status === 204) return null;
  const type = res.headers.get("content-type") || "";
  return type.includes("application/json") ? res.json() : res.text();
}

/** Downloads a file (e.g. the CSV report) with the auth header. */
export async function download(path, filename) {
  const res = await fetch(`${BASE}/api${path}`, {
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  });
  if (!res.ok) throw new Error("Download failed");
  const blob = await res.blob();
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

/** Uploads photos (multipart) and returns their URLs. */
export async function uploadFiles(files) {
  const form = new FormData();
  for (const f of files) form.append("files", f);
  const headers = token ? { Authorization: `Bearer ${token}` } : {};
  let res;
  try {
    res = await fetch(`${BASE}/api/uploads`, { method: "POST", headers, body: form });
  } catch {
    throw new Error("Can't reach the server. Is the backend running?");
  }
  if (!res.ok) {
    let message = `Upload failed (${res.status})`;
    try {
      const data = await res.json();
      if (data.message) message = data.message;
    } catch { /* not JSON */ }
    throw new Error(message);
  }
  return res.json();
}

/** Full URL for a photo returned by the backend (e.g. "/uploads/xyz.jpg"). */
export function fileUrl(path) {
  return `${BASE}${path}`;
}
