import { describe, expect, it, vi } from "vitest";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import StudentPicker from "./StudentPicker.jsx";

const students = [
  { id: 1, fullName: "Lina Park", dorm: "B", room: "203" },
  { id: 2, fullName: "Noah Kim", dorm: "C", room: "112" },
  { id: 3, fullName: "adil", dorm: "", room: "" },
];

describe("student picker", () => {
  it("finds a student by name and starts the conversation", async () => {
    const user = userEvent.setup();
    const onPick = vi.fn();
    render(<StudentPicker students={students} onPick={onPick} />);
    await user.type(screen.getByLabelText("Find a student to message"), "noa");
    expect(screen.queryByText("Lina Park")).not.toBeInTheDocument();
    await user.click(screen.getByText("Noah Kim"));
    expect(onPick).toHaveBeenCalledWith("2");
  });

  it("also searches by room and says when nobody matches", async () => {
    const user = userEvent.setup();
    render(<StudentPicker students={students} onPick={vi.fn()} />);
    await user.type(screen.getByLabelText("Find a student to message"), "203");
    expect(screen.getByText("Lina Park")).toBeInTheDocument();
    await user.clear(screen.getByLabelText("Find a student to message"));
    await user.type(screen.getByLabelText("Find a student to message"), "zzz");
    expect(screen.getByText("No student matches.")).toBeInTheDocument();
  });
});
