// List a pet for adoption.
// Feature: Pet Adoption.
'use client';

import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import AdoptionForm from '@/features/adoption/components/AdoptionForm';
import { ModuleHeader } from '@/components/ui/CareUi';
import WithTips from '@/components/ui/WithTips';

export default function NewAdoptionListingPage() {
  const router = useRouter();

  async function create(payload) {
    const created = await api('/api/adoption/listings', { method: 'POST', body: payload });
    router.push(`/adoption/${created.id}`);
  }

  return (
    <WithTips topic="adoption">
      <Link href="/adoption" className="back-link">
        ← Adoption
      </Link>
      <ModuleHeader icon="home" tone="amber" pets={['cat', 'dog']} title="List a pet for adoption" subtitle="Tell people about the pet. You can have up to 5 active listings." />
      <AdoptionForm onSubmit={create} submitLabel="Publish listing" />
    </WithTips>
  );
}
