'use client';

import Link from 'next/link';
import { useEffect, useRef } from 'react';
import Emoji from '@/components/ui/Emoji';
import CountBadge from '@/components/nav/CountBadge';
import usePageSwipe from '@/components/nav/usePageSwipe';
import useOpenSosCount from '@/features/sos/hooks/useOpenSosCount';

const BIG = { on: 'bg-brand-700 text-white shadow-card', off: 'bg-white text-slate-700 shadow-card hover:bg-mint-100' };
const SMALL = { on: 'bg-brand-100 text-brand-900 ring-2 ring-brand-700', off: 'bg-white text-slate-700 ring-1 ring-slate-200 hover:bg-mint-100' };

/** One row of tabs. When they do not fit, the row slides sideways and the tab you are on stays in view. */
function TabRow({ label, pages, current, unread, look }) {
  const row = useRef(null);
  const counts = pages.map((page) => unread[page.badge] || 0).join();

  useEffect(() => {
    const active = row.current.querySelector('[aria-current]')?.parentElement;
    if (active) row.current.scrollTo({ left: active.offsetLeft - (row.current.clientWidth - active.clientWidth) / 2 });
  }, [current, counts]);

  return (
    <nav aria-label={label} className="min-w-0 max-w-full">
      <ul ref={row} className="no-scrollbar relative flex gap-2 overflow-x-auto p-1">
        {pages.map((page) => {
          const active = page.href === current;
          return (
            <li key={page.href} className="shrink-0">
              <Link
                href={page.href}
                aria-current={active ? 'page' : undefined}
                className={`flex min-h-[44px] items-center gap-2 whitespace-nowrap rounded-full px-4 text-sm font-bold transition ${active ? look.on : look.off}`}
              >
                <Emoji name={page.icon} size={20} decorative />
                {page.label}
                <CountBadge count={unread[page.badge]} />
              </Link>
            </li>
          );
        })}
      </ul>
    </nav>
  );
}

/** The pages of the feature you are in, and nothing else. The second row is for a page that has its own pages. */
export default function FeatureTabs({ here, pathname, unread }) {
  const pages = here?.feature.pages;
  const sub = here?.page.sub;
  const sosOpen = useOpenSosCount(here?.feature.id === 'sos', pathname);
  const numbers = { ...unread, sos: sosOpen };
  usePageSwipe(sub || pages, here?.href);

  return (
    <>
      {pages?.length > 1 && <TabRow label={`${here.feature.label} pages`} pages={pages} current={here.page.href} unread={numbers} look={BIG} />}
      {sub && <TabRow label={`${here.page.label} pages`} pages={sub} current={here.href} unread={numbers} look={SMALL} />}
    </>
  );
}
