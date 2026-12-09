import { describe, expect, it, vi } from "vitest";
import { render, screen } from "@testing-library/react";
import Moderation, { CHANNEL, reasonLabel } from "./Moderation.jsx";

const rows = [
  { id: 3, userId: 8, userName: "Maya Chen", userRole: "STUDENT", userRoom: "A-214", channel: "CHAT", text: "bad words here", reason: "word filter", createdAt: new Date().toISOString() },
  { id: 2, userId: 8, userName: "Maya Chen", userRole: "STUDENT", userRoom: "A-214", channel: "DIRECT", text: "you loser", reason: "AI: insult", createdAt: "2026-01-01T10:00:00Z" },
  { id: 1, userId: 5, userName: "Priya Nair", userRole: "WORKER", userRoom: null, channel: "COMMENT", text: "rude comment", reason: "word filter", createdAt: "2026-01-01T09:00:00Z" },
];

vi.mock("../../toast.jsx", () => ({ useToast: () => () => {} }));
vi.mock("../../auth.jsx", () => ({ useAuth: () => ({ user: { role: "ADMIN", fullName: "Dana Lee" } }) }));
vi.mock("../../hooks.js", () => ({ useApi: () => ({ data: rows, error: "", loading: false, reload: () => {} }) }));

describe("Chat moderation page", () => {
  it("lists the refused messages with author, place and reason", () => {
    render(<Moderation />);
    expect(screen.getByText("bad words here")).toBeInTheDocument();
    expect(screen.getByText("Priya Nair")).toBeInTheDocument();
    expect(screen.getAllByText("Student · Room A-214")).toHaveLength(2);
    expect(screen.getByText("Dorm chat")).toBeInTheDocument();
    expect(screen.getByText("Private chat")).toBeInTheDocument();
    expect(screen.getByText("Request comment")).toBeInTheDocument();
    expect(screen.getByText("AI check · insult")).toBeInTheDocument();
  });

  it("counts the refusals: all, last 24 hours and repeat offenders", () => {
    const { container } = render(<Moderation />);
    const stats = [...container.querySelectorAll(".stat")].map((el) => [el.querySelector("span").textContent, el.querySelector("b").textContent]);
    expect(stats).toEqual([["Refused messages", "3"], ["Last 24 hours", "1"], ["Repeat offenders", "0"]]);
  });

  it("names the places and the reasons in plain words", () => {
    expect(CHANNEL.CHAT).toBe("Dorm chat");
    expect(reasonLabel("word filter")).toBe("Word filter");
    expect(reasonLabel("AI: threat")).toBe("AI check · threat");
    expect(reasonLabel("something else")).toBe("something else");
  });
});
