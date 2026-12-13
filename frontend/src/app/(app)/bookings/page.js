'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { timeAgo } from '@/lib/format';
import { BOOKING_STATUS, BOOKING_TABS, formatPrice, formatWhen, providerTypeMeta } from '@/lib/serviceFormat';
import { EmptyState, ErrorBanner, FieldError, ModuleHeader, Pager, Stars, StatusChip } from '@/components/care/CareUi';
import PetAvatar from '@/components/PetAvatar';
import Spinner from '@/components/Spinner';

const PAGE_SIZE = 20;

export default function MyBookingsPage() {
  const [tab, setTab] = useState('ALL');
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    const params = new URLSearchParams({ page: String(page), size: String(PAGE_SIZE) });
    if (tab !== 'ALL') params.set('status', tab);
    api(`/api/bookings?${params}`)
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
  }, [tab, page, reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  function replace(updated) {
    setData((d) => (d ? { ...d, items: d.items.map((b) => (b.id === updated.id ? updated : b)) } : d));
  }

  const items = data?.items || [];

  return (
    <div className="space-y-6">
      <ModuleHeader badge="Module 3 · Services" title="My bookings" subtitle="Your requests to vet clinics, groomers and trainers.">
        <Link href="/services" className="btn-primary">
          + Book a service
        </Link>
      </ModuleHeader>

      <div className="flex flex-wrap gap-2" role="tablist">
        {BOOKING_TABS.map((t) => (
          <button
            key={t}
            type="button"
            role="tab"
            aria-selected={tab === t}
            onClick={() => {
              setTab(t);
              setPage(0);
            }}
            className={`rounded-full px-3 py-1.5 text-sm font-semibold transition ${
              tab === t ? 'bg-brand-700 text-white' : 'bg-white text-slate-600 ring-1 ring-slate-200 hover:bg-slate-50'
            }`}
          >
            {t === 'ALL' ? 'All' : BOOKING_STATUS[t].label}
          </button>
        ))}
      </div>

      <ErrorBanner message={error} onRetry={reload} />

      {loading && !data ? (
        <Spinner />
      ) : items.length === 0 && !error ? (
        <EmptyState emoji="📅" title="No bookings here">
          Browse services and send a booking request for one of your pets.
        </EmptyState>
      ) : (
        <ul className={`space-y-3 ${loading ? 'opacity-60' : ''}`}>
          {items.map((b) => (
            <li key={b.id}>
              <BookingCard booking={b} onChange={replace} />
            </li>
          ))}
        </ul>
      )}

      <Pager page={page} totalPages={data?.totalPages} onChange={setPage} />
    </div>
  );
}

function BookingCard({ booking: b, onChange }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [reviewOpen, setReviewOpen] = useState(false);
  const [stars, setStars] = useState(5);
  const [comment, setComment] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const meta = providerTypeMeta(b.provider.type);

  async function cancel() {
    if (!window.confirm('Cancel this booking?')) return;
    setBusy(true);
    setError('');
    try {
      onChange(await api(`/api/bookings/${b.id}/cancel`, { method: 'PATCH' }));
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  async function review(e) {
    e.preventDefault();
    setBusy(true);
    setError('');
    setFieldErrors({});
    try {
      onChange(await api(`/api/bookings/${b.id}/review`, { method: 'POST', body: { stars, comment } }));
      setReviewOpen(false);
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="card space-y-3 p-4">
      <div className="flex items-start gap-4">
        <PetAvatar name={b.pet.name} photoUrl={b.pet.photoUrl} size="h-12 w-12" />
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-2">
            <h3 className="font-bold text-slate-900">{b.offering.name}</h3>
            <StatusChip meta={BOOKING_STATUS} value={b.status} />
          </div>
          <p className="text-xs text-slate-500">
            {meta.emoji}{' '}
            <Link href={`/services/${b.provider.id}`} className="font-semibold text-brand-700 hover:underline">
              {b.provider.businessName}
            </Link>{' '}
            · for {b.pet.name} · {formatPrice(b.priceQuoted)}
          </p>
          <p className="mt-1 text-sm text-slate-700">
            {b.confirmedTime ? (
              <>
                <span className="font-semibold">Confirmed:</span> {formatWhen(b.confirmedTime)}
                {b.confirmedTime !== b.preferredTime && (
                  <span className="text-xs text-slate-500"> (you asked for {formatWhen(b.preferredTime)})</span>
                )}
              </>
            ) : (
              <>
                <span className="font-semibold">Requested:</span> {formatWhen(b.preferredTime)}
              </>
            )}
          </p>
          {b.notes && <p className="mt-1 text-sm text-slate-500">Your notes: {b.notes}</p>}
          {b.providerNote && (
            <p className="mt-1 rounded-lg bg-slate-50 px-3 py-2 text-sm text-slate-700">
              <span className="font-semibold">{b.provider.businessName}:</span> {b.providerNote}
            </p>
          )}
          {b.status === 'CONFIRMED' && b.provider.phone && (
            <p className="mt-1 text-xs text-slate-500">📞 {b.provider.phone}</p>
          )}
          {b.review && (
            <div className="mt-2 flex items-center gap-2 text-sm text-slate-600">
              <Stars value={b.review.stars} /> {b.review.comment && <span>“{b.review.comment}”</span>}
            </div>
          )}
        </div>
        <span className="shrink-0 text-xs text-slate-400">{timeAgo(b.updatedAt)}</span>
      </div>

      {error && <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}

      {(b.canCancel || b.canReview) && !reviewOpen && (
        <div className="flex flex-wrap gap-2">
          {b.canCancel && (
            <button type="button" className="btn-outline" onClick={cancel} disabled={busy}>
              Cancel booking
            </button>
          )}
          {b.canReview && (
            <button type="button" className="btn-primary" onClick={() => setReviewOpen(true)} disabled={busy}>
              ★ Leave a review
            </button>
          )}
        </div>
      )}

      {reviewOpen && (
        <form onSubmit={review} className="space-y-3 rounded-xl bg-slate-50 p-3">
          <div>
            <span className="label">Your rating</span>
            <div className="flex gap-1" role="radiogroup" aria-label="Stars">
              {[1, 2, 3, 4, 5].map((n) => (
                <button
                  key={n}
                  type="button"
                  role="radio"
                  aria-checked={stars === n}
                  aria-label={`${n} star${n > 1 ? 's' : ''}`}
                  onClick={() => setStars(n)}
                  className={`text-2xl ${n <= stars ? 'text-amber-500' : 'text-slate-300'}`}
                >
                  ★
                </button>
              ))}
            </div>
            <FieldError errors={fieldErrors} name="stars" />
          </div>
          <div>
            <label className="label" htmlFor={`rv-${b.id}`}>
              Comment (optional)
            </label>
            <textarea
              id={`rv-${b.id}`}
              className="input min-h-[70px]"
              value={comment}
              onChange={(e) => setComment(e.target.value)}
              maxLength={500}
            />
            <FieldError errors={fieldErrors} name="comment" />
          </div>
          <div className="flex gap-2">
            <button type="submit" className="btn-primary" disabled={busy}>
              {busy ? 'Saving...' : 'Submit review'}
            </button>
            <button type="button" className="btn-outline" onClick={() => setReviewOpen(false)} disabled={busy}>
              Not now
            </button>
          </div>
        </form>
      )}
    </div>
  );
}
