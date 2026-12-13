'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import { timeAgo } from '@/lib/format';
import { TRANSPORT_STATUS, formatPrice, formatWhen, numberOrNull, vehicleLabel } from '@/lib/serviceFormat';
import { EmptyState, ErrorBanner, FieldError, ModuleHeader, Pager, StatusChip } from '@/components/care/CareUi';
import Spinner from '@/components/Spinner';

const PAGE_SIZE = 20;

export default function ProviderTransportPage() {
  const { isProvider, providerType, loading: authLoading } = useAuth();
  const [view, setView] = useState('board'); // 'board' | 'accepted'
  const [city, setCity] = useState('');
  const [appliedCity, setAppliedCity] = useState('');
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);
  const [accepting, setAccepting] = useState(null); // board item being accepted

  const allowed = isProvider && providerType === 'TRANSPORT';

  useEffect(() => {
    if (authLoading || !allowed) {
      setLoading(false);
      return undefined;
    }
    let cancelled = false;
    setLoading(true);
    const params = new URLSearchParams({ page: String(page), size: String(PAGE_SIZE) });
    if (view === 'board' && appliedCity) params.set('city', appliedCity);
    const path = view === 'board' ? '/api/transport/board' : '/api/transport/accepted';
    api(`${path}?${params}`)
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
  }, [authLoading, allowed, view, appliedCity, page, reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  function switchView(v) {
    setView(v);
    setPage(0);
    setData(null);
  }

  function search(e) {
    e.preventDefault();
    setPage(0);
    setAppliedCity(city.trim());
  }

  if (authLoading) return <Spinner />;
  if (!allowed) {
    return (
      <EmptyState emoji="🔒" title="Transport providers only">
        The transport board is for pet transport provider accounts.
      </EmptyState>
    );
  }

  const items = data?.items || [];

  return (
    <div className="space-y-6">
      <ModuleHeader
        badge="Module 3 · Pet Transport"
        title="Transport board"
        subtitle="Open requests from pet owners. The first provider to accept gets the job."
      />

      <div className="flex flex-wrap gap-2" role="tablist">
        {[
          { value: 'board', label: 'Open requests' },
          { value: 'accepted', label: 'Accepted jobs' },
        ].map((t) => (
          <button
            key={t.value}
            type="button"
            role="tab"
            aria-selected={view === t.value}
            onClick={() => switchView(t.value)}
            className={`rounded-full px-3 py-1.5 text-sm font-semibold transition ${
              view === t.value ? 'bg-brand-700 text-white' : 'bg-white text-slate-600 ring-1 ring-slate-200 hover:bg-slate-50'
            }`}
          >
            {t.label}
          </button>
        ))}
      </div>

      {view === 'board' && (
        <form onSubmit={search} className="card flex flex-wrap items-end gap-3 p-4">
          <div className="min-w-[12rem] flex-1">
            <label className="label" htmlFor="tb-city">
              City
            </label>
            <input
              id="tb-city"
              className="input"
              value={city}
              onChange={(e) => setCity(e.target.value)}
              placeholder="e.g. Dhaka (matches the pickup address)"
              maxLength={80}
            />
          </div>
          <button type="submit" className="btn-primary">
            Filter
          </button>
          <button type="button" className="btn-outline" onClick={reload}>
            Refresh
          </button>
        </form>
      )}

      <ErrorBanner message={error} onRetry={reload} />

      {loading && !data ? (
        <Spinner />
      ) : items.length === 0 && !error ? (
        <EmptyState emoji="🚐" title={view === 'board' ? 'No open requests' : 'No accepted jobs yet'}>
          {view === 'board'
            ? 'New requests from pet owners show up here. You also get a notification for requests in your city.'
            : 'Jobs you accept from the board appear here with the owner’s phone number.'}
        </EmptyState>
      ) : view === 'board' ? (
        <ul className={`space-y-3 ${loading ? 'opacity-60' : ''}`}>
          {items.map((r) => (
            <li key={r.id} className="card space-y-2 p-4">
              <div className="flex flex-wrap items-start justify-between gap-2">
                <div>
                  <h3 className="font-bold text-slate-900">
                    {r.petSpecies} · {r.petName}
                    {r.petWeightKg != null && <span className="font-normal text-slate-500"> · {r.petWeightKg} kg</span>}
                  </h3>
                  <p className="text-sm text-slate-700">
                    {r.pickupAddress} → {r.destinationAddress}
                  </p>
                  <p className="text-xs text-slate-500">
                    Pickup {formatWhen(r.pickupTime)} · {vehicleLabel(r.vehiclePreference)}
                    {r.needsCarrier && ' · needs a carrier'}
                    {r.ownerRidesAlong && ' · owner rides along'} · by {r.ownerName}
                  </p>
                </div>
                <div className="text-right">
                  <p className="text-sm font-semibold text-slate-800">
                    {r.budgetAmount != null ? `Budget ${formatPrice(r.budgetAmount)}` : 'No budget given'}
                  </p>
                  <p className="text-xs text-slate-400">{timeAgo(r.createdAt)}</p>
                </div>
              </div>
              {r.specialNeeds && (
                <p className="rounded-lg bg-amber-50 px-3 py-2 text-sm text-amber-800">⚠️ {r.specialNeeds}</p>
              )}
              <button type="button" className="btn-primary" onClick={() => setAccepting(r)}>
                Accept
              </button>
            </li>
          ))}
        </ul>
      ) : (
        <ul className={`space-y-3 ${loading ? 'opacity-60' : ''}`}>
          {items.map((t) => (
            <li key={t.id}>
              <Link href={`/transport/${t.id}`} className="card block space-y-1 p-4 transition hover:shadow-lg">
                <div className="flex flex-wrap items-center gap-2">
                  <h3 className="font-bold text-slate-900">
                    {t.pet.species} · {t.pet.name}
                  </h3>
                  <StatusChip meta={TRANSPORT_STATUS} value={t.status} />
                </div>
                <p className="text-sm text-slate-700">
                  {t.pickupAddress} → {t.destinationAddress}
                </p>
                <p className="text-xs text-slate-500">
                  Pickup {formatWhen(t.pickupTime)} · your price {formatPrice(t.quotedPrice)}
                </p>
                <p className="text-sm font-semibold text-emerald-700">
                  {t.ownerName} · 📞 {t.contactPhone}
                </p>
              </Link>
            </li>
          ))}
        </ul>
      )}

      <Pager page={page} totalPages={data?.totalPages} onChange={setPage} />

      {accepting && (
        <AcceptDialog
          request={accepting}
          onClose={() => setAccepting(null)}
          onAccepted={() => {
            setAccepting(null);
            switchView('accepted');
          }}
          onGone={() => {
            setAccepting(null);
            reload();
          }}
        />
      )}
    </div>
  );
}

function AcceptDialog({ request: r, onClose, onAccepted, onGone }) {
  const [price, setPrice] = useState(r.budgetAmount != null ? String(r.budgetAmount) : '');
  const [note, setNote] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [taken, setTaken] = useState(false);
  const [fieldErrors, setFieldErrors] = useState({});

  async function submit(e) {
    e.preventDefault();
    setBusy(true);
    setError('');
    setFieldErrors({});
    try {
      await api(`/api/transport/${r.id}/accept`, {
        method: 'PATCH',
        body: { quotedPrice: numberOrNull(price), providerNote: note },
      });
      onAccepted();
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
      if (err.status === 409 || err.status === 404) setTaken(true);
      setBusy(false);
    }
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/40 p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="accept-title"
      onClick={onClose}
    >
      <form onSubmit={submit} className="card w-full max-w-md space-y-4 p-5" onClick={(e) => e.stopPropagation()}>
        <h2 id="accept-title" className="text-lg font-bold text-slate-900">
          Accept transport for {r.petName}
        </h2>
        <p className="text-sm text-slate-600">
          {r.pickupAddress} → {r.destinationAddress}
          <br />
          Pickup {formatWhen(r.pickupTime)}
        </p>
        <div>
          <label className="label" htmlFor="acc-price">
            Your price (৳)
          </label>
          <input
            id="acc-price"
            className="input"
            type="number"
            min={0}
            step="0.01"
            value={price}
            onChange={(e) => setPrice(e.target.value)}
            required
          />
          <FieldError errors={fieldErrors} name="quotedPrice" />
        </div>
        <div>
          <label className="label" htmlFor="acc-note">
            Note to the owner (optional)
          </label>
          <input
            id="acc-note"
            className="input"
            value={note}
            onChange={(e) => setNote(e.target.value)}
            maxLength={300}
            placeholder="e.g. AC car with a large crate"
          />
          <FieldError errors={fieldErrors} name="providerNote" />
        </div>
        {error && Object.keys(fieldErrors).length === 0 && (
          <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>
        )}
        <p className="text-[11px] text-slate-500">
          After you accept, you will see the owner&rsquo;s phone number. Please keep it private.
        </p>
        <div className="flex gap-2">
          {taken ? (
            <button type="button" className="btn-primary" onClick={onGone}>
              Back to the board
            </button>
          ) : (
            <button type="submit" className="btn-primary" disabled={busy}>
              {busy ? 'Accepting...' : 'Accept job'}
            </button>
          )}
          <button type="button" className="btn-outline" onClick={onClose} disabled={busy}>
            Cancel
          </button>
        </div>
      </form>
    </div>
  );
}
