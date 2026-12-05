'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams, useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import PetForm from '@/components/PetForm';
import Spinner from '@/components/Spinner';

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
      <Link href="/dashboard" className="text-sm font-semibold text-brand-700 hover:underline">
        ← Back to My Pet IDs
      </Link>
      {error && <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}
      {!pet && !error && <Spinner />}
      {pet && <PetForm initial={pet} onSaved={() => router.push('/dashboard')} />}
    </div>
  );
}
