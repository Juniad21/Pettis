// Find a pet to adopt.
// Feature: Pet Adoption.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import ModuleTiles from '@/components/ModuleTiles';
import OptionCards from '@/components/ui/OptionCards';
import { GENDERS, LISTING_STATUS, SIZES, SPECIES, ageMonthsLabel, speciesMeta } from '@/lib/careFormat';
import { EmptyState, ErrorBanner, ModuleHeader, Pager, StatusChip } from '@/components/ui/CareUi';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import SafeImage from '@/components/ui/SafeImage';

const PAGE_SIZE = 12;
const EMPTY_FILTERS = { species: '', gender: '', petSize: '', city: '', q: '', maxAgeMonths: '', status: 'AVAILABLE' };

export default function AdoptionBrowsePage() {
  const [draft, setDraft] = useState(EMPTY_FILTERS);
  const [filters, setFilters] = useState(EMPTY_FILTERS);
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    const params = new URLSearchParams({ page: String(page), size: String(PAGE_SIZE) });
    Object.entries(filters).forEach(([k, v]) => {
      if (v !== '' && v !== null) params.set(k, String(v).trim());
    });
    api(`/api/adoption/listings?${params}`)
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
  }, [filters, page, reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);
  const set = (key) => (e) => setDraft((d) => ({ ...d, [key]: e.target.value }));

  // Dropdowns apply at once; text fields apply on "Search"
  const setNow = (key) => (e) => {
    const value = e.target.value;
    setDraft((d) => ({ ...d, [key]: value }));
    setFilters((f) => ({ ...f, [key]: value }));
    setPage(0);
  };

  function apply(e) {
    e.preventDefault();
    setPage(0);
    setFilters(draft);
  }

  function clear() {
    setDraft(EMPTY_FILTERS);
    setFilters(EMPTY_FILTERS);
    setPage(0);
  }

  const items = data?.items || [];

  return (
    <div className="space-y-6">
      <ModuleHeader icon="home" tone="amber" pets={['dog', 'cat', 'rabbit']} title="Adopt a pet" subtitle="Meet pets that are looking for a home, or find a home for yours.">
        <Link href="/adoption/mine" className="btn-outline">
          My listings and requests
        </Link>
        <Link href="/adoption/new" className="btn-primary">
          <Emoji name="plus" size={20} decorative /> List a pet
        </Link>
      </ModuleHeader>

      <ModuleTiles of="adoption" />

      <form onSubmit={apply} className="card grid gap-3 p-4 sm:grid-cols-2 lg:grid-cols-4">
        <div className="sm:col-span-2 lg:col-span-4">
          <OptionCards
            legend="Which animal?"
            options={[{ value: '', label: 'All', icon: 'paw' }, ...SPECIES.filter((s) => s.value !== 'OTHER')]}
            value={draft.species}
            onChange={(value) => setNow('species')({ target: { value } })}
            columns={5}
            compact
          />
        </div>
        <div className="lg:col-span-2">
          <label className="label" htmlFor="f-q">Search</label>
          <input id="f-q" className="input" value={draft.q} onChange={set('q')} placeholder="Name, breed or description" maxLength={100} />
        </div>
        <div>
          <label className="label" htmlFor="f-city">City or area</label>
          <input id="f-city" className="input" value={draft.city} onChange={set('city')} placeholder="Dhaka" maxLength={80} />
        </div>
        <div>
          <label className="label" htmlFor="f-age">Max age (months)</label>
          <input id="f-age" type="number" min={0} max={600} className="input" value={draft.maxAgeMonths} onChange={set('maxAgeMonths')} />
        </div>

        <div className="sm:col-span-2">
          <OptionCards
            legend="Boy or girl?"
            options={[{ value: '', label: 'Any' }, ...GENDERS]}
            value={draft.gender}
            onChange={(value) => setNow('gender')({ target: { value } })}
            columns={4}
            compact
          />
        </div>
        <div className="sm:col-span-2">
          <OptionCards
            legend="Size"
            options={[{ value: '', label: 'Any' }, ...SIZES.map((s) => ({ value: s.value, label: s.label }))]}
            value={draft.petSize}
            onChange={(value) => setNow('petSize')({ target: { value } })}
            columns={4}
            compact
          />
        </div>
        <div className="sm:col-span-2 lg:col-span-4">
          <OptionCards
            legend="Show"
            options={[
              { value: 'AVAILABLE', label: 'Looking for a home', icon: 'home' },
              { value: 'PENDING', label: 'On hold', icon: 'clock' },
              { value: 'ADOPTED', label: 'Already adopted', icon: 'heart-green' },
            ]}
            value={draft.status}
            onChange={(value) => setNow('status')({ target: { value } })}
            columns={3}
            compact
          />
        </div>
        <div className="flex gap-2 sm:col-span-2 lg:col-span-4">
          <button type="submit" className="btn-primary">
            Search
          </button>
          <button type="button" className="btn-outline" onClick={clear}>
            Clear filters
          </button>
        </div>
      </form>

      <ErrorBanner message={error} onRetry={reload} />

      {loading && !data ? (
        <Spinner />
      ) : items.length === 0 && !error ? (
        <EmptyState emoji="home" title="No pets match these filters">
          Try clearing some filters, or{' '}
          <Link href="/adoption/new" className="font-semibold text-brand-700 hover:underline">
            list a pet for adoption
          </Link>
          .
        </EmptyState>
      ) : (
        <div className={`auto-grid ${loading ? 'opacity-60' : ''}`}>
          {items.map((l) => (
            <Link key={l.id} href={`/adoption/${l.id}`} className="card card-link overflow-hidden">
              {l.firstPhotoUrl ? (
                <SafeImage src={l.firstPhotoUrl} alt={l.name} className="aspect-[4/3] w-full" fallbackEmoji="home" />
              ) : (
                <div className="flex aspect-[4/3] w-full items-center justify-center bg-mint-100 text-6xl" aria-hidden="true">
                  <Emoji name={speciesMeta(l.species).icon} decorative />
                </div>
              )}
              <div className="space-y-1 p-4">
                <div className="flex items-center justify-between gap-2">
                  <h3 className="truncate text-xl font-extrabold text-brand-900">{l.name}</h3>
                  <StatusChip meta={LISTING_STATUS} value={l.status} />
                </div>
                <p className="text-sm text-slate-600">
                  {speciesMeta(l.species).label}
                  {l.breed ? ` · ${l.breed}` : ''} · {ageMonthsLabel(l.ageMonths)}
                </p>
                <p className="text-sm text-slate-600"><Emoji name="pin" decorative /> {[l.area, l.city].filter(Boolean).join(', ')}</p>
                <p className="pt-2 font-bold text-brand-700">Meet {l.name}</p>
              </div>
            </Link>
          ))}
        </div>
      )}

      <Pager page={page} totalPages={data?.totalPages} onChange={setPage} />
    </div>
  );
}
