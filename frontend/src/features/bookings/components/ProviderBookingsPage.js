// Bookings a provider has received.
// Feature: Services and Bookings.
'use client';

import { useCallback, useEffect, useState } from 'react';
import { api } from '@/lib/api';
import Tabs from '@/components/ui/Tabs';
import { useAuth } from '@/lib/AuthContext';
import { localDateTimeNow } from '@/lib/careFormat';
import { BOOKING_STATUS, BOOKING_TABS, formatPrice, isoToLocal, localToIso } from '@/features/bookings/utils/serviceFormat';
import { EmptyState, ErrorBanner, FieldError, ModuleHeader, Pager, Stars, StatusChip } from '@/components/ui/CareUi';
import PetAvatar from '@/components/ui/PetAvatar';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import { confirmAction } from '@/components/ui/Modal';
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import MessageButton from '@/features/bookings/components/MessageButton';

const PAGE_SIZE = 20;

export default function ProviderBookingsPage() {
  const { isProvider, loading: authLoading } = useAuth();
  const [tab, setTab] = useState('REQUESTED');
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    if (authLoading || !isProvider) {
      setLoading(false);
      return undefined;
    }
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
  }, [authLoading, isProvider, tab, page, reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  function replace(updated) {
    setData((d) => (d ? { ...d, items: d.items.map((b) => (b.id === updated.id ? updated : b)) } : d));
  }

  if (authLoading) return <Spinner />;
  if (!isProvider) {
    return (
      <EmptyState emoji="lock" title="Provider accounts only">
        This inbox is for service provider accounts.
      </EmptyState>
    );
  }

  const items = data?.items || [];

  return (
    <div className="space-y-6">
      <ModuleHeader icon="calendar" tone="blue" title="Booking requests" subtitle="Pet owners who want to book you. Confirm a time or decline." />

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
        <EmptyState emoji="mailbox" title="Nothing here">
          New booking requests from pet owners show up in this inbox.
        </EmptyState>
      ) : (
        <ul className={`space-y-3 ${loading ? 'opacity-60' : ''}`}>
          {items.map((b) => (
            <li key={b.id}>
              <InboxCard booking={b} onChange={replace} />
            </li>
          ))}
        </ul>
      )}

      <Pager page={page} totalPages={data?.totalPages} onChange={setPage} />
    </div>
  );
}

function InboxCard({ booking: b, onChange }) {
  const [mode, setMode] = useState(null); // null | 'confirm' | 'decline'
  const [time, setTime] = useState(() => isoToLocal(b.preferredTime));
  const [note, setNote] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});

  async function run(path, body) {
    setBusy(true);
    setError('');
    setFieldErrors({});
    try {
      onChange(await api(`/api/bookings/${b.id}/${path}`, { method: 'PATCH', body }));
      setMode(null);
      setNote('');
    } catch (e) {
      setError(e.message);
      setFieldErrors(e.fieldErrors || {});
    } finally {
      setBusy(false);
    }
  }

  function confirm(e) {
    e.preventDefault();
    const iso = localToIso(time);
    const sameAsAsked = iso && new Date(iso).getTime() === new Date(b.preferredTime).getTime();
    run('confirm', { confirmedTime: sameAsAsked ? null : iso, providerNote: note });
  }

  function decline(e) {
    e.preventDefault();
    run('decline', { providerNote: note });
  }

  async function complete() {
    if (!(await confirmAction('Mark this booking as completed?'))) return;
    run('complete');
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
            {b.ownerName} · {b.pet.name} ({b.pet.species}) · {formatPrice(b.priceQuoted)}
          </p>
          <p className="mt-1 text-sm text-slate-700">
            <span className="font-semibold">Asked for:</span> <DateTimeBadge value={b.preferredTime} variant="text" />
            {b.confirmedTime && (
              <>
                {' '}
                · <span className="font-semibold">Confirmed:</span> <DateTimeBadge value={b.confirmedTime} variant="text" />
              </>
            )}
          </p>
          {b.notes && <p className="mt-1 rounded-lg bg-slate-50 px-3 py-2 text-sm text-slate-700">“{b.notes}”</p>}
          {b.providerNote && <p className="mt-1 text-sm text-slate-600">Your note: {b.providerNote}</p>}
          {b.review && (
            <div className="mt-2 flex items-center gap-2 text-sm text-slate-600">
              <Stars value={b.review.stars} /> {b.review.comment && <span>“{b.review.comment}”</span>}
            </div>
          )}
        </div>
        <DateTimeBadge value={b.confirmedTime || b.preferredTime} column className="hidden sm:flex" />
      </div>

      {error && Object.keys(fieldErrors).length === 0 && (
        <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>
      )}

      {mode === null && (
        <div className="flex flex-wrap gap-2">
          {b.canConfirm && (
            <button type="button" className="btn-primary" onClick={() => setMode('confirm')} disabled={busy}>
              <Emoji name="check" size={20} decorative /> Confirm a time
            </button>
          )}
          {b.canDecline && (
            <button type="button" className="btn-outline" onClick={() => setMode('decline')} disabled={busy}>
              Decline
            </button>
          )}
          {b.canComplete && (
            <button type="button" className="btn-primary" onClick={complete} disabled={busy}>
              Mark completed
            </button>
          )}
          <MessageButton getUserId={() => b.otherUserId} name={b.ownerName} />
        </div>
      )}

      {mode === 'confirm' && (
        <form onSubmit={confirm} className="space-y-3 rounded-xl bg-slate-50 p-3">
          <div>
            <label className="label" htmlFor={`ct-${b.id}`}>
              Time (change it to suggest a different time)
            </label>
            <input
              id={`ct-${b.id}`}
              type="datetime-local"
              className="input"
              min={localDateTimeNow()}
              value={time}
              onChange={(e) => setTime(e.target.value)}
              required
            />
            <FieldError errors={fieldErrors} name="confirmedTime" />
          </div>
          <div>
            <label className="label" htmlFor={`cn-${b.id}`}>
              Note to the owner (optional)
            </label>
            <input id={`cn-${b.id}`} className="input" value={note} onChange={(e) => setNote(e.target.value)} maxLength={300} />
            <FieldError errors={fieldErrors} name="providerNote" />
          </div>
          <div className="flex gap-2">
            <button type="submit" className="btn-primary" disabled={busy}>
              {busy ? 'Saving...' : 'Confirm booking'}
            </button>
            <button type="button" className="btn-outline" onClick={() => setMode(null)} disabled={busy}>
              Back
            </button>
          </div>
        </form>
      )}

      {mode === 'decline' && (
        <form onSubmit={decline} className="space-y-3 rounded-xl bg-slate-50 p-3">
          <div>
            <label className="label" htmlFor={`dn-${b.id}`}>
              Reason (optional)
            </label>
            <input
              id={`dn-${b.id}`}
              className="input"
              value={note}
              onChange={(e) => setNote(e.target.value)}
              maxLength={300}
              placeholder="e.g. Fully booked that day"
            />
            <FieldError errors={fieldErrors} name="providerNote" />
          </div>
          <div className="flex gap-2">
            <button type="submit" className="btn-danger" disabled={busy}>
              {busy ? 'Saving...' : 'Decline booking'}
            </button>
            <button type="button" className="btn-outline" onClick={() => setMode(null)} disabled={busy}>
              Back
            </button>
          </div>
        </form>
      )}
    </div>
  );
}
