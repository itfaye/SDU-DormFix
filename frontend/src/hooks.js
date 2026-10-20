import { useCallback, useEffect, useRef, useState } from "react";
import { api } from "./api.js";

/**
 * Loads data from the API. Pass `interval` (ms) to refresh it in the background.
 * Returns { data, error, loading, reload, setData }.
 */
export function useApi(path, { interval } = {}) {
  const [data, setData] = useState(null);
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(!!path);
  const alive = useRef(true);

  const load = useCallback(
    async (silent = false) => {
      if (!path) return;
      if (!silent) setLoading(true);
      try {
        const result = await api(path);
        if (alive.current) {
          setData(result);
          setError(null);
        }
      } catch (e) {
        if (alive.current) setError(e.message);
      } finally {
        if (alive.current) setLoading(false);
      }
    },
    [path]
  );

  useEffect(() => {
    alive.current = true;
    load();
    let timer;
    if (interval) timer = setInterval(() => load(true), interval);
    return () => {
      alive.current = false;
      clearInterval(timer);
    };
  }, [load, interval]);

  return { data, error, loading, reload: () => load(true), setData };
}
