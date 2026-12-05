'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams, useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import HealthRecordForm from '@/components/HealthRecordForm';
import Spinner from '@/components/Spinner';

export default function EditHealthRecordPage() {
  const { id } = useParams();
  const router = useRouter();
  const [record, setRecord] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    api(`/api/health-records/${id}`)
      .then(setRecord)
      .catch((e) => setError(e.message));
  }, [id]);

  return (
    <div className="space-y-4">
      <Link href="/health-records" className="text-sm font-semibold text-brand-700 hover:underline">
        ← Back to Health Records
      </Link>
      {error && <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}
      {!record && !error && <Spinner />}
      {record && (
        <HealthRecordForm
          initial={record}
          onSaved={() => router.push('/health-records')}
          onDeleted={() => router.push('/health-records')}
        />
      )}
    </div>
  );
}
