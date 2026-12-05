import { useEffect, useRef } from 'react';

/**
 * Calls {@code task} immediately and then every {@code intervalMs} while the tab is visible.
 * Stops when {@code enabled} is false or the component unmounts.
 */
export function usePolling(
  task: () => Promise<void> | void,
  intervalMs: number,
  enabled = true,
): void {
  const saved = useRef(task);
  useEffect(() => {
    saved.current = task;
  }, [task]);

  useEffect(() => {
    if (!enabled) return undefined;
    const tick = () => {
      if (document.visibilityState === 'visible') {
        void saved.current();
      }
    };
    tick();
    const id = window.setInterval(tick, intervalMs);
    return () => {
      window.clearInterval(id);
    };
  }, [intervalMs, enabled]);
}
