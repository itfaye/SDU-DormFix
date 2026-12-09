import { describe, expect, it, vi } from "vitest";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import RequestPicker from "./RequestPicker.jsx";

const requests = [
  { id: 1, number: "#1001", title: "Radiator not heating", status: "CONFIRMED" },
  { id: 2, number: "#1002", title: "Door lock", status: "NEW" },
  { id: 3, number: "#1003", title: "No Wi-Fi", status: "IN_PROGRESS" },
];

describe("request picker", () => {
  it("lists open requests first and finds one by search", async () => {
    const user = userEvent.setup();
    const onChange = vi.fn();
    render(<RequestPicker requests={requests} value="" onChange={onChange} />);
    await user.click(screen.getByRole("button", { name: "+ Link a request" }));
    const items = screen.getAllByRole("button").filter((b) => b.textContent.startsWith("#"));
    expect(items[0].textContent).toContain("#1002");
    expect(items[2].textContent).toContain("#1001");

    await user.type(screen.getByLabelText("Search requests"), "wi-fi");
    expect(screen.getAllByRole("button").filter((b) => b.textContent.startsWith("#"))).toHaveLength(1);
    await user.click(screen.getByText("No Wi-Fi"));
    expect(onChange).toHaveBeenCalledWith("3");
  });

  it("shows the choice as a chip that can be removed", async () => {
    const user = userEvent.setup();
    const onChange = vi.fn();
    render(<RequestPicker requests={requests} value="2" onChange={onChange} />);
    expect(screen.getByText(/#1002 · Door lock/)).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Remove linked request" }));
    expect(onChange).toHaveBeenCalledWith("");
  });
});
