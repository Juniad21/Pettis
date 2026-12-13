'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { GENDERS, LISTING_STATUS, SIZES, SPECIES, ageMonthsLabel, speciesMeta } from '@/lib/careFormat';
import { EmptyState, ErrorBanner, ModuleHeader, Pager, StatusChip } from '@/components/care/CareUi';
import Spinner from '@/components/Spinner';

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
      <ModuleHeader badge="Module 3 · Adoption" title="Adopt a pet" subtitle="Give a pet a second chance at a loving home.">
        <Link href="/adoption/mine" className="btn-outline">
          My listings &amp; requests
        </Link>
        <Link href="/adoption/new" className="btn-primary">
          + List a pet
        </Link>
      </ModuleHeader>

      <form onSubmit={apply} className="card grid gap-3 p-4 sm:grid-cols-2 lg:grid-cols-4">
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
        <Select id="f-species" label="Species" value={draft.species} onChange={setNow('species')} options={SPECIES} />
        <Select id="f-gender" label="Gender" value={draft.gender} onChange={setNow('gender')} options={GENDERS} />
        <Select id="f-size" label="Size" value={draft.petSize} onChange={setNow('petSize')} options={SIZES} />
        <div>
          <label className="label" htmlFor="f-status">Show</label>
          <select id="f-status" className="input" value={draft.status} onChange={setNow('status')}>
            <option value="AVAILABLE">Available</option>
            <option value="PENDING">On hold</option>
            <option value="ADOPTED">Adopted (happy endings)</option>
          </select>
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
        <EmptyState emoji="🏡" title="No pets match these filters">
          Try clearing some filters, or{' '}
          <Link href="/adoption/new" className="font-semibold text-brand-700 hover:underline">
            list a pet for adoption
          </Link>
          .
        </EmptyState>
      ) : (
        <div className={`grid gap-4 sm:grid-cols-2 lg:grid-cols-3 ${loading ? 'opacity-60' : ''}`}>
          {items.map((l) => (
            <Link key={l.id} href={`/adoption/${l.id}`} className="card overflow-hidden transition hover:-translate-y-0.5 hover:shadow-lg">
              {l.firstPhotoUrl ? (
                // eslint-disable-next-line @next/next/no-img-element
                <img src={l.firstPhotoUrl} alt={l.name} className="aspect-[4/3] w-full object-cover" />
              ) : (
                <div className="flex aspect-[4/3] w-full items-center justify-center bg-brand-50 text-6xl" aria-hidden="true">
                  {speciesMeta(l.species).emoji}
                </div>
              )}
              <div className="space-y-1 p-4">
                <div className="flex items-center justify-between gap-2">
                  <h3 className="truncate font-bold text-slate-900">{l.name}</h3>
                  <StatusChip meta={LISTING_STATUS} value={l.status} />
                </div>
                <p className="text-sm text-slate-600">
                  {speciesMeta(l.species).label}
                  {l.breed ? ` · ${l.breed}` : ''} · {ageMonthsLabel(l.ageMonths)}
                </p>
                <p className="text-xs text-slate-500">📍 {[l.area, l.city].filter(Boolean).join(', ')}</p>
              </div>
            </Link>
          ))}
        </div>
      )}

      <Pager page={page} totalPages={data?.totalPages} onChange={setPage} />
    </div>
  );
}

function Select({ id, label, value, onChange, options }) {
  return (
    <div>
      <label className="label" htmlFor={id}>
        {label}
      </label>
      <select id={id} className="input" value={value} onChange={onChange}>
        <option value="">Any</option>
        {options.map((o) => (
          <option key={o.value} value={o.value}>
            {o.label}
          </option>
        ))}
      </select>
    </div>
  );
}
