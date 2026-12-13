'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams, useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import SosForm from '@/components/sos/SosForm';
import Spinner from '@/components/Spinner';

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
      <Link href={`/sos/${id}`} className="text-sm font-semibold text-brand-700 hover:underline">
        ← Back to the request
      </Link>
      {error && <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}
      {!sos && !error && <Spinner />}
      {sos && !sos.editable && (
        <p className="rounded-lg bg-slate-50 px-3 py-2 text-sm text-slate-600">
          Only an open SOS request can be edited. This one is {sos.status.toLowerCase()}.
        </p>
      )}
      {sos?.editable && <SosForm initial={sos} onSaved={(s) => router.push(`/sos/${s.id}`)} />}
    </div>
  );
}
