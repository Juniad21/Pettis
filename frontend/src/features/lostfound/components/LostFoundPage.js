// Search lost and found reports.
// Feature: Lost and Found.
// FLOW: tabs and filters -> GET /api/lost-found/reports?type=MISSING&page=0 -> PetReportController.search
//       -> PetReportService.search -> cards. "My reports" uses /reports/mine.
'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import ModuleTiles from '@/components/ModuleTiles';
import PageHeader from '@/components/ui/PageHeader';
import Tabs from '@/components/ui/Tabs';
import PetReportCard, { PetReportCardSkeleton } from '@/features/lostfound/components/PetReportCard';
import PhotoMatchBanner from '@/features/lostfound/components/PhotoMatchBanner';
import { MAX_COMPARE, RADIUS_OPTIONS, SPECIES_CARDS, getCurrentPosition, toQuery } from '@/features/lostfound/utils/lostFoundFormat';
import Emoji from '@/components/ui/Emoji';
import OptionCards from '@/components/ui/OptionCards';

const TABS = [
  { value: 'ALL', label: 'All', icon: 'paw' },
  { value: 'MISSING', label: 'Missing', icon: 'siren' },
  { value: 'FOUND', label: 'Found', icon: 'check' },
  { value: 'MINE', label: 'My reports', icon: 'clipboard' },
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
        // MODIFY: a new filter needs a useState above, a line here and an input below. Use the @RequestParam name of the controller.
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
      <PhotoMatchBanner />
      <PageHeader
        icon="search"
        tone="red"
        title="Lost and found"
        subtitle="Report a missing or found pet, and look at reports near you."
        action={{
          label: tab === 'FOUND' ? 'I found a pet' : 'Report a missing pet',
          href: tab === 'FOUND' ? '/lost-found/new?type=FOUND' : '/lost-found/new',
          icon: 'megaphone',
          variant: 'danger',
        }}
      />

      <ModuleTiles of="lostFound" />

      {/* Tabs */}
      <Tabs label="Reports" value={tab} onChange={setTab} tabs={TABS} />

      {/* Filters */}
      {tab !== 'MINE' ? (
        <div className="card space-y-4 p-5">
          <OptionCards
            legend="Which animal?"
            options={[{ value: '', label: 'All', icon: 'paw' }, ...SPECIES_CARDS.filter((s) => s.value !== 'Other')]}
            value={species}
            onChange={setSpecies}
            columns={5}
            compact
          />
          <div className="grid items-end gap-4 sm:grid-cols-2">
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
            <OptionCards
              legend="Show"
              options={[
                { value: 'OPEN', label: 'Still looking', icon: 'search' },
                { value: 'RESOLVED', label: 'Back home', icon: 'house' },
              ]}
              value={status}
              onChange={setStatus}
              columns={2}
              compact
            />
          </div>

          <div className="flex flex-wrap items-end gap-3">
            <button
              type="button"
              onClick={toggleNear}
              disabled={locating}
              aria-pressed={Boolean(near)}
              className={near ? 'btn-primary' : 'btn-outline'}
            >
              {locating ? 'Locating...' : near ? <><Emoji name="pin" decorative /> Near me: on</> : <><Emoji name="pin" decorative /> Near me</>}
            </button>
            {near && (
              <>
                <div className="w-full sm:w-96">
                  <OptionCards
                    legend="How far away?"
                    options={RADIUS_OPTIONS.map((r) => ({ value: r, label: `${r} km` }))}
                    value={radius}
                    onChange={setRadius}
                    columns={4}
                    compact
                  />
                </div>
                <div className="w-full sm:w-72">
                  <OptionCards
                    legend="Show first"
                    options={[
                      { value: 'nearest', label: 'Nearest' },
                      { value: 'newest', label: 'Newest' },
                    ]}
                    value={sort}
                    onChange={setSort}
                    columns={2}
                    compact
                  />
                </div>
                <p className="basis-full text-sm text-slate-600">
                  Near me only shows reports that have a map position. Your location is used for this search only and is
                  not saved.
                </p>
              </>
            )}
          </div>
        </div>
      ) : (
        <p className="text-sm text-slate-600">All your reports, including reunited ones. Open one to edit it or mark it reunited.</p>
      )}

      {error && <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>}

      {loading ? (
        <div className="auto-grid">
          {Array.from({ length: 6 }).map((_, i) => (
            <PetReportCardSkeleton key={i} />
          ))}
        </div>
      ) : items.length === 0 && !error ? (
        <div className="card flex flex-col items-center gap-3 px-4 py-12 text-center">
          <span className="text-5xl"><Emoji name="paw" decorative /></span>
          <h3 className="text-lg font-bold text-brand-900">
            {tab === 'MINE' ? 'You have not reported a pet yet' : 'No reports found'}
          </h3>
          <p className="max-w-sm text-sm text-slate-600">
            {tab === 'MINE'
              ? 'If your pet is missing, or you found one, create a report so neighbours can help.'
              : filtersActive
                ? 'Try another search, a bigger radius or clear the filters.'
                : 'Nothing here yet. Be the first to report a missing or found pet.'}
          </p>
          <Link href="/lost-found/new" className="btn-primary">
            <Emoji name="plus" size={20} decorative /> Report a pet
          </Link>
        </div>
      ) : (
        <>
          {tab !== 'MINE' && data && (
            <p className="text-sm text-slate-600">
              {data.totalElements} {data.totalElements === 1 ? 'report' : 'reports'}
            </p>
          )}
          <div className="auto-grid">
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
        <div className="fixed inset-x-0 bottom-24 lg:bottom-4 z-30 flex justify-center px-4">
          <div className="flex items-center gap-2 rounded-full bg-white p-1.5 shadow-card ring-1 ring-black/10">
            {/* The ids go to CompareReportsPage.js in the address */}
            <button type="button" onClick={() => setCompare([])} className="min-h-[44px] rounded-full px-4 text-sm font-semibold text-slate-700 hover:bg-slate-100">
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
