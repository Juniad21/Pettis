// How many people are asking for help right now.
// Feature: Emergency SOS.
import { useEffect, useState } from 'react';
import { api } from '@/lib/api';

/**
 * The number of OPEN requests from other users, for the badge on "Community Board". One small count query, refreshed
 * when the page changes and every minute. Outside the SOS pages enabled is false and nothing is asked.
 */
export default function useOpenSosCount(enabled, pathname) {
  const [count, setCount] = useState(0);

  useEffect(() => {
    if (!enabled) return undefined;
    let cancelled = false;
    const load = () =>
      api('/api/sos/board?status=OPEN&size=1')
        .then((p) => !cancelled && setCount(p.totalElements))
        .catch(() => !cancelled && setCount(0));
    load();
    const timer = setInterval(load, 60000);
    return () => {
      cancelled = true;
      clearInterval(timer);
    };
  }, [enabled, pathname]);

  return count;
}
