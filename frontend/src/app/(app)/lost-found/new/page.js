'use client';

import { Suspense } from 'react';
import Link from 'next/link';
import { useRouter, useSearchParams } from 'next/navigation';
import PetReportForm from '@/components/lostfound/PetReportForm';
import Spinner from '@/components/Spinner';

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
      <Link href="/lost-found" className="text-sm font-semibold text-brand-700 hover:underline">
        ← Back to Lost &amp; Found
      </Link>
      {/* useSearchParams needs a Suspense boundary in the app router */}
      <Suspense fallback={<Spinner />}>
        <NewReport />
      </Suspense>
    </div>
  );
}
