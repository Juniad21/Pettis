// Rescue cases that need a volunteer.
// Feature: Volunteers, Rescue and Foster.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import { CONDITIONS, RESCUE_SOURCE, RESCUE_STATUS, distanceLabel, optionsOf } from '@/features/rescue/utils/rescueFormat';
import OptionCards from '@/components/ui/OptionCards';
import { EmptyState, ErrorBanner, ModuleHeader, Pager } from '@/components/ui/CareUi';
import { Chip, LocationButton, Tabs, VolunteersOnly } from '@/features/rescue/components/RescueUi';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import SafeImage from '@/components/ui/SafeImage';

const PAGE_SIZE = 10;
const TABS = [
  { value: 'cases', label: 'All cases', icon: 'paw' },
  { value: 'sos', label: 'SOS calls', icon: 'siren' },
  { value: 'mine', label: 'My cases', icon: 'clipboard' },
];

export default function VolunteerCasesPage() {
  const { isVolunteer } = useAuth();
  const router = useRouter();
  const [tab, setTab] = useState('cases');
  const [filters, setFilters] = useState({ status: 'OPEN', source: '', city: '' });
  const [applied, setApplied] = useState(filters);
  const [location, setLocation] = useState(null);
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);
  const [opening, setOpening] = useState(null);

  useEffect(() => {
    if (!isVolunteer) return undefined;
    let cancelled = false;
    setLoading(true);
    const params = new URLSearchParams({ page: String(page), size: String(PAGE_SIZE) });
    if (location) {
      params.set('lat', String(location.lat));
      params.set('lng', String(location.lng));
    }
    let path;
    if (tab === 'sos') {
      path = `/api/volunteer/sos-board?${params}`;
    } else {
      if (tab === 'mine') {
        params.set('mine', 'true');
      } else {
        if (applied.status) params.set('status', applied.status);
        if (applied.source) params.set('source', applied.source);
        if (applied.city.trim()) params.set('city', applied.city.trim());
      }
      path = `/api/volunteer/cases?${params}`;
    }
    api(path)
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
  }, [isVolunteer, tab, applied, location, page, reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  async function openFromSos(sos) {
    setOpening(sos.sosId);
    setError('');
    try {
      const c = await api(`/api/volunteer/sos/${sos.sosId}/case`, { method: 'POST' });
      router.push(`/volunteer/cases/${c.id}`);
    } catch (e) {
      setError(e.message);
      setOpening(null);
    }
  }

  if (!isVolunteer) return <VolunteersOnly />;

  const items = data?.items || [];

  return (
    <div className="space-y-6">
      <ModuleHeader icon="ambulance" tone="red" title="Rescue cases" subtitle="Animals that need a volunteer. Claim one and help.">
        <LocationButton located={!!location} label="Sort by my distance" onLocated={(loc) => setLocation(loc)} />
      </ModuleHeader>

      <Tabs
        tabs={TABS}
        value={tab}
        onChange={(t) => {
          setTab(t);
          setPage(0);
          setData(null);
        }}
      />

      {tab === 'cases' && (
        <form
          onSubmit={(e) => {
            e.preventDefault();
            setPage(0);
            setApplied({ ...filters });
          }}
          className="card flex flex-wrap items-end gap-4 p-5"
        >
          <div className="w-full">
            <OptionCards
              legend="Which cases?"
              options={[...optionsOf(RESCUE_STATUS), { value: 'ALL', label: 'All' }].map((o) => ({ ...o, hint: undefined }))}
              value={filters.status}
              onChange={(status) => setFilters((f) => ({ ...f, status }))}
              columns={5}
              compact
            />
          </div>
          <div className="w-full">
            <OptionCards
              legend="Where did the report come from?"
              options={[{ value: '', label: 'Anywhere' }, ...optionsOf(RESCUE_SOURCE).map((o) => ({ ...o, hint: undefined }))]}
              value={filters.source}
              onChange={(source) => setFilters((f) => ({ ...f, source }))}
              columns={4}
              compact
            />
          </div>
          <div className="flex-1">
            <label className="label" htmlFor="volunteer-cases-city-or-area">City or area</label>
            <input id="volunteer-cases-city-or-area" className="input" value={filters.city} onChange={(e) => setFilters((f) => ({ ...f, city: e.target.value }))} placeholder="Dhaka" maxLength={80} />
          </div>
          <button type="submit" className="btn-primary">
            <Emoji name="search" size={20} decorative /> Show cases
          </button>
        </form>
      )}

      {tab === 'sos' && (
        <p className="rounded-lg bg-info-50 px-3 py-2 text-sm text-info-700">
          Open SOS requests from pet owners. Only the approximate area is shown; opening a rescue case lets the owner know a
          volunteer is looking, without changing their SOS.
        </p>
      )}

      <ErrorBanner message={error} onRetry={reload} />

      {loading && !data ? (
        <Spinner />
      ) : items.length === 0 && !error ? (
        <EmptyState emoji={tab === 'sos' ? 'siren' : 'paw'} title={tab === 'mine' ? 'You have not claimed any cases' : 'Nothing here right now'}>
          {tab === 'sos' ? 'No open SOS requests at the moment.' : 'New stray reports and scans show up here.'}
        </EmptyState>
      ) : tab === 'sos' ? (
        <ul className={`auto-grid auto-grid-wide ${loading ? 'opacity-60' : ''}`}>
          {items.map((s) => (
            <li key={s.sosId} className="card space-y-2 p-4">
              <div className="flex flex-wrap items-center gap-2">
                <span className={`badge ${s.urgency === 'CRITICAL' ? 'bg-danger-50 text-danger-700' : s.urgency === 'HIGH' ? 'bg-sun-50 text-sun-700' : 'bg-info-50 text-info-700'}`}>
                  {s.urgency.charAt(0) + s.urgency.slice(1).toLowerCase()}
                </span>
                <span className="badge bg-slate-100 capitalize text-slate-700">{s.assistanceType.replaceAll('_', ' ').toLowerCase()}</span>
              </div>
              <p className="font-semibold text-slate-900">
                {s.petName} · {s.species}
                {s.breed ? ` (${s.breed})` : ''}
              </p>
              <p className="line-clamp-3 text-sm text-slate-600">{s.description}</p>
              <p className="text-xs text-slate-600">
                <Emoji name="pin" decorative /> {s.approxArea}
                {distanceLabel(s.distanceKm) ? ` · ${distanceLabel(s.distanceKm)}` : ''} · {s.ownerFirstName} · <DateTimeBadge value={s.createdAt} variant="text" />
              </p>
              {s.rescueCaseId ? (
                <Link href={`/volunteer/cases/${s.rescueCaseId}`} className="btn-outline">
                  View rescue case
                </Link>
              ) : (
                <button type="button" className="btn-danger" disabled={opening === s.sosId} onClick={() => openFromSos(s)}>
                  <Emoji name="lifebuoy" size={20} decorative /> {opening === s.sosId ? 'Opening...' : 'I can help'}
                </button>
              )}
            </li>
          ))}
        </ul>
      ) : (
        <ul className={`auto-grid auto-grid-wide ${loading ? 'opacity-60' : ''}`}>
          {items.map((c) => (
            <li key={c.id}>
              <Link href={`/volunteer/cases/${c.id}`} className="card card-link flex gap-3 p-4">
                {c.photoUrl ? (
                  <SafeImage src={c.photoUrl} alt="" className="h-20 w-20 shrink-0 rounded-2xl" fallbackEmoji="paw" />
                ) : (
                  <span className="flex h-20 w-20 shrink-0 items-center justify-center rounded-xl bg-mint-100 text-3xl" aria-hidden="true">
                    <Emoji name={RESCUE_SOURCE[c.source]?.icon || 'paw'} decorative />
                  </span>
                )}
                <div className="min-w-0 space-y-1">
                  <div className="flex flex-wrap gap-1.5">
                    <Chip meta={CONDITIONS} value={c.condition} />
                    <Chip meta={RESCUE_STATUS} value={c.status} />
                    <span className="badge bg-slate-100 text-slate-600">{RESCUE_SOURCE[c.source]?.label}</span>
                  </div>
                  <p className="font-semibold text-slate-900">{c.petName ? `${c.petName} (${c.species})` : c.species}</p>
                  <p className="line-clamp-2 text-sm text-slate-600">{c.description}</p>
                  <p className="text-xs text-slate-600">
                    <Emoji name="pin" decorative /> {c.address}
                    {distanceLabel(c.distanceKm) ? ` · ${distanceLabel(c.distanceKm)}` : ''}
                  </p>
                  <DateTimeBadge value={c.createdAt} column />
                </div>
              </Link>
            </li>
          ))}
        </ul>
      )}
      <Pager page={page} totalPages={data?.totalPages} onChange={setPage} />
    </div>
  );
}
