'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { timeAgo } from '@/lib/format';
import { LISTING_STATUS, REQUEST_STATUS, ageMonthsLabel, speciesMeta } from '@/lib/careFormat';
import { EmptyState, ErrorBanner, ModuleHeader, StatusChip } from '@/components/care/CareUi';
import Spinner from '@/components/Spinner';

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

  async function run(path, confirmText) {
    if (!window.confirm(confirmText)) return;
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
      <ModuleHeader badge="Module 3 · Adoption" title="My listings & requests">
        <Link href="/adoption" className="btn-outline">
          Browse pets
        </Link>
        <Link href="/adoption/new" className="btn-primary">
          + List a pet
        </Link>
      </ModuleHeader>

      <ErrorBanner message={error} onRetry={reload} />
      {actionError && <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{actionError}</p>}

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900">My listings</h2>
        {listings.length === 0 ? (
          <EmptyState emoji="🏡" title="You have not listed any pets">
            Rehoming a pet? Create a listing and adopters can send you requests.
          </EmptyState>
        ) : (
          <ul className="space-y-3">
            {listings.map(({ listing: l, pendingRequests }) => (
              <li key={l.id} className="card flex flex-wrap items-center gap-4 p-4">
                {l.firstPhotoUrl ? (
                  // eslint-disable-next-line @next/next/no-img-element
                  <img src={l.firstPhotoUrl} alt={l.name} className="h-14 w-14 rounded-lg object-cover" />
                ) : (
                  <span className="flex h-14 w-14 items-center justify-center rounded-lg bg-brand-50 text-2xl" aria-hidden="true">
                    {speciesMeta(l.species).emoji}
                  </span>
                )}
                <div className="min-w-0 flex-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <Link href={`/adoption/${l.id}`} className="font-bold text-slate-900 hover:underline">
                      {l.name}
                    </Link>
                    <StatusChip meta={LISTING_STATUS} value={l.status} />
                    {pendingRequests > 0 && (
                      <span className="badge bg-red-600 text-white">
                        {pendingRequests} pending request{pendingRequests > 1 ? 's' : ''}
                      </span>
                    )}
                  </div>
                  <p className="text-xs text-slate-500">
                    {speciesMeta(l.species).label} · {ageMonthsLabel(l.ageMonths)} · {l.city} · listed {timeAgo(l.createdAt)}
                  </p>
                </div>
                <div className="flex gap-2">
                  <Link href={`/adoption/${l.id}`} className="btn-outline !py-1.5">
                    Requests
                  </Link>
                  {(l.status === 'AVAILABLE' || l.status === 'PENDING') && (
                    <button
                      type="button"
                      className="btn-outline !py-1.5"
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
        <h2 className="text-lg font-bold text-slate-900">Requests I sent</h2>
        {sent.length === 0 ? (
          <EmptyState emoji="💌" title="No requests yet">
            Found a pet you love? Open its listing and send a request.
          </EmptyState>
        ) : (
          <ul className="space-y-3">
            {sent.map((r) => (
              <li key={r.id} className="card flex flex-wrap items-center gap-4 p-4">
                <div className="min-w-0 flex-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <Link href={`/adoption/${r.listingId}`} className="font-bold text-slate-900 hover:underline">
                      {r.listingName}
                    </Link>
                    <StatusChip meta={REQUEST_STATUS} value={r.status} />
                  </div>
                  <p className="line-clamp-1 text-sm text-slate-600">{r.message}</p>
                  <p className="text-xs text-slate-400">Sent {timeAgo(r.createdAt)}</p>
                </div>
                {r.status === 'PENDING' && (
                  <button
                    type="button"
                    className="btn-outline !py-1.5"
                    onClick={() => run(`/api/adoption/requests/${r.id}/cancel`, 'Cancel this adoption request?')}
                  >
                    Cancel
                  </button>
                )}
                {r.status === 'ACCEPTED' && (
                  <Link href={`/adoption/${r.listingId}`} className="btn-primary !py-1.5">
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
