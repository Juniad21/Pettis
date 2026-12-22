'use client';

import { useEffect } from 'react';
import { useRouter } from 'next/navigation';
import { useAuth } from '@/lib/AuthContext';
import Spinner from '@/components/ui/Spinner';
import { HOME } from '@/components/nav/menuConfig';

export default function Home() {
  const { user, loading } = useAuth();
  const router = useRouter();

  useEffect(() => {
    if (!loading) router.replace(user ? HOME : '/login');
  }, [user, loading, router]);

  return <Spinner full />;
}
