// Room numbers, the same rules as the backend (Locations.java).
// Three digits: the first is the floor (1-9), the last two are the place on that floor.
//   01-24 living rooms · 25-26 study rooms · 27-28 lounges · 29 the kitchen
export const DORMS = ["A", "B", "C", "D"];
/** Women live in blocks A and B, men in C and D (same rule as the backend). */
export const BLOCKS_FOR = { FEMALE: ["A", "B"], MALE: ["C", "D"] };
export const GENDER = { FEMALE: "Female", MALE: "Male" };
export const FIRST_FLOOR = 1;
export const LAST_FLOOR = 9;

export const ROOM_TYPES = { LIVING: "Living room", STUDY: "Study room", LOUNGE: "Lounge", KITCHEN: "Kitchen" };

/** Keeps only digits, at most three: what a room field accepts while typing. */
export const cleanRoom = (value) => String(value ?? "").replace(/\D/g, "").slice(0, 3);

/** Floor and kind of a complete, valid room number; null for anything else. */
export function roomInfo(value) {
  const r = String(value ?? "").trim();
  if (!/^\d{3}$/.test(r)) return null;
  const floor = Number(r[0]);
  const place = Number(r.slice(1));
  if (floor < FIRST_FLOOR || floor > LAST_FLOOR || place < 1 || place > 29) return null;
  const type = place <= 24 ? "LIVING" : place <= 26 ? "STUDY" : place <= 28 ? "LOUNGE" : "KITCHEN";
  return { floor, place, type, label: ROOM_TYPES[type] };
}

/** A message for a wrong room, or null when it is fine. `living` is for a student's own room. */
export function roomError(value, { living = false } = {}) {
  const r = String(value ?? "").trim();
  if (!/^\d{3}$/.test(r)) return "Enter the room as three digits, for example 214";
  const floor = Number(r[0]);
  const place = Number(r.slice(1));
  if (floor < FIRST_FLOOR || floor > LAST_FLOOR) return `There are floors 1 to ${LAST_FLOOR}, so the room starts with 1 to ${LAST_FLOOR}`;
  if (place < 1 || place > 29) return `Rooms on a floor end in 01 to 29, for example ${floor}05 or ${floor}29`;
  const info = roomInfo(r);
  if (living && info.type !== "LIVING") return `Students live in rooms ${floor}01 to ${floor}24. ${r} is a ${info.label.toLowerCase()}`;
  return null;
}

/** "Floor 2 · Living room" for a valid number. */
export const describeRoom = (value) => {
  const info = roomInfo(value);
  return info ? `Floor ${info.floor} · ${info.label}` : "";
};
