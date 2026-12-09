import { describe, expect, it, vi } from "vitest";
import { act, render, renderHook, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { PAGE_SIZE, Pager, usePager } from "./Pager.jsx";
import { ErrorBox, FieldError, Modal } from "./ui.jsx";

const items = (n) => Array.from({ length: n }, (_, i) => i + 1);

describe("usePager", () => {
  it("shows 10 items per page (SRS NFR-PERF-03)", () => {
    const { result } = renderHook(() => usePager(items(45)));
    expect(PAGE_SIZE).toBe(10);
    expect(result.current.items).toHaveLength(10);
    expect(result.current.pages).toBe(5);
    expect([result.current.from, result.current.to, result.current.total]).toEqual([1, 10, 45]);
  });

  it("moves between pages and shows the short last page", () => {
    const { result } = renderHook(() => usePager(items(45)));
    act(() => result.current.setPage(5));
    expect(result.current.items).toEqual([41, 42, 43, 44, 45]);
    expect([result.current.from, result.current.to]).toEqual([41, 45]);
  });

  it("starts again on page 1 when a filter changes", () => {
    const { result, rerender } = renderHook(({ key }) => usePager(items(45), key), { initialProps: { key: "a" } });
    act(() => result.current.setPage(2));
    expect(result.current.page).toBe(2);
    rerender({ key: "b" });
    expect(result.current.page).toBe(1);
  });

  it("stays on a valid page when the list shrinks, and copes with an empty list", () => {
    const { result, rerender } = renderHook(({ n }) => usePager(items(n)), { initialProps: { n: 45 } });
    act(() => result.current.setPage(5));
    rerender({ n: 10 });
    expect(result.current.page).toBe(1);
    rerender({ n: 0 });
    expect([result.current.pages, result.current.from, result.current.to]).toEqual([1, 0, 0]);
  });
});

describe("<Pager>", () => {
  const Harness = ({ n }) => {
    const pager = usePager(items(n));
    return <Pager pager={pager} noun="requests" />;
  };

  it("is hidden while everything fits on one page", () => {
    const { container } = render(<Harness n={10} />);
    expect(container).toBeEmptyDOMElement();
  });

  it("shows the range and lets the user go forward and back", async () => {
    window.scrollTo = vi.fn();
    const user = userEvent.setup();
    render(<Harness n={45} />);
    expect(screen.getByText("Showing 1–10 of 45 requests")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Previous" })).toBeDisabled();

    await user.click(screen.getByRole("button", { name: "Next page" }));
    expect(screen.getByText("Showing 11–20 of 45 requests")).toBeInTheDocument();
    expect(screen.getByText("Page 2 of 5")).toBeInTheDocument();

    for (let i = 0; i < 3; i++) await user.click(screen.getByRole("button", { name: "Next page" }));
    expect(screen.getByRole("button", { name: "Next page" })).toBeDisabled();
    await user.click(screen.getByRole("button", { name: "Previous" }));
    expect(screen.getByText("Page 4 of 5")).toBeInTheDocument();
  });
});

describe("<Modal>", () => {
  it("is a labelled dialog that shows its content", () => {
    render(<Modal title="Edit student" sub="Maya Chen" onClose={() => {}}><p>Form</p></Modal>);
    expect(screen.getByRole("dialog", { name: "Edit student" })).toBeInTheDocument();
    expect(screen.getByText("Maya Chen")).toBeInTheDocument();
    expect(screen.getByText("Form")).toBeInTheDocument();
  });

  it("closes with the × button and with the Escape key", async () => {
    const onClose = vi.fn();
    const user = userEvent.setup();
    render(<Modal title="Edit" onClose={onClose}>x</Modal>);
    await user.click(screen.getByRole("button", { name: "Close" }));
    expect(onClose).toHaveBeenCalledTimes(1);
    await user.keyboard("{Escape}");
    expect(onClose).toHaveBeenCalledTimes(2);
  });
});

describe("error messages", () => {
  it("shows a field error as an alert next to the field", () => {
    render(<FieldError error="This password is too easy to guess." />);
    expect(screen.getByRole("alert")).toHaveTextContent("too easy to guess");
  });

  it("shows nothing when there is no error", () => {
    const { container } = render(<><FieldError error={null} /><ErrorBox error="" /></>);
    expect(container).toBeEmptyDOMElement();
  });

  it("shows the page-level error box", () => {
    render(<ErrorBox error="Can't reach the server." />);
    expect(screen.getByText("Can't reach the server.")).toBeInTheDocument();
  });
});
