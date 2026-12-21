'use client';

import Link from 'next/link';
import { useEffect, useRef, useState } from 'react';
import Emoji from '@/components/ui/Emoji';
import NavLink, { CountBadge, badgeCount } from '@/components/nav/NavLink';

// The four tabs next to the paw button. An account without these pages gets its own first pages instead.
const FAVOURITES = { '/dashboard': 'Pets', '/sos': 'SOS', '/posts': 'Posts', '/communities/messages': 'Chat' };

function tabsFor(groups) {
  const items = groups.flatMap((g) => g.items);
  const picked = Object.keys(FAVOURITES)
    .map((href) => items.find((i) => i.href === href))
    .filter(Boolean);
  return [...picked, ...items.filter((i) => !picked.includes(i))].slice(0, 4);
}

function Tab({ item, active, unread }) {
  return (
    <Link
      href={item.href}
      aria-current={active ? 'page' : undefined}
      className={`relative flex min-h-[60px] min-w-0 flex-col items-center justify-center gap-0.5 px-1 text-center text-xs font-bold focus-visible:ring-inset focus-visible:ring-offset-0 ${
        active ? 'text-brand-800' : 'text-slate-600'
      }`}
    >
      <span className={`flex h-8 w-12 items-center justify-center rounded-full transition ${active ? 'bg-brand-100' : ''}`}>
        <Emoji name={item.icon} size={22} decorative />
      </span>
      <span className="w-full truncate">{FAVOURITES[item.href] || item.label}</span>
      <span className="absolute right-1 top-1">
        <CountBadge count={badgeCount(item, unread)} />
      </span>
    </Link>
  );
}

/** Every page, in a sheet that comes up from the bottom. One group is open at a time. */
function MenuSheet({ groups, current, unread, open, onClose }) {
  const [expanded, setExpanded] = useState(null);
  const sheet = useRef(null);

  useEffect(() => {
    if (!open) return undefined;
    const opener = document.activeElement;
    setExpanded(groups.find((g) => g.items.some((i) => i.href === current))?.id || groups[0]?.id);
    const timer = setTimeout(() => sheet.current?.querySelector('button')?.focus(), 30);
    const onKey = (e) => e.key === 'Escape' && onClose();
    document.addEventListener('keydown', onKey);
    document.body.style.overflow = 'hidden';
    return () => {
      clearTimeout(timer);
      document.removeEventListener('keydown', onKey);
      document.body.style.overflow = '';
      opener?.focus?.();
    };
  }, [open, groups, current, onClose]);

  return (
    <div className={`fixed inset-0 z-50 lg:hidden ${open ? '' : 'pointer-events-none'}`}>
      <div
        onClick={onClose}
        className={`absolute inset-0 bg-slate-900/60 transition-opacity duration-200 ${open ? 'opacity-100' : 'opacity-0'}`}
      />
      <div
        ref={sheet}
        role="dialog"
        aria-modal="true"
        aria-label="Menu"
        className={`absolute inset-x-0 bottom-0 flex max-h-[85vh] flex-col rounded-t-3xl bg-white shadow-lift transition duration-300 ${
          open ? 'visible translate-y-0' : 'invisible translate-y-full'
        }`}
      >
        <div className="flex items-center justify-between gap-3 border-b border-slate-100 px-4 py-3">
          <p className="text-lg font-extrabold text-brand-900">Where do you want to go?</p>
          <button type="button" onClick={onClose} className="btn-outline">
            Close
          </button>
        </div>
        <nav aria-label="Main menu" className="space-y-2 overflow-y-auto p-3">
          {groups.map((group) => {
            const isOpen = expanded === group.id;
            return (
              <div key={group.id} className="rounded-2xl ring-1 ring-slate-200">
                <button
                  type="button"
                  aria-expanded={isOpen}
                  aria-controls={`sheet-${group.id}`}
                  onClick={() => setExpanded(isOpen ? null : group.id)}
                  className={`flex min-h-[56px] w-full items-center gap-3 rounded-2xl px-4 text-left font-bold ${
                    isOpen ? 'bg-brand-100 text-brand-900' : 'text-slate-800'
                  }`}
                >
                  <Emoji name={group.icon} size={26} decorative />
                  <span className="flex-1">{group.label}</span>
                  <svg viewBox="0 0 12 12" aria-hidden="true" className={`h-4 w-4 transition-transform ${isOpen ? 'rotate-180' : ''}`}>
                    <path d="M2 4l4 4 4-4" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" />
                  </svg>
                </button>
                {isOpen && (
                  <div id={`sheet-${group.id}`} className="grid gap-1 p-2 sm:grid-cols-2">
                    {group.items.map((item) => (
                      <NavLink key={item.href} item={item} active={item.href === current} unread={unread} onSelect={onClose} />
                    ))}
                  </div>
                )}
              </div>
            );
          })}
        </nav>
      </div>
    </div>
  );
}

/** Phones and tablets: a tab bar at the bottom. The paw in the middle opens every page. */
export default function MobileNav({ groups, current, unread, open, setOpen, onClose }) {
  const tabs = tabsFor(groups);
  const half = Math.ceil(tabs.length / 2);
  const tab = (item) => <Tab key={item.href} item={item} active={item.href === current} unread={unread} />;
  return (
    <>
      <nav
        aria-label="Quick menu"
        className="fixed inset-x-0 bottom-0 z-30 border-t border-slate-200 bg-white pb-[env(safe-area-inset-bottom)] lg:hidden"
      >
        <div className="mx-auto grid max-w-xl auto-cols-fr grid-flow-col items-end">
          {tabs.slice(0, half).map(tab)}
          <button
            type="button"
            onClick={() => setOpen(true)}
            aria-label="Open the full menu"
            aria-expanded={open}
            className="mx-auto -mt-6 mb-2 flex h-16 w-16 items-center justify-center rounded-full bg-brand-700 shadow-lift ring-4 ring-white transition active:scale-95"
          >
            <Emoji name="paw" size={34} decorative />
          </button>
          {tabs.slice(half).map(tab)}
        </div>
      </nav>
      <MenuSheet groups={groups} current={current} unread={unread} open={open} onClose={onClose} />
    </>
  );
}
