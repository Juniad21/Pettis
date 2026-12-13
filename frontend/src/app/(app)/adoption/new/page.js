'use client';

import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import AdoptionForm from '@/components/care/AdoptionForm';
import { ModuleHeader } from '@/components/care/CareUi';

export default function NewAdoptionListingPage() {
  const router = useRouter();

  async function create(payload) {
    const created = await api('/api/adoption/listings', { method: 'POST', body: payload });
    router.push(`/adoption/${created.id}`);
  }

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <Link href="/adoption" className="text-sm font-semibold text-brand-700 hover:underline">
        ← Adoption
      </Link>
      <ModuleHeader badge="Module 3 · Adoption" title="List a pet for adoption" subtitle="You can have up to 5 active listings." />
      <AdoptionForm onSubmit={create} submitLabel="Publish listing" />
    </div>
  );
}
