'use client';

import { Suspense, useEffect, useState } from 'react';
import Link from 'next/link';
import { useSearchParams } from 'next/navigation';
import { api } from '@/lib/api';
import CompareTable from '@/components/lostfound/CompareTable';
import Spinner from '@/components/Spinner';

function Compare() {
  const ids = (useSearchParams().get('ids') || '')
    .split(',')
    .map((s) => s.trim())
    .filter((s) => /^\d+$/.test(s));
  const key = ids.join(',');
  const [data, setData] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    setData(null);
    setError('');
    const list = key ? key.split(',') : [];
    if (list.length < 2 || list.length > 3) {
      setError('Choose 2 or 3 reports to compare.');
      return;
    }
    api(`/api/lost-found/compare?ids=${key}`)
      .then(setData)
      .catch((e) => setError(e.message));
  }, [key]);

  if (error) {
    return (
      <div className="card flex flex-col items-center gap-3 px-4 py-10 text-center">
        <span className="text-4xl">⚖️</span>
        <p className="text-sm text-red-700">{error}</p>
        <Link href="/lost-found" className="btn-primary">
          Pick reports on the board
        </Link>
      </div>
    );
  }
  if (!data) return <Spinner />;
  return <CompareTable data={data} />;
}

export default function ComparePetReportsPage() {
  return (
    <div className="space-y-4">
      <Link href="/lost-found" className="text-sm font-semibold text-brand-700 hover:underline">
        ← Back to Lost &amp; Found
      </Link>
      <div>
        <span className="badge bg-brand-50 text-brand-700">Module 2 · Lost &amp; Found</span>
        <h1 className="mt-2 text-2xl font-extrabold text-slate-900">Compare reports</h1>
        <p className="text-sm text-slate-500">Side by side, to check whether a found pet is the missing one.</p>
      </div>
      <Suspense fallback={<Spinner />}>
        <Compare />
      </Suspense>
    </div>
  );
}
