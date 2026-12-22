'use client';

import Link from 'next/link';
import { useEffect, useRef } from 'react';
import Emoji from '@/components/ui/Emoji';

/** Account menu: name, settings and log out. */
export default function UserMenu({ user, open, setOpen, onLogout }) {
  const ref = useRef(null);
  const initial = user?.fullName?.trim()?.[0]?.toUpperCase() || '?';

  useEffect(() => {
    if (!open) return undefined;
    const onDown = (e) => !ref.current?.contains(e.target) && setOpen(false);
    const onKey = (e) => e.key === 'Escape' && setOpen(false);
    document.addEventListener('mousedown', onDown);
    document.addEventListener('keydown', onKey);
    return () => {
      document.removeEventListener('mousedown', onDown);
      document.removeEventListener('keydown', onKey);
    };
  }, [open, setOpen]);

  return (
    <div ref={ref} className="relative">
      <button
        type="button"
        aria-haspopup="menu"
        aria-expanded={open}
        aria-label={`Account menu for ${user?.fullName || 'you'}`}
        onClick={() => setOpen(!open)}
        className="flex h-11 min-w-[2.75rem] items-center justify-center gap-2 rounded-full bg-brand-100 px-3 text-sm font-bold text-brand-900 transition hover:bg-brand-200"
      >
        {initial}
        <span className="hidden max-w-[10rem] truncate md:block">{user?.fullName}</span>
      </button>
      {open && (
        <div
          role="menu"
          aria-label="Account"
          className="absolute right-0 top-full z-40 mt-2 w-64 animate-pop rounded-2xl bg-white p-2 shadow-lift ring-1 ring-black/10"
        >
          <p className="truncate px-3 pt-2 text-sm font-bold text-slate-900">{user?.fullName}</p>
          <p className="truncate px-3 pb-2 text-xs text-slate-600">{user?.email}</p>
          <Link
            href="/settings"
            role="menuitem"
            onClick={() => setOpen(false)}
            className="flex min-h-[44px] items-center gap-3 rounded-xl px-3 text-sm font-semibold text-slate-700 hover:bg-mint-50"
          >
            <Emoji name="gear" size={20} decorative /> Settings
          </Link>
          <button
            type="button"
            role="menuitem"
            onClick={onLogout}
            className="flex min-h-[44px] w-full items-center gap-3 rounded-xl px-3 text-left text-sm font-semibold text-danger-700 hover:bg-danger-50"
          >
            <Emoji name="door" size={20} decorative /> Log out
          </button>
        </div>
      )}
    </div>
  );
}
