// Double tap on a photo to like it.
// Feature: Pet Posts.
'use client';

import { useRef, useState } from 'react';
import Emoji from '@/components/ui/Emoji';

const DOUBLE_TAP_MS = 320;
const SAME_PLACE_PX = 28;

/**
 * Wraps the photos of a post. Two quick taps in the same place call onLike, and a heart pops up where the finger was.
 * A swipe to the next photo, or a tap on a button or a video, is not counted. The heart button below the post does the
 * same, so nobody depends on this gesture.
 */
export default function LikeBurst({ onLike, children }) {
  const last = useRef(null);
  const down = useRef(null);
  const [heart, setHeart] = useState(null); // { x, y, id }

  function onPointerUp(e) {
    const from = down.current;
    down.current = null;
    if (!from || e.target.closest('button, a, video')) return;
    if (Math.hypot(e.clientX - from.x, e.clientY - from.y) > 10) return; // it was a swipe
    const tap = { x: e.clientX, y: e.clientY, time: Date.now() };
    const before = last.current;
    const isDouble =
      before && tap.time - before.time < DOUBLE_TAP_MS && Math.hypot(tap.x - before.x, tap.y - before.y) < SAME_PLACE_PX;
    last.current = isDouble ? null : tap;
    if (!isDouble) return;
    const box = e.currentTarget.getBoundingClientRect();
    setHeart({ x: tap.x - box.left, y: tap.y - box.top, id: tap.time });
    onLike();
  }

  return (
    <div
      className="relative"
      onPointerDown={(e) => {
        down.current = { x: e.clientX, y: e.clientY };
      }}
      onPointerUp={onPointerUp}
      onPointerCancel={() => {
        down.current = null;
      }}
    >
      {children}
      {heart && (
        <span
          key={heart.id}
          aria-hidden="true"
          className="pointer-events-none absolute z-10 -ml-12 -mt-12 animate-burst"
          style={{ left: heart.x, top: heart.y }}
          onAnimationEnd={() => setHeart(null)}
        >
          <Emoji name="heart" size={96} decorative className="drop-shadow-lg" />
        </span>
      )}
    </div>
  );
}
