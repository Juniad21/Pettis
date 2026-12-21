// Emergencies of other people near you.
// Feature: Emergency SOS.
'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import { api } from '@/lib/api';
import PageHeader from '@/components/ui/PageHeader';
import { ASSISTANCE_META, ASSISTANCE_TYPES, BOARD_REFRESH_MS, URGENCIES, URGENCY_META } from '@/features/sos/utils/sosFormat';
import SosBoardCard from '@/features/sos/components/SosBoardCard';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import OptionCards from '@/components/ui/OptionCards';
import { formatTime } from '@/lib/dateFormat';

const PAGE_SIZE = 20;

export default function SosBoardPage() {
  const [type, setType] = useState('');
  const [urgency, setUrgency] = useState('');
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState('');
  const [updatedAt, setUpdatedAt] = useState(null);
  const requestId = useRef(0);

  /** quiet = background refresh: keep the current cards on screen. */
  const load = useCallback(
    async (quiet = false) => {
      const id = ++requestId.current;
      if (quiet) setRefreshing(true);
      else setLoading(true);
      const params = new URLSearchParams({ page: String(page), size: String(PAGE_SIZE) });
      if (type) params.set('type', type);
      if (urgency) params.set('urgency', urgency);
      try {
        const result = await api(`/api/sos/board?${params}`);
        if (id !== requestId.current) return; // a newer request (filter change) already answered
        setData(result);
        setError('');
        setUpdatedAt(new Date());
      } catch (e) {
        if (id === requestId.current) setError(e.message);
      } finally {
        if (id === requestId.current) {
          setLoading(false);
          setRefreshing(false);
        }
      }
    },
    [type, urgency, page]
  );

  useEffect(() => {
    load(false);
  }, [load]);

  // Auto-refresh every 30 seconds while the tab is visible
  useEffect(() => {
    const timer = setInterval(() => {
      if (document.visibilityState === 'visible') load(true);
    }, BOARD_REFRESH_MS);
    return () => clearInterval(timer);
  }, [load]);

  const setFilter = (setter) => (value) => {
    setter(value);
    setPage(0);
  };

  const items = data?.items || [];
  const filtered = Boolean(type || urgency);

  return (
    <div className="space-y-6">
      <PageHeader
        icon="siren"
        tone="red"
        title="Help someone near you"
        subtitle="These pets need help now. Open one and offer what you can. The owner shares the phone and the exact address only with the helper they accept."
        action={{ label: refreshing ? 'Looking again' : 'Look again', icon: 'repeat', onClick: () => load(true), variant: 'danger' }}
        secondary={{ label: 'My offers', href: '/sos/my-offers', icon: 'raised-hand' }}
      />

      <div className="card flex flex-wrap items-end gap-4 p-5">
        <div className="w-full">
          <OptionCards
            legend="What kind of help?"
            options={[{ value: '', label: 'All', icon: 'paw' }, ...ASSISTANCE_TYPES.map((t) => ({ value: t, label: ASSISTANCE_META[t].label, icon: ASSISTANCE_META[t].icon }))]}
            value={type}
            onChange={setFilter(setType)}
            columns={4}
            compact
          />
        </div>
        <div className="w-full">
          <OptionCards
            legend="How urgent?"
            options={[{ value: '', label: 'All' }, ...URGENCIES.map((u) => ({ value: u, label: URGENCY_META[u].label, icon: URGENCY_META[u].icon }))]}
            value={urgency}
            onChange={setFilter(setUrgency)}
            columns={5}
            compact
          />
        </div>
        {filtered && (
          <button
            type="button"
            onClick={() => {
              setType('');
              setUrgency('');
              setPage(0);
            }}
            className="text-btn !text-slate-700"
          >
            Clear filters
          </button>
        )}
        <p className="ml-auto pb-2 text-sm text-slate-600" aria-live="polite">
          {updatedAt ? `Updated at ${formatTime(updatedAt)}` : ''}
        </p>
      </div>

      {error && (
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">
          <span>{error}</span>
          <button type="button" onClick={() => load(false)} className="text-btn !text-danger-700 underline">
            Try again
          </button>
        </div>
      )}

      <section aria-busy={loading} aria-label="SOS requests from other users">
        {loading ? (
          <Spinner />
        ) : error && items.length === 0 ? (
          <p className="rounded-xl border-2 border-dashed border-danger-100 px-4 py-10 text-center text-sm text-slate-600">
            The board could not be loaded. Use &quot;Try again&quot; above.
          </p>
        ) : items.length === 0 ? (
          <div className="card flex flex-col items-center gap-3 px-4 py-12 text-center">
            <span className="text-5xl" aria-hidden>
              <Emoji name="sun-cloud" decorative />
            </span>
            <h2 className="text-lg font-bold text-brand-900">
              {filtered ? 'No requests match these filters' : 'No one needs help right now'}
            </h2>
            <p className="max-w-sm text-sm text-slate-600">
              {filtered
                ? 'Try another type or urgency.'
                : 'Open requests from other pet owners appear here for 48 hours. Your own requests are under "My requests".'}
            </p>
          </div>
        ) : (
          <>
            <ul className="auto-grid auto-grid-wide">
              {items.map((item) => (
                <li key={item.id}>
                  <SosBoardCard item={item} />
                </li>
              ))}
            </ul>
            {data.totalPages > 1 && (
              <nav aria-label="Board pages" className="mt-4 flex items-center justify-center gap-3">
                <button
                  type="button"
                  className="btn-outline"
                  disabled={page === 0}
                  onClick={() => setPage((p) => p - 1)}
                >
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
      </section>
    </div>
  );
}
