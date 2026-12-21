// Edit a vaccine.
// Feature: Vaccinations and reminders.
'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams, useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import VaccinationForm from '@/features/vaccinations/components/VaccinationForm';
import Spinner from '@/components/ui/Spinner';

export default function EditVaccinationPage() {
  const { id } = useParams();
  const router = useRouter();
  const [record, setRecord] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    api(`/api/vaccinations/${id}`)
      .then(setRecord)
      .catch((e) => setError(e.message));
  }, [id]);

  return (
    <div className="space-y-4">
      <Link href="/vaccinations" className="back-link">
        ← Back to Vaccinations
      </Link>
      {error && <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>}
      {!record && !error && <Spinner />}
      {record && (
        <VaccinationForm
          initial={record}
          onSaved={() => router.push('/vaccinations')}
          onDeleted={() => router.push('/vaccinations')}
        />
      )}
    </div>
  );
}
