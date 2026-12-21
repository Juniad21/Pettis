// Tabs at the top of the SOS pages.
// Feature: Emergency SOS.
'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { usePathname } from 'next/navigation';
import { api } from '@/lib/api';
import Emoji from '@/components/ui/Emoji';

const TABS = [
  { href: '/sos', label: 'My requests', icon: 'sos' },
  { href: '/sos/board', label: 'Community board', icon: 'handshake', badge: true },
  { href: '/sos/my-offers', label: 'My offers', icon: 'raised-hand' },
];

function activeHref(pathname) {
  if (pathname.startsWith('/sos/board')) return '/sos/board';
  if (pathname.startsWith('/sos/my-offers')) return '/sos/my-offers';
  return '/sos';
}

/**
 * Tabs shared by every SOS page. The board tab shows how many OPEN requests from other users are on the board
 * (one small count query; refreshed when the page changes and every minute).
 */
export default function SosTabs() {
  const pathname = usePathname();
  const current = activeHref(pathname);
  const [openCount, setOpenCount] = useState(null);

  useEffect(() => {
    let cancelled = false;
    const load = () =>
      api('/api/sos/board?status=OPEN&size=1')
        .then((p) => !cancelled && setOpenCount(p.totalElements))
        .catch(() => !cancelled && setOpenCount(null));
    load();
    const timer = setInterval(load, 60000);
    return () => {
      cancelled = true;
      clearInterval(timer);
    };
  }, [pathname]);

  return (
    <nav aria-label="SOS sections" className="-mx-1 mb-6 overflow-x-auto px-1">
      <ul className="inline-flex gap-1 rounded-xl bg-white p-1 shadow-card ring-1 ring-black/5">
        {TABS.map((t) => {
          const active = current === t.href;
          return (
            <li key={t.href}>
              <Link
                href={t.href}
                aria-current={active ? 'page' : undefined}
                className={`flex min-h-[44px] items-center gap-2 whitespace-nowrap rounded-xl px-4 py-2 text-sm font-semibold transition focus:outline-none focus-visible:ring-2 focus-visible:ring-danger-500/40 ${
                  active ? 'bg-danger-600 text-white shadow-sm' : 'text-slate-600 hover:bg-slate-100'
                }`}
              >
                <span aria-hidden><Emoji name={t.icon} decorative /></span>
                {t.label}
                {t.badge && openCount > 0 && (
                  <span
                    className={`min-w-[1.25rem] rounded-full px-1.5 text-center text-xs font-bold ${
                      active ? 'bg-white text-danger-700' : 'bg-danger-600 text-white'
                    }`}
                    aria-label={`${openCount} open requests`}
                  >
                    {openCount}
                  </span>
                )}
              </Link>
            </li>
          );
        })}
      </ul>
    </nav>
  );
}
