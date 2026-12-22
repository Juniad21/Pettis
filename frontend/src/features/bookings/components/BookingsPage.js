// The owner's bookings.
// Feature: Services and Bookings.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import Button from '@/components/ui/Button';
import StarPicker from '@/components/ui/StarPicker';
import Tabs from '@/components/ui/Tabs';
import { BOOKING_STATUS, BOOKING_TABS, formatPrice, providerTypeMeta } from '@/features/bookings/utils/serviceFormat';
import { EmptyState, ErrorBanner, FieldError, ModuleHeader, Pager, Stars, StatusChip } from '@/components/ui/CareUi';
import PetAvatar from '@/components/ui/PetAvatar';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import { confirmAction } from '@/components/ui/Modal';
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import MessageButton from '@/features/bookings/components/MessageButton';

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
      <ModuleHeader icon="calendar" tone="blue" title="My bookings" subtitle="Every request you sent to a clinic, groomer or trainer, and what happened to it.">
        <Link href="/services?type=VET_CLINIC" className="btn-primary">
          <Emoji name="hospital" size={20} decorative /> Book a clinic visit
        </Link>
        <Link href="/services?type=GROOMING" className="btn-outline">
          <Emoji name="scissors" size={20} decorative /> Book grooming
        </Link>
      </ModuleHeader>

      <Tabs
        label="Booking status"
        value={tab}
        onChange={(next) => {
          setTab(next);
          setPage(0);
        }}
        tabs={BOOKING_TABS.map((t) => ({ value: t, label: t === 'ALL' ? 'All' : BOOKING_STATUS[t].label }))}
      />

      <ErrorBanner message={error} onRetry={reload} />

      {loading && !data ? (
        <Spinner />
      ) : items.length === 0 && !error ? (
        <EmptyState emoji="calendar" title="No bookings here">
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
    if (!(await confirmAction('Cancel this booking?'))) return;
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
            <h3 className="font-bold text-brand-900">{b.offering.name}</h3>
            <StatusChip meta={BOOKING_STATUS} value={b.status} />
          </div>
          <p className="text-sm text-slate-600">
            <Emoji name={meta.icon} decorative />{' '}
            <Link href={`/services/${b.provider.id}?type=${b.provider.type}`} className="font-semibold text-brand-700 hover:underline">
              {b.provider.businessName}
            </Link>{' '}
            · for {b.pet.name} · {formatPrice(b.priceQuoted)}
          </p>
          <p className="mt-1 text-sm text-slate-700">
            {b.confirmedTime ? (
              <>
                <span className="font-semibold">Confirmed:</span> <DateTimeBadge value={b.confirmedTime} variant="text" />
                {b.confirmedTime !== b.preferredTime && (
                  <span className="text-sm text-slate-600"> (you asked for <DateTimeBadge value={b.preferredTime} variant="text" />)</span>
                )}
              </>
            ) : (
              <>
                <span className="font-semibold">Requested:</span> <DateTimeBadge value={b.preferredTime} variant="text" />
              </>
            )}
          </p>
          {b.notes && <p className="mt-1 text-sm text-slate-600">Your notes: {b.notes}</p>}
          {b.providerNote && (
            <p className="mt-1 rounded-lg bg-slate-50 px-3 py-2 text-sm text-slate-700">
              <span className="font-semibold">{b.provider.businessName}:</span> {b.providerNote}
            </p>
          )}
          {b.status === 'CONFIRMED' && b.provider.phone && (
            <p className="mt-1 text-sm text-slate-600"><Emoji name="phone" decorative /> {b.provider.phone}</p>
          )}
          {b.review && (
            <div className="mt-2 flex items-center gap-2 text-sm text-slate-600">
              <Stars value={b.review.stars} /> {b.review.comment && <span>“{b.review.comment}”</span>}
            </div>
          )}
        </div>
        <DateTimeBadge value={b.confirmedTime || b.preferredTime} column className="hidden sm:flex" />
      </div>

      {error && <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>}

      {!reviewOpen && (
        <div className="flex flex-wrap gap-2">
          <MessageButton getUserId={() => b.otherUserId} name={b.provider.businessName} />
          {b.canCancel && (
            <button type="button" className="btn-outline" onClick={cancel} disabled={busy}>
              Cancel booking
            </button>
          )}
          {b.canReview && (
            <button type="button" className="btn-primary" onClick={() => setReviewOpen(true)} disabled={busy}>
              <Emoji name="star" decorative /> Leave a review
            </button>
          )}
        </div>
      )}

      {reviewOpen && (
        <form onSubmit={review} className="space-y-3 rounded-xl bg-slate-50 p-3">
          <StarPicker value={stars} onChange={setStars} error={fieldErrors.stars} />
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
            <Button type="submit" variant="accent" icon="star" loading={busy}>
              Send my review
            </Button>
            <button type="button" className="btn-outline" onClick={() => setReviewOpen(false)} disabled={busy}>
              Not now
            </button>
          </div>
        </form>
      )}
    </div>
  );
}
