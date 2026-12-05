'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams, useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import Spinner from '@/components/Spinner';

/** Target of the MISSING badge: opens the pet's open missing report (owner only). */
export default function OpenMissingReportRedirect() {
  const { petId } = useParams();
  const router = useRouter();
  const [error, setError] = useState('');

  useEffect(() => {
    api(`/api/lost-found/pets/${encodeURIComponent(petId)}/open-missing-report`)
      .then((r) => router.replace(`/lost-found/${r.reportId}`))
      .catch((e) => setError(e.message));
  }, [petId, router]);

  if (!error) return <Spinner />;
  return (
    <div className="space-y-4">
      <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>
      <Link href="/lost-found" className="text-sm font-semibold text-brand-700 hover:underline">
        ← Back to Lost &amp; Found
      </Link>
    </div>
  );
}
