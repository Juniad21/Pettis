'use client';

import Link from 'next/link';
import Emoji from '@/components/ui/Emoji';
import CountBadge from '@/components/nav/CountBadge';
import { phoneTabsFor } from '@/components/nav/menuConfig';

/** Phones and tablets: four quick tabs at the bottom. The paw in the middle opens the left bar with every feature. */
export default function PhoneTabs({ user, here, pathname, unread, menuOpen, onMenu }) {
  const tabs = phoneTabsFor(user).map((tab) => {
    const active = [pathname, here?.href, here?.page.href].includes(tab.href);
    return (
      <Link
        key={tab.href}
        href={tab.href}
        aria-current={active ? 'page' : undefined}
        className={`relative flex min-h-[60px] min-w-0 flex-col items-center justify-center gap-0.5 px-1 text-center text-xs font-bold focus-visible:ring-inset focus-visible:ring-offset-0 ${
          active ? 'text-brand-800' : 'text-slate-600'
        }`}
      >
        <span className={`flex h-8 w-12 items-center justify-center rounded-full transition ${active ? 'bg-brand-100' : ''}`}>
          <Emoji name={tab.icon} size={22} decorative />
        </span>
        <span className="w-full truncate">{tab.label}</span>
        <span className="absolute right-1 top-1">
          <CountBadge count={unread[tab.badge]} />
        </span>
      </Link>
    );
  });

  return (
    <nav
      aria-label="Quick menu"
      className="fixed inset-x-0 bottom-0 z-30 border-t border-slate-200 bg-white pb-[env(safe-area-inset-bottom)] lg:hidden"
    >
      <div className="mx-auto grid max-w-xl auto-cols-fr grid-flow-col items-end">
        {tabs.slice(0, 2)}
        <button
          type="button"
          onClick={onMenu}
          aria-label="All features"
          aria-expanded={menuOpen}
          aria-controls="main-menu"
          className="mx-auto -mt-6 mb-2 flex h-16 w-16 items-center justify-center rounded-full bg-brand-700 shadow-lift ring-4 ring-white transition active:scale-95"
        >
          <Emoji name="paw" size={34} decorative />
        </button>
        {tabs.slice(2)}
      </div>
    </nav>
  );
}
