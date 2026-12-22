'use client';

import { Children, useCallback, useEffect, useRef, useState } from 'react';

/** The round previous and next buttons, also used by the photo and story viewers. */
export function SlideArrow({ back = false, className = '', ...props }) {
  return (
    <button
      type="button"
      className={`flex h-11 w-11 shrink-0 items-center justify-center rounded-full bg-white text-brand-800 shadow-card ring-1 ring-black/10 transition hover:bg-mint-100 disabled:opacity-40 ${className}`}
      {...props}
    >
      <svg viewBox="0 0 12 12" aria-hidden="true" className="h-4 w-4">
        <path
          d={back ? 'M8 2L4 6l4 4' : 'M4 2l4 4-4 4'}
          fill="none"
          stroke="currentColor"
          strokeWidth="1.8"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
      </svg>
    </button>
  );
}

/**
 * A row of cards you can slide: swipe on a phone, drag with the mouse, use the arrows, or move the slide bar below it.
 *   <SlideDeck title="Explore" slideClass="w-72">{cards}</SlideDeck>
 * slideClass sets the width of one card.
 */
export default function SlideDeck({ title, label, slideClass = 'w-72', children }) {
  const track = useRef(null);
  const drag = useRef(null); // { x, left, moved } while the mouse button is down
  const [bar, setBar] = useState({ value: 0, fits: true });
  const name = label || title || 'the cards';

  const measure = useCallback(() => {
    const el = track.current;
    if (!el) return;
    const max = el.scrollWidth - el.clientWidth;
    setBar({ value: max > 4 ? Math.round((el.scrollLeft / max) * 100) : 0, fits: max <= 4 });
  }, []);

  useEffect(() => {
    measure();
    const watcher = new ResizeObserver(measure);
    watcher.observe(track.current);
    return () => watcher.disconnect();
  }, [measure, children]);

  const step = (way) => track.current.scrollBy({ left: way * track.current.clientWidth * 0.8, behavior: 'smooth' });
  const slideTo = (value) => {
    const el = track.current;
    el.scrollTo({ left: ((el.scrollWidth - el.clientWidth) * value) / 100, behavior: 'instant' });
  };

  // Touch screens scroll by themselves. The functions below are only for dragging with a mouse.
  function startDrag(e) {
    drag.current = e.pointerType === 'mouse' && e.button === 0 ? { x: e.clientX, left: track.current.scrollLeft, moved: false } : null;
  }
  function moveDrag(e) {
    const d = drag.current;
    if (!d || e.buttons !== 1) return;
    if (Math.abs(e.clientX - d.x) > 6) d.moved = true;
    if (!d.moved) return;
    track.current.style.scrollSnapType = 'none'; // snapping would fight with the mouse
    track.current.scrollTo({ left: d.left - (e.clientX - d.x), behavior: 'instant' });
  }
  function endDrag() {
    track.current.style.scrollSnapType = '';
  }
  function ignoreClickAfterDrag(e) {
    if (drag.current?.moved) {
      e.preventDefault();
      e.stopPropagation();
    }
    drag.current = null;
  }

  return (
    <section aria-label={name} className="min-w-0">
      {(title || !bar.fits) && (
        <div className="mb-2 flex items-center justify-between gap-3">
          <h2 className="section-title">{title}</h2>
          {!bar.fits && (
            <div className="flex gap-2">
              <SlideArrow back aria-label="Slide back" disabled={bar.value <= 1} onClick={() => step(-1)} />
              <SlideArrow aria-label="Slide on" disabled={bar.value >= 99} onClick={() => step(1)} />
            </div>
          )}
        </div>
      )}
      <ul
        ref={track}
        onScroll={measure}
        onPointerDown={startDrag}
        onPointerMove={moveDrag}
        onPointerUp={endDrag}
        onPointerLeave={endDrag}
        onClickCapture={ignoreClickAfterDrag}
        onDragStart={(e) => e.preventDefault()}
        className={`no-scrollbar -mx-1 flex gap-4 overflow-x-auto px-1 py-2 ${
          bar.fits ? '' : 'cursor-grab snap-x snap-proximity active:cursor-grabbing'
        }`}
      >
        {Children.map(children, (child) => child && <li className={`shrink-0 snap-start ${slideClass}`}>{child}</li>)}
      </ul>
      {!bar.fits && (
        <input
          type="range"
          min="0"
          max="100"
          value={bar.value}
          onChange={(e) => slideTo(Number(e.target.value))}
          aria-label={`Slide through ${name}`}
          className="slide-bar mt-1 w-full"
        />
      )}
    </section>
  );
}
