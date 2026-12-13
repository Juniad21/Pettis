'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { DISCOVERABLE_TYPES, SORTS, formatPrice, providerTypeMeta } from '@/lib/serviceFormat';
import { EmptyState, ErrorBanner, FieldError, ModuleHeader, Pager, Stars } from '@/components/care/CareUi';
import Spinner from '@/components/Spinner';

const PAGE_SIZE = 12;

export default function ServicesPage() {
  const [type, setType] = useState('ALL');
  const [city, setCity] = useState('');
  const [q, setQ] = useState('');
  const [sort, setSort] = useState('rating');
  const [location, setLocation] = useState(null); // { lat, lng }
  const [locating, setLocating] = useState(false);
  const [locationError, setLocationError] = useState('');
  const [applied, setApplied] = useState({ city: '', q: '' });
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    const params = new URLSearchParams({ page: String(page), size: String(PAGE_SIZE), sort });
    if (type !== 'ALL') params.set('type', type);
    if (applied.city) params.set('city', applied.city);
    if (applied.q) params.set('q', applied.q);
    if (location) {
      params.set('lat', String(location.lat));
      params.set('lng', String(location.lng));
    }
    api(`/api/services/providers?${params}`)
      .then((res) => {
        if (cancelled) return;
        setData(res);
        setError('');
        setFieldErrors({});
      })
      .catch((e) => {
        if (cancelled) return;
        setError(e.message);
        setFieldErrors(e.fieldErrors || {});
      })
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [type, sort, applied, location, page, reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  function search(e) {
    e.preventDefault();
    setPage(0);
    setApplied({ city: city.trim(), q: q.trim() });
  }

  function chooseType(t) {
    setType(t);
    setPage(0);
  }

  function chooseSort(value) {
    if (value === 'distance' && !location) {
      locateMe(true);
      return;
    }
    setSort(value);
    setPage(0);
  }

  function locateMe(thenSortByDistance = true) {
    if (typeof navigator === 'undefined' || !navigator.geolocation) {
      setLocationError('Your browser cannot share its location.');
      return;
    }
    setLocating(true);
    setLocationError('');
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        setLocation({
          lat: Math.round(pos.coords.latitude * 1e5) / 1e5,
          lng: Math.round(pos.coords.longitude * 1e5) / 1e5,
        });
        if (thenSortByDistance) setSort('distance');
        setPage(0);
        setLocating(false);
      },
      () => {
        setLocationError('Location permission was denied. You can still search by city.');
        setLocating(false);
      },
      { enableHighAccuracy: false, timeout: 10000 }
    );
  }

  function clearLocation() {
    setLocation(null);
    if (sort === 'distance') setSort('rating');
    setPage(0);
  }

  const items = data?.items || [];

  return (
    <div className="space-y-6">
      <ModuleHeader
        badge="Module 3 · Services"
        title="Pet services"
        subtitle="Find vet clinics, groomers and trainers near you and request a booking."
      >
        <Link href="/bookings" className="btn-outline">
          My bookings
        </Link>
        <Link href="/transport" className="btn-outline">
          Pet transport
        </Link>
      </ModuleHeader>

      <div className="flex flex-wrap gap-2" role="tablist" aria-label="Service type">
        {[{ value: 'ALL', short: 'All', emoji: '🐾' }, ...DISCOVERABLE_TYPES].map((t) => (
          <button
            key={t.value}
            type="button"
            role="tab"
            aria-selected={type === t.value}
            onClick={() => chooseType(t.value)}
            className={`rounded-full px-3 py-1.5 text-sm font-semibold transition ${
              type === t.value
                ? 'bg-brand-700 text-white'
                : 'bg-white text-slate-600 ring-1 ring-slate-200 hover:bg-slate-50'
            }`}
          >
            <span aria-hidden="true">{t.emoji}</span> {t.short}
          </button>
        ))}
      </div>

      <form onSubmit={search} className="card flex flex-wrap items-end gap-3 p-4">
        <div className="min-w-[12rem] flex-1">
          <label className="label" htmlFor="svc-q">
            Search
          </label>
          <input
            id="svc-q"
            className="input"
            value={q}
            onChange={(e) => setQ(e.target.value)}
            placeholder="Business name, area or service"
            maxLength={100}
          />
          <FieldError errors={fieldErrors} name="q" />
        </div>
        <div className="min-w-[9rem]">
          <label className="label" htmlFor="svc-city">
            City
          </label>
          <input
            id="svc-city"
            className="input"
            value={city}
            onChange={(e) => setCity(e.target.value)}
            placeholder="e.g. Dhaka"
            maxLength={80}
          />
          <FieldError errors={fieldErrors} name="city" />
        </div>
        <div className="min-w-[9rem]">
          <label className="label" htmlFor="svc-sort">
            Sort by
          </label>
          <select id="svc-sort" className="input" value={sort} onChange={(e) => chooseSort(e.target.value)}>
            {SORTS.map((s) => (
              <option key={s.value} value={s.value}>
                {s.label}
              </option>
            ))}
          </select>
          <FieldError errors={fieldErrors} name="sort" />
        </div>
        <button type="submit" className="btn-primary">
          Search
        </button>
        {location ? (
          <button type="button" className="btn-outline" onClick={clearLocation}>
            📍 Location on · Clear
          </button>
        ) : (
          <button type="button" className="btn-outline" onClick={() => locateMe(true)} disabled={locating}>
            {locating ? 'Locating...' : '📍 Use my location'}
          </button>
        )}
      </form>

      {locationError && <p className="text-sm text-amber-700">{locationError}</p>}
      <ErrorBanner message={error} onRetry={reload} />

      {loading && !data ? (
        <Spinner />
      ) : items.length === 0 && !error ? (
        <EmptyState emoji="🔎" title="No providers found">
          Try another type, city or search term.
        </EmptyState>
      ) : (
        <div className={`grid gap-4 sm:grid-cols-2 lg:grid-cols-3 ${loading ? 'opacity-60' : ''}`}>
          {items.map((p) => {
            const meta = providerTypeMeta(p.type);
            return (
              <Link
                key={p.id}
                href={`/services/${p.id}`}
                className="card flex flex-col overflow-hidden transition hover:-translate-y-0.5 hover:shadow-lg"
              >
                {p.photoUrl ? (
                  // eslint-disable-next-line @next/next/no-img-element
                  <img src={p.photoUrl} alt="" className="h-36 w-full object-cover" />
                ) : (
                  <div className="flex h-36 w-full items-center justify-center bg-brand-50 text-5xl" aria-hidden="true">
                    {meta.emoji}
                  </div>
                )}
                <div className="flex flex-1 flex-col gap-1.5 p-4">
                  <div className="flex items-start justify-between gap-2">
                    <h3 className="font-bold text-slate-900">{p.businessName}</h3>
                    <span className="badge shrink-0 bg-brand-50 text-brand-700">{meta.label}</span>
                  </div>
                  <p className="text-xs text-slate-500">
                    {[p.area, p.city].filter(Boolean).join(', ')}
                    {p.distanceKm != null && <> · {p.distanceKm} km away</>}
                  </p>
                  {p.openingHours && <p className="text-xs text-slate-500">🕒 {p.openingHours}</p>}
                  <div className="mt-auto flex items-center justify-between pt-2">
                    <Stars value={p.averageRating} count={p.ratingCount} />
                    <span className="text-sm font-semibold text-slate-800">
                      {p.fromPrice != null ? `from ${formatPrice(p.fromPrice)}` : 'Ask for price'}
                    </span>
                  </div>
                </div>
              </Link>
            );
          })}
        </div>
      )}

      <Pager page={page} totalPages={data?.totalPages} onChange={setPage} />
    </div>
  );
}
