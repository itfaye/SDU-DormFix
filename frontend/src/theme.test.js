import { describe, expect, it } from "vitest";
import { applyTheme, getTheme, setTheme } from "./theme.js";

describe("theme", () => {
  it("follows the system until the user chooses", () => {
    expect(getTheme()).toBe("auto");
    applyTheme();
    expect(document.documentElement.dataset.theme).toBeUndefined();
  });

  it("remembers a dark or light choice and applies it to the page", () => {
    setTheme("dark");
    expect(getTheme()).toBe("dark");
    expect(document.documentElement.dataset.theme).toBe("dark");
    setTheme("light");
    expect(document.documentElement.dataset.theme).toBe("light");
  });

  it("goes back to automatic and forgets the choice", () => {
    setTheme("dark");
    setTheme("auto");
    expect(getTheme()).toBe("auto");
    expect(localStorage.getItem("dormfix_theme")).toBeNull();
    expect(document.documentElement.dataset.theme).toBeUndefined();
  });

  it("ignores a value it does not know", () => {
    localStorage.setItem("dormfix_theme", "purple");
    expect(getTheme()).toBe("auto");
  });
});
