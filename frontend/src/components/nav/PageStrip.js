'use client';

import Link from 'next/link';
import { useEffect, useRef } from 'react';
import Emoji from '@/components/ui/Emoji';
import { CountBadge, badgeCount } from '@/components/nav/NavLink';

/** The pages of the group you are in, as a bar you can slide. The page you are on is always in view. */
export default function PageStrip({ group, current, unread, className = '' }) {
  const bar = useRef(null);

  useEffect(() => {
    const el = bar.current;
    const active = el?.querySelector('[aria-current]');
    if (active) el.scrollTo({ left: active.offsetLeft - (el.clientWidth - active.clientWidth) / 2 });
  }, [current]);

  if (!group) return null;
  return (
    <nav aria-label={`${group.label} pages`} className={`min-w-0 ${className}`}>
      <div ref={bar} className="no-scrollbar relative flex gap-1 overflow-x-auto px-1 py-1">
        {group.items.map((item) => {
          const active = item.href === current;
          return (
            <Link
              key={item.href}
              href={item.href}
              aria-current={active ? 'page' : undefined}
              className={`flex min-h-[44px] shrink-0 items-center gap-2 whitespace-nowrap rounded-full px-4 text-sm font-bold transition focus-visible:ring-inset focus-visible:ring-offset-0 ${
                active ? 'bg-brand-100 text-brand-900' : 'text-slate-600 hover:bg-mint-50'
              }`}
            >
              <Emoji name={item.icon} size={18} decorative />
              {item.label}
              <CountBadge count={badgeCount(item, unread)} />
            </Link>
          );
        })}
      </div>
    </nav>
  );
}
