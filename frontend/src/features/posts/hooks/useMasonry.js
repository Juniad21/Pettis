// Puts the posts in as many columns as fit.
// Feature: Pet Posts.
'use client';

import { useCallback, useMemo, useRef, useState } from 'react';

const COLUMN = 400; // pixels, the narrowest a post may be
const GAP = 16;

/** A rough height in "lines". It only has to be good enough to keep the columns equally long. */
function weigh(post) {
  const photo = post.media?.length ? 16 : 0;
  const words = Math.min(6, Math.ceil(post.caption.length / 48));
  const tags = post.tags?.length ? 2 : 0;
  return 8 + photo + words + tags;
}

/**
 * const { ref, columns } = useMasonry(posts): put ref on the box, then draw each list of columns under each other.
 * Every post goes to the column that is shortest so far. New posts are added at the end, so loading more never moves
 * a post that is already on the screen. CSS grid cannot do this without leaving holes below short posts.
 */
export default function useMasonry(posts) {
  const [count, setCount] = useState(1);
  const watcher = useRef(null);

  // A ref function runs when the box appears and disappears, also after the loading screen
  const ref = useCallback((node) => {
    watcher.current?.disconnect();
    if (!node) return;
    watcher.current = new ResizeObserver(([entry]) => {
      setCount(Math.max(1, Math.min(3, Math.floor((entry.contentRect.width + GAP) / (COLUMN + GAP)))));
    });
    watcher.current.observe(node);
  }, []);

  const columns = useMemo(() => {
    const result = Array.from({ length: count }, () => ({ height: 0, posts: [] }));
    for (const post of posts) {
      const shortest = result.reduce((a, b) => (b.height < a.height ? b : a));
      shortest.posts.push(post);
      shortest.height += weigh(post);
    }
    return result.map((c) => c.posts);
  }, [posts, count]);

  return { ref, columns };
}
