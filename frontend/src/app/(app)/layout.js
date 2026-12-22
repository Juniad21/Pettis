'use client';

import { Suspense, useEffect } from 'react';
import { useRouter } from 'next/navigation';
import { useAuth } from '@/lib/AuthContext';
import AppShell from '@/components/nav/AppShell';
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
      {/* The navigation reads the ?type= part of the address, and Next.js asks for a boundary around that */}
      <Suspense fallback={<Spinner full />}>
        <AppShell>{children}</AppShell>
      </Suspense>
      <Toasts />
    </MessengerProvider>
  );
}
