// Edit an SOS request.
// Feature: Emergency SOS.
'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams, useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import SosForm from '@/features/sos/components/SosForm';
import Spinner from '@/components/ui/Spinner';

export default function EditSosPage() {
  const { id } = useParams();
  const router = useRouter();
  const [sos, setSos] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    api(`/api/sos/${id}`)
      .then(setSos)
      .catch((e) => setError(e.message));
  }, [id]);

  return (
    <div className="space-y-4">
      <Link href={`/sos/${id}`} className="back-link">
        ← Back to the request
      </Link>
      {error && <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>}
      {!sos && !error && <Spinner />}
      {sos && !sos.editable && (
        <>
          <h1 className="text-2xl font-extrabold text-brand-900">This request cannot be edited</h1>
          <p className="rounded-lg bg-slate-50 px-3 py-2 text-sm text-slate-600">
            Only an open SOS request can be edited. This one is {sos.status.toLowerCase()}.
          </p>
        </>
      )}
      {sos?.editable && <SosForm initial={sos} onSaved={(s) => router.push(`/sos/${s.id}`)} />}
    </div>
  );
}
