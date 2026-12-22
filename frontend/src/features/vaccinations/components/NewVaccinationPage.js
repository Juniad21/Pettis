// Add a vaccine.
// Feature: Vaccinations and reminders.
'use client';

import { Suspense } from 'react';
import { useRouter, useSearchParams } from 'next/navigation';
import VaccinationForm from '@/features/vaccinations/components/VaccinationForm';
import Spinner from '@/components/ui/Spinner';

function NewVaccination() {
  const router = useRouter();
  const petId = useSearchParams().get('petId');

  return <VaccinationForm defaultPetId={petId} onSaved={() => router.push('/vaccinations')} />;
}

export default function NewVaccinationPage() {
  return (
    <div className="space-y-4">
      {/* useSearchParams needs a Suspense boundary in the app router */}
      <Suspense fallback={<Spinner />}>
        <NewVaccination />
      </Suspense>
    </div>
  );
}
