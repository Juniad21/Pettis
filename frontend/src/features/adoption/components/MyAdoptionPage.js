// The user's listings and requests.
// Feature: Pet Adoption.
// FLOW: GET /api/adoption/mine -> { listings, sentRequests } from AdoptionService.mine.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { LISTING_STATUS, REQUEST_STATUS, ageMonthsLabel, speciesMeta } from '@/lib/careFormat';
import { EmptyState, ErrorBanner, ModuleHeader, StatusChip } from '@/components/ui/CareUi';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import { confirmAction } from '@/components/ui/Modal';
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import SafeImage from '@/components/ui/SafeImage';

export default function MyAdoptionPage() {
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [actionError, setActionError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    api('/api/adoption/mine')
      .then((res) => {
        if (cancelled) return;
        setData(res);
        setError('');
      })
      .catch((e) => !cancelled && setError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  // Used by Withdraw and Cancel. MODIFY: a new button can call run('/api/...', 'Are you sure?') for any PATCH endpoint.
  async function run(path, confirmText) {
    if (!(await confirmAction(confirmText))) return;
    setActionError('');
    try {
      await api(path, { method: 'PATCH' });
      reload();
    } catch (e) {
      setActionError(e.message);
    }
  }

  if (loading && !data) return <Spinner />;

  const listings = data?.listings || [];
  const sent = data?.sentRequests || [];

  return (
    <div className="space-y-6">
      <ModuleHeader icon="clipboard" tone="amber" title="My listings and requests" subtitle="Answer people who want to adopt, and follow your own requests.">
        <Link href="/adoption" className="btn-outline">
          Browse pets
        </Link>
        <Link href="/adoption/new" className="btn-primary">
          <Emoji name="plus" size={20} decorative /> List a pet
        </Link>
      </ModuleHeader>

      <ErrorBanner message={error} onRetry={reload} />
      {actionError && <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{actionError}</p>}

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-brand-900">My listings</h2>
        {listings.length === 0 ? (
          <EmptyState emoji="home" title="You have not listed any pets" action={{ label: 'List a pet', href: '/adoption/new', icon: 'plus' }}>
            Rehoming a pet? Create a listing and adopters can send you requests.
          </EmptyState>
        ) : (
          <ul className="space-y-3">
            {listings.map(({ listing: l, pendingRequests }) => (
              <li key={l.id} className="card flex flex-wrap items-center gap-4 p-4">
                {l.firstPhotoUrl ? (
                  <SafeImage src={l.firstPhotoUrl} alt={l.name} className="h-14 w-14 rounded-2xl" fallbackEmoji="home" />
                ) : (
                  <span className="flex h-14 w-14 items-center justify-center rounded-lg bg-mint-100 text-2xl" aria-hidden="true">
                    <Emoji name={speciesMeta(l.species).icon} decorative />
                  </span>
                )}
                <div className="min-w-0 flex-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <Link href={`/adoption/${l.id}`} className="inline-flex min-h-[44px] items-center font-bold text-slate-900 hover:underline">
                      {l.name}
                    </Link>
                    <StatusChip meta={LISTING_STATUS} value={l.status} />
                    {pendingRequests > 0 && (
                      <span className="badge bg-danger-600 text-white">
                        {pendingRequests} pending request{pendingRequests > 1 ? 's' : ''}
                      </span>
                    )}
                  </div>
                  <p className="text-sm text-slate-600">
                    {speciesMeta(l.species).label} · {ageMonthsLabel(l.ageMonths)} · {l.city}
                  </p>
                </div>
                <DateTimeBadge value={l.createdAt} column />
                <div className="flex gap-2">
                  <Link href={`/adoption/${l.id}`} className="btn-outline">
                    Requests
                  </Link>
                  {(l.status === 'AVAILABLE' || l.status === 'PENDING') && (
                    <button
                      type="button"
                      className="btn-outline"
                      onClick={() =>
                        run(`/api/adoption/listings/${l.id}/withdraw`, 'Withdraw this listing? Pending requests will be declined.')
                      }
                    >
                      Withdraw
                    </button>
                  )}
                </div>
              </li>
            ))}
          </ul>
        )}
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-brand-900">Requests I sent</h2>
        {sent.length === 0 ? (
          <EmptyState emoji="love-letter" title="No requests yet">
            Found a pet you love? Open its listing and send a request.
          </EmptyState>
        ) : (
          <ul className="space-y-3">
            {sent.map((r) => (
              <li key={r.id} className="card flex flex-wrap items-center gap-4 p-4">
                <div className="min-w-0 flex-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <Link href={`/adoption/${r.listingId}`} className="inline-flex min-h-[44px] items-center font-bold text-slate-900 hover:underline">
                      {r.listingName}
                    </Link>
                    <StatusChip meta={REQUEST_STATUS} value={r.status} />
                  </div>
                  <p className="line-clamp-1 text-sm text-slate-600">{r.message}</p>
                </div>
                <DateTimeBadge value={r.createdAt} column />
                {r.status === 'PENDING' && (
                  <button
                    type="button"
                    className="btn-outline"
                    onClick={() => run(`/api/adoption/requests/${r.id}/cancel`, 'Cancel this adoption request?')}
                  >
                    Cancel
                  </button>
                )}
                {r.status === 'ACCEPTED' && (
                  <Link href={`/adoption/${r.listingId}`} className="btn-primary">
                    See contact
                  </Link>
                )}
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  );
}
