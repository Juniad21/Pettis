'use client';

import { useEffect, useRef } from 'react';
import { usePathname, useRouter } from 'next/navigation';
import { pathOf } from '@/components/nav/useNavigation';

const MIN_DISTANCE = 80; // pixels
const MAX_TIME = 600; // milliseconds
const BUSY = 'input, textarea, select, video, [role="dialog"], [data-modal], [data-no-swipe], .leaflet-container';

/** True when the finger is on something that moves sideways by itself, such as a slide deck or a row of photos. */
function slidesItself(node, stop) {
  for (let el = node; el && el !== stop; el = el.parentElement) {
    if (el.scrollWidth > el.clientWidth + 4 && /auto|scroll/.test(getComputedStyle(el).overflowX)) return true;
  }
  return false;
}

/**
 * On a touch screen, swiping left or right opens the next or the previous page of the same feature (the pages in
 * its tabs), and the new page slides in from that side. Pages with a form never react, so nothing typed can be lost.
 */
export default function usePageSwipe(pages, currentHref) {
  const router = useRouter();
  const pathname = usePathname();
  const side = useRef(0); // where the next page comes from: 1 right, -1 left, 0 no swipe
  const firstPage = useRef(true);

  useEffect(() => {
    const main = document.getElementById('main');
    const items = pages || [];
    // Only on the pages themselves, not on one post or one booking
    const index = items.findIndex((i) => i.href === currentHref && pathOf(i.href) === pathname);
    if (!main || index < 0) return undefined;
    let start = null;

    const onStart = (e) => {
      const blocked =
        e.touches.length > 1 || e.target.closest(BUSY) || slidesItself(e.target, main) || main.querySelector('form textarea, form input');
      start = blocked ? null : { x: e.touches[0].clientX, y: e.touches[0].clientY, time: Date.now() };
    };
    const onEnd = (e) => {
      if (!start) return;
      const dx = e.changedTouches[0].clientX - start.x;
      const dy = e.changedTouches[0].clientY - start.y;
      const slow = Date.now() - start.time > MAX_TIME;
      start = null;
      if (slow || Math.abs(dx) < MIN_DISTANCE || Math.abs(dx) < Math.abs(dy) * 2) return;
      const step = dx < 0 ? 1 : -1;
      const next = items[index + step];
      if (!next) return;
      side.current = step;
      router.push(next.href);
    };
    main.addEventListener('touchstart', onStart, { passive: true });
    main.addEventListener('touchend', onEnd, { passive: true });
    return () => {
      main.removeEventListener('touchstart', onStart);
      main.removeEventListener('touchend', onEnd);
    };
  }, [pages, currentHref, pathname, router]);

  useEffect(() => {
    const from = side.current;
    side.current = 0;
    if (firstPage.current) {
      firstPage.current = false;
      return;
    }
    if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) return;
    document.getElementById('main')?.animate(
      [{ opacity: 0, transform: from ? `translateX(${from * 60}px)` : 'translateY(8px)' }, { opacity: 1, transform: 'none' }],
      { duration: 240, easing: 'ease-out' }
    );
  }, [pathname]);
}
