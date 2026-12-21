'use client';

import { useEffect } from 'react';
import { useRouter } from 'next/navigation';
import { useAuth } from '@/lib/AuthContext';
import Navbar from '@/components/Navbar';
import PetScene from '@/components/ui/PetScene';
import Spinner from '@/components/ui/Spinner';
import { MessengerProvider } from '@/features/messaging/hooks/MessengerContext';
import { Toasts } from '@/features/notifications/components/NotificationBell';

/** Protected area: everything under (app) requires a logged-in user. */
export default function ProtectedLayout({ children }) {
  const { user, loading } = useAuth();
  const router = useRouter();

  // ===== IMPORTANT: security check, pages in this group need a login =====
  useEffect(() => {
    if (!loading && !user) router.replace('/login');
  }, [user, loading, router]);

  if (loading || !user) return <Spinner full />;

  return (
    <MessengerProvider>
      <a href="#main" className="skip-link">
        Skip to the page content
      </a>
      <PetScene />
      <Navbar />
      <main id="main" tabIndex={-1} className="px-4 pb-32 pt-6 sm:px-6 lg:pb-12 lg:pl-32 2xl:pl-36 2xl:pr-10 focus:outline-none focus-visible:ring-0 focus-visible:ring-offset-0">
        {children}
      </main>
      <Toasts />
    </MessengerProvider>
  );
}
