'use client';

import { useRouter } from 'next/navigation';

// Going back to a login page, or to a form that was already sent, is never what people want
const SKIP = /^\/(login|register)?$|\/(new|edit)$/;

/**
 * How many steps away the last useful Pettis page is (-1, -2, ...), or 0 when there is none: a shared link, a new tab.
 * The browser only lists pages of this site here, so Back can never leave Pettis. Older browsers do not have this
 * list; they get 0 as well.
 */
function stepsBack() {
  const nav = window.navigation;
  if (!nav?.currentEntry) return 0;
  const now = window.location.pathname + window.location.search;
  const entries = nav.entries();
  for (let i = nav.currentEntry.index - 1; i >= 0; i -= 1) {
    const url = entries[i].url && new URL(entries[i].url);
    if (url && !SKIP.test(url.pathname) && url.pathname + url.search !== now) return i - nav.currentEntry.index;
  }
  return 0;
}

/** The one Back button. AppShell puts it on every page except Welcome. parent: where to go without an earlier page. */
export default function BackButton({ parent }) {
  const router = useRouter();

  function goBack() {
    const steps = stepsBack();
    if (steps) window.history.go(steps);
    else router.push(parent);
  }

  return (
    <button type="button" onClick={goBack} className="btn-outline">
      <svg viewBox="0 0 16 16" aria-hidden="true" className="h-4 w-4">
        <path d="M10 3L5 8l5 5" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" />
      </svg>
      Back
    </button>
  );
}
