import { describe, expect, it } from "vitest";
import {
  ACTIVE, CATEGORIES, STATUS, STATUS_ORDER, fmtDay, fmtHours, fmtRating, fmtVisit, initials, parseDate, stars, ymd,
} from "./constants.js";

describe("request workflow constants", () => {
  it("lists the five statuses in lifecycle order", () => {
    expect(STATUS_ORDER).toEqual(["NEW", "ASSIGNED", "IN_PROGRESS", "COMPLETED", "CONFIRMED"]);
    STATUS_ORDER.forEach((s) => expect(STATUS[s].label).toBeTruthy());
  });

  it("treats only unfinished requests as active", () => {
    expect(ACTIVE).toEqual(["NEW", "ASSIGNED", "IN_PROGRESS"]);
  });

  it("knows the eight problem categories of the SRS", () => {
    expect(Object.keys(CATEGORIES)).toHaveLength(8);
  });
});

describe("dates", () => {
  it("parses and formats a plain date without time zone shifts", () => {
    const d = parseDate("2026-11-16");
    expect([d.getFullYear(), d.getMonth(), d.getDate()]).toEqual([2026, 10, 16]);
    expect(ymd(d)).toBe("2026-11-16");
  });

  it("shows a day as weekday, date and month", () => {
    expect(fmtDay("2026-11-16")).toBe("Mon, 16 Nov");
  });

  it("shows the booked visit or says that no time is set", () => {
    expect(fmtVisit({ visitDate: "2026-11-16", visitHour: 9 })).toBe("Mon, 16 Nov, 09:00");
    expect(fmtVisit({ visitDate: null })).toBe("Time not set");
  });
});

describe("small formatters", () => {
  it("takes up to two initials", () => {
    expect(initials("Maya Chen")).toBe("MC");
    expect(initials("  timur   abenov  ")).toBe("TA");
    expect(initials("Cher")).toBe("C");
  });

  it("draws filled and empty stars", () => {
    expect(stars(4)).toBe("★★★★☆");
    expect(stars(0)).toBe("☆☆☆☆☆");
  });

  it("formats repair time and rating, with a dash when there is no data", () => {
    expect(fmtHours(null)).toBe("—");
    expect(fmtHours(0.4)).toBe("<1 h");
    expect(fmtHours(7.6)).toBe("8 h");
    expect(fmtRating(null)).toBe("—");
    expect(fmtRating(4.25)).toBe("4.3 ★");
  });
});
