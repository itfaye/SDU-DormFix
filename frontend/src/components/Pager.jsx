import { useEffect, useState } from "react";

/** SRS NFR-PERF-03: lists show 10 items per page. */
export const PAGE_SIZE = 10;

/**
 * Cuts a list into pages. Pass something that changes with every filter or search as `resetKey`,
 * so a new filter always starts on page 1. Call it before any early return (it is a hook).
 */
export function usePager(items, resetKey = "", size = PAGE_SIZE) {
  const [page, setPage] = useState(1);
  useEffect(() => { setPage(1); }, [resetKey]);
  const pages = Math.max(1, Math.ceil(items.length / size));
  const current = Math.min(page, pages);
  const start = (current - 1) * size;
  return {
    items: items.slice(start, start + size),
    page: current,
    pages,
    total: items.length,
    from: items.length ? start + 1 : 0,
    to: Math.min(start + size, items.length),
    size,
    setPage,
  };
}

/** "Showing 11–20 of 1010 requests" with Previous / Next. Nothing is shown while everything fits on one page. */
export function Pager({ pager, noun = "items" }) {
  if (pager.total <= pager.size) return null;
  const go = (p) => {
    pager.setPage(p);
    window.scrollTo({ top: 0, behavior: "smooth" });
  };
  return (
    <nav className="pager" aria-label="Pagination">
      <span>Showing {pager.from}–{pager.to} of {pager.total} {noun}</span>
      <span className="pager-btns">
        <button type="button" className="btn sec sm" disabled={pager.page <= 1} onClick={() => go(pager.page - 1)}>Previous</button>
        <span aria-live="polite">Page {pager.page} of {pager.pages}</span>
        <button type="button" className="btn sec sm" disabled={pager.page >= pager.pages} onClick={() => go(pager.page + 1)}>Next page</button>
      </span>
    </nav>
  );
}
