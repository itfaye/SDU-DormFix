export const CATEGORIES = {
  PLUMBING: { name: "Plumbing", icon: "drop" },
  ELECTRICITY: { name: "Electricity", icon: "bolt" },
  WIFI: { name: "Wi‑Fi", icon: "wifi" },
  FURNITURE: { name: "Furniture", icon: "box" },
  HEATING: { name: "Heating", icon: "flame" },
  CLEANING: { name: "Cleaning", icon: "spark" },
  DOORS: { name: "Doors & locks", icon: "door" },
  OTHER: { name: "Other", icon: "dots" },
};

export const STATUS = {
  NEW: { label: "New", css: "new", hint: "Student submits issue" },
  ASSIGNED: { label: "Assigned", css: "assigned", hint: "Worker and time booked" },
  IN_PROGRESS: { label: "In Progress", css: "progress", hint: "Worker starts solving" },
  COMPLETED: { label: "Completed", css: "completed", hint: "Worker finishes task" },
  CONFIRMED: { label: "Confirmed", css: "confirmed", hint: "Student confirms result" },
};
export const STATUS_ORDER = ["NEW", "ASSIGNED", "IN_PROGRESS", "COMPLETED", "CONFIRMED"];
export const ACTIVE = ["NEW", "ASSIGNED", "IN_PROGRESS"];

export const PRIORITY = { LOW: "Low", MEDIUM: "Medium", HIGH: "High", URGENT: "Urgent" };

export const ROLE = { STUDENT: "Student", WORKER: "Worker", ADMIN: "Administrator" };

export const INCIDENT_STATUS = {
  OPEN: { label: "Open", css: "open" },
  IN_PROGRESS: { label: "In Progress", css: "prog" },
  RESOLVED: { label: "Resolved", css: "done" },
};

// ---------- date helpers ----------
const MON = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];
const WD = ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"];
export const pad = (n) => String(n).padStart(2, "0");
export const ymd = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
export const parseDate = (s) => {
  const [y, m, d] = s.split("-").map(Number);
  return new Date(y, m - 1, d);
};
export const weekday = (d) => WD[d.getDay()];
export const month = (d) => MON[d.getMonth()];
export const fmtDay = (s) => {
  const d = typeof s === "string" ? parseDate(s) : s;
  return `${WD[d.getDay()]}, ${pad(d.getDate())} ${MON[d.getMonth()]}`;
};
export const fmtTime = (iso) => {
  const d = new Date(iso);
  return `${pad(d.getDate())} ${MON[d.getMonth()]} · ${pad(d.getHours())}:${pad(d.getMinutes())}`;
};
export const fmtShort = (iso) => {
  const d = new Date(iso);
  return `${pad(d.getDate())} ${MON[d.getMonth()]}`;
};
export const fmtVisit = (r) => (r.visitDate ? `${fmtDay(r.visitDate)}, ${pad(r.visitHour)}:00` : "Time not set");
export const nextDays = (n) =>
  Array.from({ length: n }, (_, i) => {
    const d = new Date();
    d.setDate(d.getDate() + i);
    return d;
  });
export const initials = (name = "?") =>
  name.trim().split(/\s+/).map((p) => p[0]).slice(0, 2).join("").toUpperCase();
export const greeting = () => {
  const h = new Date().getHours();
  return h < 12 ? "Good morning" : h < 18 ? "Good afternoon" : "Good evening";
};
export const stars = (n) => "★".repeat(n) + "☆".repeat(5 - n);
export const fmtHours = (h) => (h == null ? "—" : h < 1 ? "<1 h" : `${Math.round(h)} h`);
export const fmtRating = (r) => (r == null ? "—" : `${r.toFixed(1)} ★`);
