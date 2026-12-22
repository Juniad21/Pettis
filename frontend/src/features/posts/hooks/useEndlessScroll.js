// Loads more posts when the end of the feed comes near.
// Feature: Pet Posts.
'use client';

import { useCallback, useRef } from 'react';

/**
 * Returns a ref for an element at the end of the list. onMore is called when that element is less than 600 pixels
 * below the screen. The newest onMore is always used, and nothing happens while `enabled` is false.
 */
export default function useEndlessScroll(onMore, enabled) {
  const latest = useRef({ onMore, enabled });
  latest.current = { onMore, enabled };
  const watcher = useRef(null);

  return useCallback((node) => {
    watcher.current?.disconnect();
    if (!node) return;
    watcher.current = new IntersectionObserver(
      ([entry]) => entry.isIntersecting && latest.current.enabled && latest.current.onMore(),
      { rootMargin: '600px' }
    );
    watcher.current.observe(node);
  }, []);
}
