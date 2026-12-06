'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { usePathname } from 'next/navigation';
import { api } from '@/lib/api';
import { MESSAGES_CHANGED_EVENT, UNREAD_POLL_MS } from '@/lib/communityFormat';

const TABS = [
  { href: '/communities', label: 'Communities', icon: '🏘️' },
  { href: '/communities/messages', label: 'Messages', icon: '💬', badge: true },
];

/**
 * Tabs shared by every Communities page. The Messages tab shows the unread count (one small count query, refreshed
 * every 30 seconds while the tab is visible and right after messages are read or sent).
 */
export default function CommunityNav() {
  const pathname = usePathname();
  const current = pathname.startsWith('/communities/messages') ? '/communities/messages' : '/communities';
  const [unread, setUnread] = useState(0);

  useEffect(() => {
    let cancelled = false;
    const load = () =>
      api('/api/messages/unread-count')
        .then((r) => !cancelled && setUnread(r.count))
        .catch(() => {});
    load();
    const timer = setInterval(() => {
      if (document.visibilityState === 'visible') load();
    }, UNREAD_POLL_MS);
    const onVisible = () => document.visibilityState === 'visible' && load();
    window.addEventListener(MESSAGES_CHANGED_EVENT, load);
    document.addEventListener('visibilitychange', onVisible);
    return () => {
      cancelled = true;
      clearInterval(timer);
      window.removeEventListener(MESSAGES_CHANGED_EVENT, load);
      document.removeEventListener('visibilitychange', onVisible);
    };
  }, [pathname]);

  return (
    <nav aria-label="Community sections" className="-mx-1 mb-6 overflow-x-auto px-1">
      <ul className="inline-flex gap-1 rounded-xl bg-white p-1 shadow-card ring-1 ring-black/5">
        {TABS.map((t) => {
          const active = current === t.href;
          return (
            <li key={t.href}>
              <Link
                href={t.href}
                aria-current={active ? 'page' : undefined}
                className={`flex items-center gap-2 whitespace-nowrap rounded-lg px-3 py-2 text-sm font-semibold transition focus:outline-none focus-visible:ring-2 focus-visible:ring-brand-500/40 ${
                  active ? 'bg-brand-700 text-white shadow-sm' : 'text-slate-600 hover:bg-slate-100'
                }`}
              >
                <span aria-hidden>{t.icon}</span>
                {t.label}
                {t.badge && unread > 0 && (
                  <span
                    className={`min-w-[1.25rem] rounded-full px-1.5 text-center text-[11px] font-bold ${
                      active ? 'bg-white text-brand-800' : 'bg-red-600 text-white'
                    }`}
                    aria-label={`${unread} unread messages`}
                  >
                    {unread > 99 ? '99+' : unread}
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
