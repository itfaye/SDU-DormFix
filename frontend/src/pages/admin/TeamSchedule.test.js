import { describe, expect, it } from "vitest";
import { untilText } from "./TeamSchedule.jsx";

describe("untilText", () => {
  it("says how long until the next visit", () => {
    expect(untilText(null)).toBe("");
    expect(untilText(0)).toBe("now");
    expect(untilText(45)).toBe("in 45 min");
    expect(untilText(60)).toBe("in 1 h");
    expect(untilText(135)).toBe("in 2 h 15 min");
    expect(untilText(3 * 24 * 60)).toBe("in 3 days");
  });
});
