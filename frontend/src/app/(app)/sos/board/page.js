'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import { api } from '@/lib/api';
import { ASSISTANCE_META, ASSISTANCE_TYPES, BOARD_REFRESH_MS, URGENCIES, URGENCY_META } from '@/lib/sosFormat';
import SosBoardCard from '@/components/sos/SosBoardCard';
import Spinner from '@/components/Spinner';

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

  const setFilter = (setter) => (e) => {
    setter(e.target.value);
    setPage(0);
  };

  const items = data?.items || [];
  const filtered = Boolean(type || urgency);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <span className="badge bg-red-50 text-red-700">Module 2 · Community</span>
          <h1 className="mt-2 text-3xl font-extrabold text-slate-900">Community SOS Board</h1>
          <p className="max-w-2xl text-sm text-slate-500">
            Pet owners near you who need help right now. You see the area and the pet, never the owner&apos;s phone or
            exact address; those are shared only with the helper the owner accepts.
          </p>
        </div>
        <button
          type="button"
          onClick={() => load(true)}
          disabled={loading || refreshing}
          className="btn-outline"
          aria-label="Refresh the board"
        >
          <span aria-hidden className={refreshing ? 'inline-block animate-spin' : ''}>
            ↻
          </span>
          {refreshing ? 'Refreshing…' : 'Refresh'}
        </button>
      </div>

      <div className="card flex flex-wrap items-end gap-3 p-4">
        <div>
          <label htmlFor="board-type" className="label">
            Type of help
          </label>
          <select id="board-type" className="input !w-auto !py-2" value={type} onChange={setFilter(setType)}>
            <option value="">All types</option>
            {ASSISTANCE_TYPES.map((t) => (
              <option key={t} value={t}>
                {ASSISTANCE_META[t].icon} {ASSISTANCE_META[t].label}
              </option>
            ))}
          </select>
        </div>
        <div>
          <label htmlFor="board-urgency" className="label">
            Urgency
          </label>
          <select id="board-urgency" className="input !w-auto !py-2" value={urgency} onChange={setFilter(setUrgency)}>
            <option value="">All urgencies</option>
            {URGENCIES.map((u) => (
              <option key={u} value={u}>
                {URGENCY_META[u].label}
              </option>
            ))}
          </select>
        </div>
        {filtered && (
          <button
            type="button"
            onClick={() => {
              setType('');
              setUrgency('');
              setPage(0);
            }}
            className="pb-2 text-xs font-semibold text-slate-500 hover:underline"
          >
            Clear filters
          </button>
        )}
        <p className="ml-auto pb-2 text-[11px] text-slate-400" aria-live="polite">
          {updatedAt ? `Updated ${updatedAt.toLocaleTimeString()} · refreshes every 30 s` : ''}
        </p>
      </div>

      {error && (
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">
          <span>{error}</span>
          <button type="button" onClick={() => load(false)} className="font-semibold underline">
            Try again
          </button>
        </div>
      )}

      <section aria-busy={loading} aria-label="SOS requests from other users">
        {loading ? (
          <Spinner />
        ) : error && items.length === 0 ? (
          <p className="rounded-xl border-2 border-dashed border-red-100 px-4 py-10 text-center text-sm text-slate-500">
            The board could not be loaded. Use &quot;Try again&quot; above.
          </p>
        ) : items.length === 0 ? (
          <div className="card flex flex-col items-center gap-3 px-4 py-12 text-center">
            <span className="text-5xl" aria-hidden>
              🌤️
            </span>
            <h2 className="text-lg font-bold text-slate-800">
              {filtered ? 'No requests match these filters' : 'No one needs help right now'}
            </h2>
            <p className="max-w-sm text-sm text-slate-500">
              {filtered
                ? 'Try another type or urgency.'
                : 'Open requests from other pet owners appear here for 48 hours. Your own requests are under "My requests".'}
            </p>
          </div>
        ) : (
          <>
            <ul className="grid gap-3 md:grid-cols-2">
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
                <span className="text-sm text-slate-500">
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
