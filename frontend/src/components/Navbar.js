'use client';

import Link from 'next/link';
import { useEffect } from 'react';
import { usePathname, useRouter } from 'next/navigation';
import { useAuth } from '@/lib/AuthContext';
import Logo from '@/components/Logo';
import { navItemsFor } from '@/components/navItems';
import NotificationBell from '@/components/messenger/NotificationBell';
import { useMessenger } from '@/lib/messenger/MessengerContext';

export default function Navbar() {
  const { user, logout } = useAuth();
  const pathname = usePathname();
  const router = useRouter();
  const { chatUnread } = useMessenger();
  const isVet = user?.role === 'VET';
  const items = navItemsFor(user);

  // A vet account has no Pet ID dashboard: send it to the vet dashboard instead (login and register land on /dashboard)
  useEffect(() => {
    if (isVet && pathname === '/dashboard') router.replace('/vet/dashboard');
  }, [isVet, pathname, router]);

  function handleLogout() {
    logout();
    router.replace('/login');
  }

  const initial = user?.fullName?.trim()?.[0]?.toUpperCase() || '?';

  return (
    <header className="sticky top-0 z-20 border-b border-slate-200/70 bg-white/90 backdrop-blur">
      <div className="mx-auto flex max-w-6xl items-center justify-between gap-3 px-4 py-3">
        <Link href={isVet ? '/vet/dashboard' : '/dashboard'}>
          <Logo />
        </Link>

        <nav className="flex min-w-0 items-center gap-1 overflow-x-auto text-sm font-medium">
          {items.map((item) => {
            const active = pathname === item.href || pathname.startsWith(item.href + '/');
            return (
              <Link
                key={item.href}
                href={item.href}
                className={`relative whitespace-nowrap rounded-lg px-3 py-1.5 transition ${
                  active ? 'bg-brand-50 text-brand-800' : 'text-slate-600 hover:bg-slate-100'
                }`}
              >
                {item.label}
                {item.href === '/communities' && chatUnread > 0 && (
                  <span
                    className="ml-1 inline-block min-w-[1.1rem] rounded-full bg-red-600 px-1 text-center text-[10px] font-bold leading-[1.1rem] text-white"
                    aria-label={`${chatUnread} unread messages`}
                  >
                    {chatUnread > 99 ? '99+' : chatUnread}
                  </span>
                )}
              </Link>
            );
          })}
        </nav>

        <div className="flex shrink-0 items-center gap-3">
          <NotificationBell />
          <span className="hidden text-sm text-slate-600 sm:block">{user?.fullName}</span>
          <span className="flex h-8 w-8 items-center justify-center rounded-full bg-brand-100 text-sm font-bold text-brand-800">
            {initial}
          </span>
          <button onClick={handleLogout} className="btn-outline !py-1.5 text-xs">
            Log out
          </button>
        </div>
      </div>
    </header>
  );
}
