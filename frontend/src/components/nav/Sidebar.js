'use client';

import Link from 'next/link';
import { useEffect, useRef } from 'react';
import Emoji from '@/components/ui/Emoji';
import CountBadge from '@/components/nav/CountBadge';
import { HOME } from '@/components/nav/menuConfig';

function Row({ href, icon, label, active, count }) {
  return (
    <li>
      <Link
        href={href}
        aria-current={active ? 'page' : undefined}
        className={`group flex min-h-[44px] items-center gap-3 rounded-2xl px-3 text-sm font-bold transition focus-visible:ring-inset focus-visible:ring-offset-0 ${
          active ? 'bg-brand-700 text-white shadow-card' : 'text-slate-700 hover:bg-mint-100'
        }`}
      >
        <Emoji name={icon} size={24} decorative className="transition-transform duration-200 group-hover:scale-125" />
        <span className="min-w-0 flex-1">{label}</span>
        <CountBadge count={count} />
      </Link>
    </li>
  );
}

/**
 * The left bar: one line for every feature. It slides in and out with the Menu button. On a wide screen the page moves
 * aside for it; on a smaller screen it lies over the page, and a tap next to it closes it.
 */
export default function Sidebar({ menu, here, pathname, unread, open, onClose }) {
  const bar = useRef(null);

  // The feature you are in is always in view, also when the list is longer than the screen
  useEffect(() => {
    if (!open) return undefined;
    const active = bar.current.querySelector('[aria-current]');
    if (active) bar.current.scrollTo({ top: active.offsetTop - bar.current.clientHeight / 2 });
    const onKey = (e) => e.key === 'Escape' && onClose();
    document.addEventListener('keydown', onKey);
    return () => document.removeEventListener('keydown', onKey);
  }, [open, here, onClose]);

  return (
    <>
      <div
        onClick={onClose}
        className={`fixed inset-0 z-[35] bg-slate-900/60 transition-opacity duration-300 xl:hidden ${
          open ? 'opacity-100' : 'pointer-events-none opacity-0'
        }`}
      />
      <nav
        id="main-menu"
        ref={bar}
        aria-label="Main menu"
        className={`fixed bottom-0 left-0 top-[61px] z-[36] w-72 overflow-y-auto overscroll-contain rounded-r-3xl [scrollbar-width:thin] bg-white p-3 shadow-lift transition duration-300 ease-out xl:bottom-4 xl:left-4 xl:top-[77px] xl:z-20 xl:w-64 xl:rounded-3xl xl:ring-1 xl:ring-black/10 ${
          open ? 'visible translate-x-0' : 'invisible -translate-x-[110%]'
        }`}
      >
        <ul className="space-y-0.5">
          <Row href={HOME} icon="house" label="Home" active={pathname === HOME} />
          {menu.map((feature) => (
            <Row
              key={feature.id}
              href={feature.pages[0].href}
              icon={feature.icon}
              label={feature.label}
              active={feature.id === here?.feature.id}
              count={feature.pages.reduce((sum, page) => sum + (unread[page.badge] || 0), 0)}
            />
          ))}
        </ul>
      </nav>
    </>
  );
}
