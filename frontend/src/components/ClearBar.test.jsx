import { describe, expect, it, vi } from "vitest";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import ClearBar from "./ClearBar.jsx";

const setup = (ids = []) => {
  const fns = { onSelectedClear: vi.fn(), onDeleteSelected: vi.fn(), onDeleteAll: vi.fn() };
  render(<ClearBar selected={new Set(ids)} where="the chat of block A" {...fns} />);
  return fns;
};

describe("clear bar", () => {
  it("cannot delete a selection while nothing is ticked", () => {
    setup();
    expect(screen.getByRole("button", { name: "Delete selected" })).toBeDisabled();
  });

  it("asks before deleting and does nothing when the user says no", async () => {
    const user = userEvent.setup();
    const fns = setup([1, 2]);
    const confirm = vi.spyOn(window, "confirm").mockReturnValue(false);
    await user.click(screen.getByRole("button", { name: "Delete selected" }));
    await user.click(screen.getByRole("button", { name: "Delete all…" }));
    expect(confirm).toHaveBeenCalledTimes(2);
    expect(confirm.mock.calls[1][0]).toMatch(/ALL/);
    expect(fns.onDeleteSelected).not.toHaveBeenCalled();
    expect(fns.onDeleteAll).not.toHaveBeenCalled();
  });

  it("deletes after the user confirms", async () => {
    const user = userEvent.setup();
    const fns = setup([1]);
    vi.spyOn(window, "confirm").mockReturnValue(true);
    await user.click(screen.getByRole("button", { name: "Delete selected" }));
    await user.click(screen.getByRole("button", { name: "Delete all…" }));
    expect(fns.onDeleteSelected).toHaveBeenCalled();
    expect(fns.onDeleteAll).toHaveBeenCalled();
  });
});
