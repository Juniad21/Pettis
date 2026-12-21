// Lost status of one of the owner's pets.
// Feature: Lost and Found.
'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams, useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import Spinner from '@/components/ui/Spinner';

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
      <h1 className="text-2xl font-extrabold text-brand-900">No open lost report</h1>
      <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>
      <Link href="/lost-found" className="back-link">
        ← Back to Lost &amp; Found
      </Link>
    </div>
  );
}
