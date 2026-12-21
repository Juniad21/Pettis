// Edit a pet.
// Feature: Smart Pet ID and scan alerts.
'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams, useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import PetForm from '@/features/petid/components/PetForm';
import Spinner from '@/components/ui/Spinner';

export default function EditPetPage() {
  const { id } = useParams();
  const router = useRouter();
  const [pet, setPet] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    api(`/api/pets/${id}`)
      .then(setPet)
      .catch((e) => setError(e.message));
  }, [id]);

  return (
    <div className="space-y-4">
      <Link href="/dashboard" className="back-link">
        ← Back to My Pet IDs
      </Link>
      {error && <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>}
      {!pet && !error && <Spinner />}
      {pet && <PetForm initial={pet} onSaved={() => router.push('/dashboard')} />}
    </div>
  );
}
