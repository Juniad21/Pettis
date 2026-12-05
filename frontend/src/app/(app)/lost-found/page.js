'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import PetReportCard, { PetReportCardSkeleton } from '@/components/lostfound/PetReportCard';
import { MAX_COMPARE, RADIUS_OPTIONS, SPECIES_OPTIONS, getCurrentPosition, toQuery } from '@/lib/lostFoundFormat';

const TABS = [
  { key: 'ALL', label: 'All' },
  { key: 'MISSING', label: 'Missing' },
  { key: 'FOUND', label: 'Found' },
  { key: 'MINE', label: 'My reports' },
];
const PAGE_SIZE = 12;

export default function LostFoundBoardPage() {
  const [tab, setTab] = useState('ALL');
  const [q, setQ] = useState('');
  const [query, setQuery] = useState(''); // debounced q
  const [species, setSpecies] = useState('');
  const [status, setStatus] = useState('OPEN');
  const [near, setNear] = useState(null); // {lat, lng} when "Near me" is on
  const [radius, setRadius] = useState(10);
  const [sort, setSort] = useState('nearest');
  const [locating, setLocating] = useState(false);
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null); // {items, page, totalPages, totalElements}
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [compare, setCompare] = useState([]);
  const requestId = useRef(0); // ignores responses to older requests when filters change quickly

  // Debounce typing in the search box
  useEffect(() => {
    const t = setTimeout(() => setQuery(q.trim()), 350);
    return () => clearTimeout(t);
  }, [q]);

  // Any filter change goes back to the first page
  useEffect(() => {
    setPage(0);
  }, [tab, query, species, status, near, radius, sort]);

  const load = useCallback(async () => {
    const current = ++requestId.current;
    setLoading(true);
    setError('');
    try {
      if (tab === 'MINE') {
        const mine = await api('/api/lost-found/reports/mine');
        if (current !== requestId.current) return;
        setData({ items: mine, page: 0, totalPages: 1, totalElements: mine.length });
      } else {
        const params = {
          type: tab === 'ALL' ? '' : tab,
          q: query,
          species,
          status,
          page,
          size: PAGE_SIZE,
          ...(near ? { nearLat: near.lat, nearLng: near.lng, radiusKm: radius, sort } : {}),
        };
        const result = await api(`/api/lost-found/reports${toQuery(params)}`);
        if (current !== requestId.current) return;
        setData(result);
      }
    } catch (e) {
      if (current !== requestId.current) return;
      setError(e.message);
      setData(null);
    } finally {
      if (current === requestId.current) setLoading(false);
    }
  }, [tab, query, species, status, near, radius, sort, page]);

  useEffect(() => {
    load();
  }, [load]);

  async function toggleNear() {
    if (near) {
      setNear(null);
      return;
    }
    setLocating(true);
    setError('');
    try {
      setNear(await getCurrentPosition());
    } catch (e) {
      setError(e.message);
    } finally {
      setLocating(false);
    }
  }

  function toggleCompare(id) {
    setCompare((c) => (c.includes(id) ? c.filter((x) => x !== id) : c.length >= MAX_COMPARE ? c : [...c, id]));
  }

  const items = data?.items || [];
  const filtersActive = Boolean(query || species || status !== 'OPEN' || near);

  return (
    <div className="space-y-6 pb-20">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <span className="badge bg-brand-50 text-brand-700">Module 2 · Pet Safety</span>
          <h1 className="mt-2 text-3xl font-extrabold text-slate-900">Lost &amp; Found Pets</h1>
          <p className="text-sm text-slate-500">
            Report a missing or found pet, search nearby reports and compare them to bring pets home.
          </p>
        </div>
        <Link href={tab === 'FOUND' ? '/lost-found/new?type=FOUND' : '/lost-found/new'} className="btn-primary">
          + Report a pet
        </Link>
      </div>

      {/* Tabs */}
      <div className="flex gap-1 overflow-x-auto rounded-xl bg-white p-1 shadow-card ring-1 ring-black/5" role="tablist">
        {TABS.map((t) => (
          <button
            key={t.key}
            type="button"
            role="tab"
            aria-selected={tab === t.key}
            onClick={() => setTab(t.key)}
            className={`flex-1 whitespace-nowrap rounded-lg px-3 py-2 text-sm font-semibold transition ${
              tab === t.key ? 'bg-brand-700 text-white' : 'text-slate-600 hover:bg-slate-100'
            }`}
          >
            {t.label}
          </button>
        ))}
      </div>

      {/* Filters */}
      {tab !== 'MINE' ? (
        <div className="card space-y-3 p-4">
          <div className="grid gap-3 sm:grid-cols-[1fr_160px_160px]">
            <div>
              <label htmlFor="lf-q" className="label">
                Search
              </label>
              <input
                id="lf-q"
                type="search"
                className="input"
                placeholder="Name, breed, color, area..."
                value={q}
                onChange={(e) => setQ(e.target.value)}
              />
            </div>
            <div>
              <label htmlFor="lf-species-filter" className="label">
                Species
              </label>
              <select id="lf-species-filter" className="input" value={species} onChange={(e) => setSpecies(e.target.value)}>
                <option value="">All species</option>
                {SPECIES_OPTIONS.filter((s) => s !== 'Other').map((s) => (
                  <option key={s} value={s}>
                    {s}
                  </option>
                ))}
              </select>
            </div>
            <div>
              <label htmlFor="lf-status-filter" className="label">
                Status
              </label>
              <select id="lf-status-filter" className="input" value={status} onChange={(e) => setStatus(e.target.value)}>
                <option value="OPEN">Open</option>
                <option value="RESOLVED">Resolved</option>
              </select>
            </div>
          </div>

          <div className="flex flex-wrap items-end gap-3">
            <button
              type="button"
              onClick={toggleNear}
              disabled={locating}
              aria-pressed={Boolean(near)}
              className={near ? 'btn-primary !py-2' : 'btn-outline'}
            >
              {locating ? 'Locating...' : near ? '📍 Near me: on' : '📍 Near me'}
            </button>
            {near && (
              <>
                <div>
                  <label htmlFor="lf-radius" className="label">
                    Within
                  </label>
                  <select id="lf-radius" className="input !w-auto !py-2" value={radius} onChange={(e) => setRadius(Number(e.target.value))}>
                    {RADIUS_OPTIONS.map((r) => (
                      <option key={r} value={r}>
                        {r} km
                      </option>
                    ))}
                  </select>
                </div>
                <div>
                  <label htmlFor="lf-sort" className="label">
                    Sort by
                  </label>
                  <select id="lf-sort" className="input !w-auto !py-2" value={sort} onChange={(e) => setSort(e.target.value)}>
                    <option value="nearest">Nearest</option>
                    <option value="newest">Newest</option>
                  </select>
                </div>
                <p className="basis-full text-[11px] text-slate-500">
                  Near me only shows reports that have a map position. Your location is used for this search only and is
                  not saved.
                </p>
              </>
            )}
          </div>
        </div>
      ) : (
        <p className="text-sm text-slate-500">All your reports, including reunited ones. Open one to edit it or mark it reunited.</p>
      )}

      {error && <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}

      {loading ? (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {Array.from({ length: 6 }).map((_, i) => (
            <PetReportCardSkeleton key={i} />
          ))}
        </div>
      ) : items.length === 0 && !error ? (
        <div className="card flex flex-col items-center gap-3 px-4 py-12 text-center">
          <span className="text-5xl">🐾</span>
          <h3 className="text-lg font-bold text-slate-800">
            {tab === 'MINE' ? 'You have not reported a pet yet' : 'No reports found'}
          </h3>
          <p className="max-w-sm text-sm text-slate-500">
            {tab === 'MINE'
              ? 'If your pet is missing, or you found one, create a report so neighbours can help.'
              : filtersActive
                ? 'Try another search, a bigger radius or clear the filters.'
                : 'Nothing here yet. Be the first to report a missing or found pet.'}
          </p>
          <Link href="/lost-found/new" className="btn-primary">
            + Report a pet
          </Link>
        </div>
      ) : (
        <>
          {tab !== 'MINE' && data && (
            <p className="text-xs text-slate-500">
              {data.totalElements} {data.totalElements === 1 ? 'report' : 'reports'}
            </p>
          )}
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {items.map((r) => (
              <PetReportCard
                key={r.id}
                report={r}
                selected={compare.includes(r.id)}
                compareDisabled={compare.length >= MAX_COMPARE}
                onToggleCompare={toggleCompare}
              />
            ))}
          </div>

          {data && data.totalPages > 1 && (
            <nav className="flex items-center justify-center gap-3" aria-label="Pagination">
              <button type="button" className="btn-outline" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>
                ← Previous
              </button>
              <span className="text-sm text-slate-600">
                Page {page + 1} of {data.totalPages}
              </span>
              <button
                type="button"
                className="btn-outline"
                disabled={page + 1 >= data.totalPages}
                onClick={() => setPage((p) => p + 1)}
              >
                Next →
              </button>
            </nav>
          )}
        </>
      )}

      {/* Floating compare button */}
      {compare.length > 0 && (
        <div className="fixed inset-x-0 bottom-4 z-30 flex justify-center px-4">
          <div className="flex items-center gap-2 rounded-full bg-white p-1.5 shadow-card ring-1 ring-black/10">
            <button type="button" onClick={() => setCompare([])} className="rounded-full px-3 py-1.5 text-xs font-semibold text-slate-600 hover:bg-slate-100">
              Clear
            </button>
            {compare.length >= 2 ? (
              <Link href={`/lost-found/compare?ids=${compare.join(',')}`} className="btn-primary !rounded-full">
                Compare ({compare.length})
              </Link>
            ) : (
              <span className="btn-primary !rounded-full opacity-60" aria-disabled="true">
                Compare ({compare.length}) · pick 1 more
              </span>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
