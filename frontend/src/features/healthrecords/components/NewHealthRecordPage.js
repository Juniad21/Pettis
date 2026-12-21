// Add a health entry.
// Feature: Health Records.
'use client';

import { Suspense } from 'react';
import Link from 'next/link';
import { useRouter, useSearchParams } from 'next/navigation';
import HealthRecordForm from '@/features/healthrecords/components/HealthRecordForm';
import Spinner from '@/components/ui/Spinner';

function NewHealthRecord() {
  const router = useRouter();
  const params = useSearchParams();

  return (
    <HealthRecordForm
      defaultPetId={params.get('petId')}
      defaultType={params.get('type')}
      onSaved={() => router.push('/health-records')}
    />
  );
}

export default function NewHealthRecordPage() {
  return (
    <div className="space-y-4">
      <Link href="/health-records" className="back-link">
        ← Back to Health Records
      </Link>
      {/* useSearchParams needs a Suspense boundary in the app router */}
      <Suspense fallback={<Spinner />}>
        <NewHealthRecord />
      </Suspense>
    </div>
  );
}
