'use client';

import Link from 'next/link';
import { useCallback, useEffect, useState } from 'react';
import { useRouter } from 'next/navigation';
import { useAuth } from '@/lib/AuthContext';
import Logo from '@/components/Logo';
import BackButton from '@/components/nav/BackButton';
import FeatureTabs from '@/components/nav/FeatureTabs';
import { HOME } from '@/components/nav/menuConfig';
import PhoneTabs from '@/components/nav/PhoneTabs';
import Sidebar from '@/components/nav/Sidebar';
import useNavigation from '@/components/nav/useNavigation';
import UserMenu from '@/components/nav/UserMenu';
import ThemeSwitch from '@/components/ui/ThemeSwitch';
import NotificationBell from '@/features/notifications/components/NotificationBell';
import { useMessenger } from '@/features/messaging/hooks/MessengerContext';

const CLOSED_KEY = 'pettis_menu_closed'; // remembers that somebody likes the left bar closed
const isWide = () => window.matchMedia('(min-width: 1280px)').matches;

/**
 * The frame around every page after logging in:
 *   top bar     the Menu button, the logo, and your own things: theme, notifications, account
 *   left bar    every feature (Sidebar)
 *   the page    Back and the tabs of this feature (FeatureTabs), then the page itself
 *   phones      four quick tabs at the bottom (PhoneTabs)
 * What is in the menus is in menuConfig.js.
 */
export default function AppShell({ children }) {
  const { user, logout } = useAuth();
  const router = useRouter();
  const { chatUnread, counts } = useMessenger();
  const { menu, here, pathname, parent } = useNavigation();
  const [menuOpen, setMenuOpen] = useState(false);
  const [userOpen, setUserOpen] = useState(false);
  const closeMenu = useCallback(() => setMenuOpen(false), []);
  const unread = { chat: chatUnread, bell: counts.notificationsUnread };
  const onHome = pathname === HOME;

  // On another page: the Welcome page and small screens start without the left bar, the other pages with it
  useEffect(() => {
    setMenuOpen(!onHome && isWide() && !localStorage.getItem(CLOSED_KEY));
    setUserOpen(false);
  }, [pathname, onHome]);

  function toggleMenu() {
    setMenuOpen(!menuOpen);
    if (onHome || !isWide()) return;
    if (menuOpen) localStorage.setItem(CLOSED_KEY, '1');
    else localStorage.removeItem(CLOSED_KEY);
  }

  function handleLogout() {
    logout();
    router.replace('/login');
  }

  return (
    <>
      <header className="sticky top-0 z-40 border-b border-brand-100 bg-white">
        <div className="flex items-center gap-2 px-3 py-2 sm:gap-3 sm:px-4">
          <button
            type="button"
            onClick={toggleMenu}
            aria-expanded={menuOpen}
            aria-controls="main-menu"
            aria-label={menuOpen ? 'Close the menu' : 'Open the menu'}
            className="flex h-11 shrink-0 items-center gap-2 rounded-2xl bg-brand-700 px-3 text-sm font-bold text-white transition hover:bg-brand-800 active:scale-95"
          >
            <svg viewBox="0 0 20 20" aria-hidden="true" className="h-5 w-5" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round">
              <path d={menuOpen ? 'M5 5l10 10M15 5L5 15' : 'M3 5h14M3 10h14M3 15h14'} />
            </svg>
            <span className="hidden sm:block">{menuOpen ? 'Close' : 'Menu'}</span>
          </button>
          <Link href={HOME} aria-label="Pettis home" className="shrink-0 rounded-xl">
            <Logo />
          </Link>
          <div className="ml-auto flex shrink-0 items-center gap-1 sm:gap-2">
            <ThemeSwitch />
            <NotificationBell />
            <UserMenu user={user} open={userOpen} setOpen={setUserOpen} onLogout={handleLogout} />
          </div>
        </div>
      </header>

      <Sidebar menu={menu} here={here} pathname={pathname} unread={unread} open={menuOpen} onClose={closeMenu} />

      <div className={`transition-[padding] duration-300 ease-out ${menuOpen ? 'xl:pl-[17rem]' : ''}`}>
        <main
          id="main"
          tabIndex={-1}
          className="px-4 pb-32 pt-4 focus:outline-none focus-visible:ring-0 focus-visible:ring-offset-0 sm:px-6 lg:pb-12"
        >
          {!onHome && (
            <div className="mb-4 flex flex-wrap items-center gap-2">
              <BackButton parent={parent} />
              <FeatureTabs here={here} pathname={pathname} unread={unread} />
            </div>
          )}
          {children}
        </main>
      </div>

      <PhoneTabs user={user} here={here} pathname={pathname} unread={unread} menuOpen={menuOpen} onMenu={toggleMenu} />
    </>
  );
}
