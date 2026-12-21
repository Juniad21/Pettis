'use client';

import Link from 'next/link';
import { useCallback, useEffect, useMemo, useState } from 'react';
import { usePathname, useRouter } from 'next/navigation';
import { useAuth } from '@/lib/AuthContext';
import Logo from '@/components/Logo';
import { activeHref, homeFor, navItemsFor } from '@/components/navItems';
import MobileNav from '@/components/nav/MobileNav';
import PageStrip from '@/components/nav/PageStrip';
import SideDock from '@/components/nav/SideDock';
import UserMenu from '@/components/nav/UserMenu';
import usePageSwipe from '@/components/nav/usePageSwipe';
import ThemeSwitch from '@/components/ui/ThemeSwitch';
import NotificationBell from '@/features/notifications/components/NotificationBell';
import { useMessenger } from '@/features/messaging/hooks/MessengerContext';

/**
 * All the navigation of the signed-in app:
 *   computers: a dock on the left edge (the groups) and a strip on top (the pages of the group you are in)
 *   phones:    the same strip, and a tab bar at the bottom with a paw button that opens every page
 * The groups and pages come from navItems.js and depend on the account type.
 */
export default function Navbar() {
  const { user, logout } = useAuth();
  const pathname = usePathname();
  const router = useRouter();
  const { chatUnread, counts } = useMessenger();
  const [openId, setOpenId] = useState(null); // one menu open at a time
  const [sheet, setSheet] = useState(false);
  const closeSheet = useCallback(() => setSheet(false), []);

  const groups = useMemo(() => navItemsFor(user), [user]);
  const current = activeHref(groups, pathname);
  const group = groups.find((g) => g.items.some((i) => i.href === current));
  const unread = { chat: chatUnread, bell: counts.notificationsUnread };
  const isVet = user?.role === 'VET';
  usePageSwipe(group);

  // A vet account has no Pet ID dashboard: send it to the vet dashboard instead (login and register land on /dashboard)
  useEffect(() => {
    if (isVet && pathname === '/dashboard') router.replace('/vet/dashboard');
  }, [isVet, pathname, router]);

  // Going to another page closes whatever is open
  useEffect(() => {
    setOpenId(null);
    setSheet(false);
  }, [pathname]);

  function handleLogout() {
    logout();
    router.replace('/login');
  }

  return (
    <>
      <header className="sticky top-0 z-30 border-b border-brand-100 bg-white">
        <div className="flex items-center gap-3 px-4 py-2 lg:px-5">
          <Link href={homeFor(user)} aria-label="Pettis home" className="shrink-0 rounded-xl">
            <Logo />
          </Link>
          <PageStrip group={group} current={current} unread={unread} className="hidden flex-1 lg:ml-4 lg:block" />
          <div className="ml-auto flex shrink-0 items-center gap-2">
            <ThemeSwitch />
            <NotificationBell />
            <UserMenu user={user} open={openId === 'user'} setOpenId={setOpenId} onLogout={handleLogout} />
          </div>
        </div>
      </header>
      <PageStrip group={group} current={current} unread={unread} className="border-b border-brand-100 bg-white px-2 lg:hidden" />
      <SideDock groups={groups} current={current} unread={unread} openId={openId} setOpenId={setOpenId} />
      <MobileNav groups={groups} current={current} unread={unread} open={sheet} setOpen={setSheet} onClose={closeSheet} />
    </>
  );
}
