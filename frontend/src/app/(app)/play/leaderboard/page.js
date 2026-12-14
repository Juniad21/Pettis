'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { EmptyState, ErrorBanner, ModuleHeader } from '@/components/care/CareUi';
import Spinner from '@/components/Spinner';

const TABS = [
  { id: 'WEEK', label: 'This week' },
  { id: 'ALL', label: 'All time' },
];
const MEDALS = { 1: '🥇', 2: '🥈', 3: '🥉' };

function Row({ row }) {
  return (
    <li className={`flex items-center gap-3 px-4 py-3 ${row.me ? 'bg-brand-50' : ''}`}>
      <span className="w-8 text-center font-bold text-slate-500">{MEDALS[row.rank] || `#${row.rank}`}</span>
      <span className={`min-w-0 flex-1 truncate ${row.me ? 'font-bold text-brand-800' : 'font-semibold text-slate-800'}`}>
        {row.displayName}
        {row.me && ' (you)'}
      </span>
      <span className="badge bg-slate-100 text-slate-600">Lv {row.level}</span>
      <span className="w-16 text-right font-bold text-slate-900">{row.points}</span>
    </li>
  );
}

export default function LeaderboardPage() {
  const [period, setPeriod] = useState('WEEK');
  const [board, setBoard] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);
  const [toggling, setToggling] = useState(false);
  const [toggleError, setToggleError] = useState('');

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    api(`/api/play/leaderboard?period=${period}`)
      .then((b) => {
        if (cancelled) return;
        setBoard(b);
        setError('');
      })
      .catch((e) => !cancelled && setError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [period, reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  async function toggle() {
    setToggling(true);
    setToggleError('');
    try {
      await api('/api/play/me/leaderboard', { method: 'PATCH', body: { show: !board.showOnLeaderboard } });
      reload();
    } catch (e) {
      setToggleError(e.fieldErrors?.show || e.message);
    } finally {
      setToggling(false);
    }
  }

  const inTop = board?.top?.some((r) => r.me);

  return (
    <div className="mx-auto max-w-2xl space-y-6">
      <ModuleHeader badge="Play & Challenges" title="Leaderboard" subtitle="Top 20 players by points.">
        <Link href="/play" className="btn-outline">
          ← Back
        </Link>
      </ModuleHeader>

      <div className="flex rounded-lg bg-slate-100 p-1" role="tablist">
        {TABS.map((t) => (
          <button
            key={t.id}
            type="button"
            role="tab"
            aria-selected={period === t.id}
            onClick={() => setPeriod(t.id)}
            className={`flex-1 rounded-md px-3 py-2 text-sm font-semibold ${
              period === t.id ? 'bg-white text-brand-700 shadow-sm' : 'text-slate-500'
            }`}
          >
            {t.label}
          </button>
        ))}
      </div>

      <ErrorBanner message={error} onRetry={reload} />

      {loading && !board ? (
        <Spinner />
      ) : (
        board && (
          <>
            {board.top.length === 0 ? (
              <EmptyState emoji="🏆" title="No scores yet">
                {period === 'WEEK' ? 'Be the first to score this week!' : 'Play a game to get on the board.'}
              </EmptyState>
            ) : (
              <ol className="card divide-y divide-slate-100 overflow-hidden">
                {board.top.map((r) => (
                  <Row key={`${r.rank}-${r.displayName}`} row={r} />
                ))}
              </ol>
            )}

            {board.myRow && !inTop && (
              <div>
                <p className="mb-1 text-xs font-semibold uppercase text-slate-400">Your rank</p>
                <ol className="card overflow-hidden">
                  <Row row={board.myRow} />
                </ol>
              </div>
            )}

            <section className="card flex flex-wrap items-center justify-between gap-3 p-4">
              <div>
                <p className="font-semibold text-slate-800">Show me on the leaderboard</p>
                <p className="text-xs text-slate-500">
                  Others only see your first name and last initial, your level and points. When hidden, you still see
                  your own rank.
                </p>
                {toggleError && <p className="mt-1 text-[11px] text-red-600">{toggleError}</p>}
              </div>
              <button
                type="button"
                role="switch"
                aria-checked={board.showOnLeaderboard}
                onClick={toggle}
                disabled={toggling}
                className={`relative h-7 w-12 shrink-0 rounded-full transition ${
                  board.showOnLeaderboard ? 'bg-brand-600' : 'bg-slate-300'
                }`}
              >
                <span
                  className={`absolute top-0.5 h-6 w-6 rounded-full bg-white shadow transition-all ${
                    board.showOnLeaderboard ? 'left-[22px]' : 'left-0.5'
                  }`}
                />
                <span className="sr-only">Show me on the leaderboard</span>
              </button>
            </section>
          </>
        )
      )}
    </div>
  );
}
