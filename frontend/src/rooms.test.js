import { describe, expect, it } from "vitest";
import { cleanRoom, describeRoom, roomError, roomInfo } from "./rooms.js";

describe("room numbers", () => {
  it("keeps only digits while typing, at most three", () => {
    expect(cleanRoom("a2b1c4")).toBe("214");
    expect(cleanRoom("21456")).toBe("214");
    expect(cleanRoom("--")).toBe("");
    expect(cleanRoom(null)).toBe("");
  });

  it("reads the floor and the kind of place from a number", () => {
    expect(roomInfo("101")).toMatchObject({ floor: 1, type: "LIVING" });
    expect(roomInfo("124")).toMatchObject({ floor: 1, type: "LIVING" });
    expect(roomInfo("125")).toMatchObject({ floor: 1, type: "STUDY" });
    expect(roomInfo("126").type).toBe("STUDY");
    expect(roomInfo("127")).toMatchObject({ type: "LOUNGE", label: "Lounge" });
    expect(roomInfo("128").type).toBe("LOUNGE");
    expect(roomInfo("129")).toMatchObject({ type: "KITCHEN", label: "Kitchen" });
    expect(roomInfo("929")).toMatchObject({ floor: 9, type: "KITCHEN" });
  });

  it("does not know rooms that do not exist", () => {
    for (const bad of ["", "1", "12", "1234", "abc", "2 4", "100", "130", "099", "001", "014", "-12", "1.5"]) {
      expect(roomInfo(bad)).toBeNull();
    }
  });

  it("describes a room for the hint under the field", () => {
    expect(describeRoom("214")).toBe("Floor 2 · Living room");
    expect(describeRoom("325")).toBe("Floor 3 · Study room");
    expect(describeRoom("21")).toBe("");
  });

  it("explains what is wrong", () => {
    expect(roomError("1")).toMatch(/three digits/);
    expect(roomError("abc")).toMatch(/three digits/);
    expect(roomError("014")).toMatch(/floors 1 to 9/);
    expect(roomError("130")).toMatch(/01 to 29/);
    expect(roomError("214")).toBeNull();
  });

  it("lets students live only in the 24 living rooms of a floor", () => {
    expect(roomError("224", { living: true })).toBeNull();
    expect(roomError("225", { living: true })).toMatch(/study room/);
    expect(roomError("227", { living: true })).toMatch(/lounge/);
    expect(roomError("229", { living: true })).toMatch(/kitchen/);
    expect(roomError("229")).toBeNull(); // a request may be about the kitchen
  });
});
