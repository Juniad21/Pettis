// Edit a listing.
// Feature: Pet Adoption.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams, useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import AdoptionForm from '@/features/adoption/components/AdoptionForm';
import { EmptyState, ErrorBanner, ModuleHeader } from '@/components/ui/CareUi';
import Spinner from '@/components/ui/Spinner';
import WithTips from '@/components/ui/WithTips';

export default function EditAdoptionListingPage() {
  const { id } = useParams();
  const router = useRouter();
  const [listing, setListing] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    api(`/api/adoption/listings/${id}`)
      .then((l) => {
        if (cancelled) return;
        setListing(l);
        setError('');
      })
      .catch((e) => !cancelled && setError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [id, reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  async function save(payload) {
    await api(`/api/adoption/listings/${id}`, { method: 'PUT', body: payload });
    router.push(`/adoption/${id}`);
  }

  if (loading && !listing) return <Spinner />;
  if (error && !listing) return <ErrorBanner message={error} onRetry={reload} />;

  return (
    <WithTips topic="adoption">
      <Link href={`/adoption/${id}`} className="back-link">
        ← Back to listing
      </Link>
      <ModuleHeader icon="pencil" tone="amber" title={`Edit ${listing.name}`} />
      {!listing.mine ? (
        <EmptyState emoji="lock" title="Listing not found">
          Only the person who posted this listing can edit it.
        </EmptyState>
      ) : listing.status === 'ADOPTED' ? (
        <EmptyState emoji="party" title="Already adopted">
          An adopted listing can no longer be edited.
        </EmptyState>
      ) : (
        <AdoptionForm initial={listing} onSubmit={save} submitLabel="Save changes" editing />
      )}
    </WithTips>
  );
}
