'use client';

import { useCallback, useEffect, useState } from 'react';

const EVENT = 'pettis:theme';

/** Applies the theme and remembers it on this device (the key is also read by the small script in app/layout.js). */
function apply(dark) {
  document.documentElement.classList.toggle('dark', dark);
  try {
    localStorage.setItem('pettis_theme', dark ? 'dark' : 'light');
  } catch {
    // private browsing: the choice lasts until the page closes
  }
  window.dispatchEvent(new Event(EVENT));
}

/** { dark, toggle(event) }. Every switch on the page stays in step. */
export function useTheme() {
  const [dark, setDark] = useState(false);

  useEffect(() => {
    const read = () => setDark(document.documentElement.classList.contains('dark'));
    read();
    window.addEventListener(EVENT, read);
    return () => window.removeEventListener(EVENT, read);
  }, []);

  const toggle = useCallback((event) => {
    const next = !document.documentElement.classList.contains('dark');
    const still = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    if (!document.startViewTransition || still) {
      apply(next);
      return;
    }
    // The new theme opens like a circle from the button that was pressed
    const box = event.currentTarget.getBoundingClientRect();
    const x = box.left + box.width / 2;
    const y = box.top + box.height / 2;
    const radius = Math.hypot(Math.max(x, window.innerWidth - x), Math.max(y, window.innerHeight - y));
    document
      .startViewTransition(() => apply(next))
      .ready.then(() =>
        document.documentElement.animate(
          { clipPath: [`circle(0px at ${x}px ${y}px)`, `circle(${radius}px at ${x}px ${y}px)`] },
          { duration: 450, easing: 'ease-out', pseudoElement: '::view-transition-new(root)' }
        )
      )
      .catch(() => {});
  }, []);

  return { dark, toggle };
}
