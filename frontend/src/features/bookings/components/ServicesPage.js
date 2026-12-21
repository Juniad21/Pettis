// Find a clinic, groomer or trainer.
// Feature: Services and Bookings.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import ModuleTiles from '@/components/ModuleTiles';
import OptionCards from '@/components/ui/OptionCards';
import { DISCOVERABLE_TYPES, SORTS, formatPrice, providerTypeMeta } from '@/features/bookings/utils/serviceFormat';
import { EmptyState, ErrorBanner, FieldError, ModuleHeader, Pager, Stars } from '@/components/ui/CareUi';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import SafeImage from '@/components/ui/SafeImage';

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
        icon="scissors"
        tone="blue"
        title="Book a service"
        subtitle="Pick a clinic, groomer or trainer, choose a time and send your request."
      >
        <Link href="/bookings" className="btn-outline">
          My bookings
        </Link>
        <Link href="/transport" className="btn-outline">
          Pet transport
        </Link>
      </ModuleHeader>

      <ModuleTiles of="services" />

      <OptionCards
        legend="What does your pet need?"
        options={[{ value: 'ALL', label: 'Show all', icon: 'paw' }, ...DISCOVERABLE_TYPES.map((t) => ({ value: t.value, label: t.short, icon: t.icon }))]}
        value={type}
        onChange={chooseType}
        columns={4}
      />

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
        <div className="w-full">
          <OptionCards legend="Sort by" options={SORTS} value={sort} onChange={chooseSort} columns={3} compact error={fieldErrors.sort} />
        </div>
        <button type="submit" className="btn-primary">
          <Emoji name="search" size={20} decorative /> Search
        </button>
        {location ? (
          <button type="button" className="btn-outline" onClick={clearLocation}>
            <Emoji name="pin" decorative /> Location on · Clear
          </button>
        ) : (
          <button type="button" className="btn-outline" onClick={() => locateMe(true)} disabled={locating}>
            {locating ? 'Locating...' : <><Emoji name="pin" decorative /> Use my location</>}
          </button>
        )}
      </form>

      {locationError && <p className="text-sm text-sun-700">{locationError}</p>}
      <ErrorBanner message={error} onRetry={reload} />

      {loading && !data ? (
        <Spinner />
      ) : items.length === 0 && !error ? (
        <EmptyState emoji="search-right" title="No providers found">
          Try another type, city or search term.
        </EmptyState>
      ) : (
        <div className={`auto-grid ${loading ? 'opacity-60' : ''}`}>
          {items.map((p) => {
            const meta = providerTypeMeta(p.type);
            return (
              <Link
                key={p.id}
                href={`/services/${p.id}`}
                className="card flex flex-col overflow-hidden transition hover:-translate-y-0.5 hover:shadow-lg"
              >
                {p.photoUrl ? (
                  <SafeImage src={p.photoUrl} alt="" className="h-36 w-full" fallbackEmoji="neighbourhood" />
                ) : (
                  <div className="flex h-36 w-full items-center justify-center bg-mint-100 text-5xl" aria-hidden="true">
                    <Emoji name={meta.icon} decorative />
                  </div>
                )}
                <div className="flex flex-1 flex-col gap-1.5 p-4">
                  <div className="flex items-start justify-between gap-2">
                    <h3 className="font-bold text-brand-900">{p.businessName}</h3>
                    <span className="badge shrink-0 bg-mint-100 text-brand-700">{meta.label}</span>
                  </div>
                  <p className="text-sm text-slate-600">
                    {[p.area, p.city].filter(Boolean).join(', ')}
                    {p.distanceKm != null && <> · {p.distanceKm} km away</>}
                  </p>
                  {p.openingHours && <p className="text-sm text-slate-600"><Emoji name="clock" decorative /> {p.openingHours}</p>}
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
