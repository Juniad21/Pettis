// Pets that need a foster home.
// Feature: Volunteers, Rescue and Foster.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import ModuleTiles from '@/components/ModuleTiles';
import { ANIMAL_OPTIONS, FOSTER_STATUS } from '@/features/rescue/utils/rescueFormat';
import OptionCards from '@/components/ui/OptionCards';
import { EmptyState, ErrorBanner, ModuleHeader, Pager } from '@/components/ui/CareUi';
import { Chip, Tabs } from '@/features/rescue/components/RescueUi';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import DateTimeBadge from '@/components/ui/DateTimeBadge';

const PAGE_SIZE = 10;
const TABS = [
  { value: 'board', label: 'Open requests' },
  { value: 'mine', label: 'My requests' },
];

export default function FosterBoardPage() {
  const [tab, setTab] = useState('board');
  const [filters, setFilters] = useState({ species: '', city: '' });
  const [applied, setApplied] = useState(filters);
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    const params = new URLSearchParams({ page: String(page), size: String(PAGE_SIZE) });
    let path = `/api/foster/requests/mine?${params}`;
    if (tab === 'board') {
      if (applied.species) params.set('species', applied.species);
      if (applied.city.trim()) params.set('city', applied.city.trim());
      path = `/api/foster/board?${params}`;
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
  }, [tab, applied, page, reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);
  const items = data?.items || [];

  return (
    <div className="space-y-6">
      <ModuleHeader
        icon="house"
        tone="amber"
        pets={['cat', 'dog']}
        title="Foster a pet"
        subtitle="These animals need a home for a short time. Offer yours, or ask for one."
      >
        <Link href="/foster/new" className="btn-primary">
          <Emoji name="plus" size={20} decorative /> Ask for a foster home
        </Link>
      </ModuleHeader>

      <ModuleTiles of="foster" />

      <Tabs
        tabs={TABS}
        value={tab}
        onChange={(t) => {
          setTab(t);
          setPage(0);
          setData(null);
        }}
      />

      {tab === 'board' && (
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
              legend="Which animal?"
              options={[{ value: '', label: 'All', icon: 'paw' }, ...ANIMAL_OPTIONS]}
              value={filters.species}
              onChange={(species) => setFilters((f) => ({ ...f, species }))}
              columns={5}
              compact
            />
          </div>
          <div className="flex-1">
            <label className="label" htmlFor="foster-city">City</label>
            <input id="foster-city" className="input" value={filters.city} onChange={(e) => setFilters((f) => ({ ...f, city: e.target.value }))} placeholder="Dhaka" maxLength={80} />
          </div>
          <button type="submit" className="btn-primary">
            <Emoji name="search" size={20} decorative /> Show requests
          </button>
        </form>
      )}

      <ErrorBanner message={error} onRetry={reload} />

      {loading && !data ? (
        <Spinner />
      ) : items.length === 0 && !error ? (
        <EmptyState
          emoji="house"
          title={tab === 'mine' ? 'You have not asked for a foster home' : 'No open foster requests'}
          action={{ label: 'Ask for a foster home', href: '/foster/new', icon: 'house' }}
        >
          {tab === 'mine' ? 'Post a request and volunteers who can foster nearby are notified.' : 'Check back soon.'}
        </EmptyState>
      ) : (
        <ul className={`auto-grid auto-grid-wide ${loading ? 'opacity-60' : ''}`}>
          {items.map((f) => (
            <li key={f.id}>
              <Link href={`/foster/${f.id}`} className="card card-link block space-y-2 p-4">
                <div className="flex flex-wrap items-center gap-2">
                  <Chip meta={FOSTER_STATUS} value={f.status} />
                  <span className="badge bg-slate-100 text-slate-600">{f.species}</span>
                  <span className="badge bg-slate-100 text-slate-600">~{f.estimatedDays} day(s)</span>
                </div>
                <p className="line-clamp-3 text-sm text-slate-700">{f.animalDescription}</p>
                <p className="text-xs text-slate-600">
                  <Emoji name="pin" decorative /> {[f.area, f.city].filter(Boolean).join(', ')} · {f.posterFirstName} · {f.offerCount} offer(s)
                </p>
                <DateTimeBadge value={f.createdAt} column />
              </Link>
            </li>
          ))}
        </ul>
      )}
      <Pager page={page} totalPages={data?.totalPages} onChange={setPage} />
    </div>
  );
}
