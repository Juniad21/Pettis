'use client';

import { Suspense } from 'react';
import Link from 'next/link';
import { useRouter, useSearchParams } from 'next/navigation';
import VaccinationForm from '@/components/VaccinationForm';
import Spinner from '@/components/Spinner';

function NewVaccination() {
  const router = useRouter();
  const petId = useSearchParams().get('petId');

  return <VaccinationForm defaultPetId={petId} onSaved={() => router.push('/vaccinations')} />;
}

export default function NewVaccinationPage() {
  return (
    <div className="space-y-4">
      <Link href="/vaccinations" className="text-sm font-semibold text-brand-700 hover:underline">
        ← Back to Vaccinations
      </Link>
      {/* useSearchParams needs a Suspense boundary in the app router */}
      <Suspense fallback={<Spinner />}>
        <NewVaccination />
      </Suspense>
    </div>
  );
}
