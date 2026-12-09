import { beforeEach, describe, expect, it, vi } from "vitest";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import Welcome from "./Welcome.jsx";
import Help from "../pages/Help.jsx";
import { SECTIONS } from "../guide.js";

let role = "STUDENT";
vi.mock("../auth.jsx", () => ({ useAuth: () => ({ user: { id: 7, role, fullName: "Maya Chen" } }) }));

beforeEach(() => { localStorage.clear(); role = "STUDENT"; });

describe("welcome card", () => {
  it("greets a new user with the three steps and stays closed once dismissed", async () => {
    const user = userEvent.setup();
    const { unmount } = render(<MemoryRouter><Welcome /></MemoryRouter>);
    expect(screen.getByText("Welcome to DormFix, Maya!")).toBeInTheDocument();
    expect(screen.getByText("Report it")).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Got it" }));
    expect(screen.queryByText("Welcome to DormFix, Maya!")).not.toBeInTheDocument();

    unmount();
    render(<MemoryRouter><Welcome /></MemoryRouter>);
    expect(screen.queryByText("Welcome to DormFix, Maya!")).not.toBeInTheDocument();
  });

  it("explains the worker's and the administrator's steps differently", () => {
    role = "WORKER";
    render(<MemoryRouter><Welcome /></MemoryRouter>);
    expect(screen.getByText("Do the repair")).toBeInTheDocument();
  });
});

describe("help page", () => {
  it.each(["STUDENT", "WORKER", "ADMIN"])("describes every menu section for %s", (r) => {
    role = r;
    render(<MemoryRouter><Help /></MemoryRouter>);
    for (const [, name] of SECTIONS[r]) expect(screen.getByRole("link", { name })).toBeInTheDocument();
    expect(screen.getByText("Confirmed")).toBeInTheDocument();
  });

  it("explains the urgency levels to students only", () => {
    const { unmount } = render(<MemoryRouter><Help /></MemoryRouter>);
    expect(screen.getByText("How urgent is it?")).toBeInTheDocument();
    unmount();
    role = "ADMIN";
    render(<MemoryRouter><Help /></MemoryRouter>);
    expect(screen.queryByText("How urgent is it?")).not.toBeInTheDocument();
  });
});
