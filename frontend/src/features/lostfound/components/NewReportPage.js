// Report a lost or found pet.
// Feature: Lost and Found.
'use client';

import { Suspense } from 'react';
import Link from 'next/link';
import { useRouter, useSearchParams } from 'next/navigation';
import PetReportForm from '@/features/lostfound/components/PetReportForm';
import Spinner from '@/components/ui/Spinner';

function NewReport() {
  const router = useRouter();
  const params = useSearchParams();
  const type = params.get('type') === 'FOUND' ? 'FOUND' : 'MISSING';
  // ?petId= comes from a pet card's "Report missing" link: the form picks that pet once the pets load
  const petId = /^\d+$/.test(params.get('petId') || '') ? params.get('petId') : '';
  return (
    <PetReportForm
      defaultType={type}
      defaultPetId={petId}
      onSaved={(saved) => router.push(`/lost-found/${saved.id}`)}
    />
  );
}

export default function NewPetReportPage() {
  return (
    <div className="space-y-4">
      <Link href="/lost-found" className="back-link">
        ← Back to Lost &amp; Found
      </Link>
      {/* useSearchParams needs a Suspense boundary in the app router */}
      <Suspense fallback={<Spinner />}>
        <NewReport />
      </Suspense>
    </div>
  );
}
