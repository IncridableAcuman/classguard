import { useEffect, useRef } from 'react';

/**
 * Calls run every ms milliseconds while the page is visible (classroom track C-6: live status), and once at once when
 * the page becomes visible again. 15 s for a room stays far below the 300 requests a minute of NFR-SEC-005.
 */
export function useEvery(ms: number, run: () => void, enabled = true) {
  const latest = useRef(run);
  useEffect(() => {
    latest.current = run;
  });
  useEffect(() => {
    if (!enabled) return undefined;
    const timer = window.setInterval(() => {
      if (document.visibilityState === 'visible') latest.current();
    }, ms);
    const onVisible = () => {
      if (document.visibilityState === 'visible') latest.current();
    };
    document.addEventListener('visibilitychange', onVisible);
    return () => {
      window.clearInterval(timer);
      document.removeEventListener('visibilitychange', onVisible);
    };
  }, [ms, enabled]);
}
