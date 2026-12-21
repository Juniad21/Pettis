'use client';

import { useEffect } from 'react';
import { useRouter } from 'next/navigation';
import { useAuth } from '@/lib/AuthContext';
import Spinner from '@/components/ui/Spinner';
import { homeFor } from '@/components/navItems';

export default function Home() {
  const { user, loading } = useAuth();
  const router = useRouter();

  useEffect(() => {
    if (!loading) router.replace(user ? homeFor(user) : '/login');
  }, [user, loading, router]);

  return <Spinner full />;
}
