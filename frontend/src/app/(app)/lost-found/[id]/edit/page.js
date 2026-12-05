'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams, useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import PetReportForm from '@/components/lostfound/PetReportForm';
import Spinner from '@/components/Spinner';

export default function EditPetReportPage() {
  const { id } = useParams();
  const router = useRouter();
  const [report, setReport] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    api(`/api/lost-found/reports/${id}`)
      .then((r) => {
        if (!r.isMine) setError('Only the person who created this report can edit it.');
        else setReport(r);
      })
      .catch((e) => setError(e.message));
  }, [id]);

  return (
    <div className="space-y-4">
      <Link href={`/lost-found/${id}`} className="text-sm font-semibold text-brand-700 hover:underline">
        ← Back to report
      </Link>
      {error && <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}
      {!report && !error && <Spinner />}
      {report && <PetReportForm initial={report} onSaved={(saved) => router.push(`/lost-found/${saved.id}`)} />}
    </div>
  );
}
