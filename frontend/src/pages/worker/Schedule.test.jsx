import { beforeEach, describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { api } from "../../api.js";
import { MemoryRouter } from "react-router-dom";
import { Timeline, VisitCard, periodFor, stepAnchor } from "./Schedule.jsx";
import { ymd } from "../../constants.js";

vi.mock("../../api.js", () => ({ api: vi.fn(() => Promise.resolve({})), download: vi.fn() }));
beforeEach(() => api.mockClear());

const item = {
  id: 7, number: "REQ-7", title: "Desk is broken", description: "Leg came off", category: "FURNITURE", categoryLabel: "Furniture",
  priority: "HIGH", status: "ASSIGNED", date: "2026-12-10", hour: 14, endHour: 15, dorm: "A", room: "203", floor: 2,
  placeType: "Living room", address: "Dorm A · Floor 2 · Room 203 (Living room)", reporterName: "Aigul", reporterPhone: "+7 700 000 00 00",
  incidentCode: null, comments: ["Aigul: knock twice"],
};

describe("schedule periods", () => {
  it("a week runs Monday to Sunday", () => {
    const { from, to } = periodFor("week", new Date(2026, 11, 10)); // Thursday
    expect(ymd(from)).toBe("2026-12-07");
    expect(ymd(to)).toBe("2026-12-13");
  });
  it("a month covers whole weeks", () => {
    const { from, to } = periodFor("month", new Date(2026, 11, 10));
    expect(ymd(from)).toBe("2026-11-30");
    expect(ymd(to)).toBe("2027-01-03");
  });
  it("steps by the view", () => {
    expect(ymd(stepAnchor("day", new Date(2026, 11, 10), 1))).toBe("2026-12-11");
    expect(ymd(stepAnchor("week", new Date(2026, 11, 10), -1))).toBe("2026-12-03");
    expect(ymd(stepAnchor("month", new Date(2026, 11, 10), 1))).toBe("2027-01-01");
  });
});

describe("visit card", () => {
  it("shows where first, then what, who and comments", () => {
    render(<MemoryRouter><VisitCard item={item} now={{ date: "2026-12-10", hour: 9 }} /></MemoryRouter>);
    expect(screen.getByText("Floor 2 · Room 203")).toBeTruthy();
    expect(screen.getByLabelText("Dorm A · Floor 2 · Room 203 (Living room)")).toBeTruthy();
    expect(screen.getByText("Desk is broken")).toBeTruthy();
    expect(screen.getByText("Leg came off")).toBeTruthy();
    expect(screen.getByText(/Aigul: knock twice/)).toBeTruthy();
    expect(screen.getByText("Assigned")).toBeTruthy();
    expect(screen.queryByText("Now")).toBeNull();
  });
  it("marks the visit that is under way", () => {
    render(<MemoryRouter><VisitCard item={item} now={{ date: "2026-12-10", hour: 14 }} /></MemoryRouter>);
    expect(screen.getByText("Now")).toBeTruthy();
  });
});

describe("timeline", () => {
  it("puts the visit at its hour and shows the rest as free", () => {
    render(<MemoryRouter><Timeline date="2026-12-10" items={[item]} now={{ date: "2026-12-10", hour: 9 }} /></MemoryRouter>);
    expect(screen.getByText("14:00")).toBeTruthy();
    expect(screen.getByText("Desk is broken")).toBeTruthy();
    expect(screen.getByText("Lunch break")).toBeTruthy();
    expect(screen.getAllByText("Free").length).toBe(7);
  });
});

describe("visit actions", () => {
  const view = (extra = {}, onChange = vi.fn()) => render(
    <MemoryRouter><VisitCard item={{ ...item, ...extra }} now={{ date: "2026-12-10", hour: 9 }} onChange={onChange} /></MemoryRouter>);

  it("starts the visit", async () => {
    const onChange = vi.fn();
    view({}, onChange);
    fireEvent.click(screen.getByText("Start visit"));
    await waitFor(() => expect(onChange).toHaveBeenCalled());
    expect(api).toHaveBeenCalledWith("/requests/7/status", { method: "PATCH", body: { status: "IN_PROGRESS" } });
  });

  it("asks for a reason before telling the office", async () => {
    const onChange = vi.fn();
    view({}, onChange);
    fireEvent.click(screen.getByText("Can't come"));
    const send = screen.getByText("Tell the office");
    expect(send.disabled).toBe(true);
    fireEvent.change(screen.getByPlaceholderText(/another call/), { target: { value: "Sick" } });
    fireEvent.click(send);
    await waitFor(() => expect(onChange).toHaveBeenCalled());
    expect(api).toHaveBeenCalledWith("/requests/7/decline-visit", { method: "POST", body: { reason: "Sick" } });
  });

  it("offers neither action once the work has started", () => {
    view({ status: "IN_PROGRESS" });
    expect(screen.queryByText("Start visit")).toBeNull();
    expect(screen.queryByText("Can't come")).toBeNull();
    expect(screen.getByText("Finish task")).toBeTruthy();
  });
});
