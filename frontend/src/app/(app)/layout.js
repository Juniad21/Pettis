'use client';

import { useEffect } from 'react';
import { useRouter } from 'next/navigation';
import { useAuth } from '@/lib/AuthContext';
import Navbar from '@/components/Navbar';
import Spinner from '@/components/Spinner';
import { MessengerProvider } from '@/lib/messenger/MessengerContext';
import { Toasts } from '@/components/messenger/NotificationBell';

/** Protected area: everything under (app) requires a logged-in user. */
export default function ProtectedLayout({ children }) {
  const { user, loading } = useAuth();
  const router = useRouter();

  useEffect(() => {
    if (!loading && !user) router.replace('/login');
  }, [user, loading, router]);

  if (loading || !user) return <Spinner full />;

  return (
    <MessengerProvider>
      <Navbar />
      <main className="mx-auto max-w-6xl px-4 py-6">{children}</main>
      <Toasts />
    </MessengerProvider>
  );
}
