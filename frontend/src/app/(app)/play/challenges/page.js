'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { EmptyState, ErrorBanner, ModuleHeader } from '@/components/care/CareUi';
import { AwardSummary, CheckinDialog, ProgressRing } from '@/components/play/PlayUi';
import Spinner from '@/components/Spinner';

function ChallengeCard({ c, onCheckin }) {
  return (
    <li className="card flex gap-4 p-4">
      <ProgressRing value={c.progress} max={c.targetCount} size={64} />
      <div className="min-w-0 flex-1 space-y-1">
        <div className="flex flex-wrap items-center gap-2">
          <h3 className="font-bold text-slate-900">{c.title}</h3>
          {c.requiresPhoto && <span className="badge bg-sky-50 text-sky-700">📷 Photo</span>}
        </div>
        <p className="text-sm text-slate-600">{c.description}</p>
        <p className="text-xs text-slate-500">
          {c.points} pts ·{' '}
          {c.kind === 'DAILY'
            ? 'once today'
            : `${c.targetCount} day${c.targetCount > 1 ? 's' : ''} between ${c.periodStart} and ${c.periodEnd}`}
        </p>
        <div className="pt-1">
          {c.checkedInToday ? (
            <span className="badge bg-emerald-50 text-emerald-700">✓ Checked in today</span>
          ) : c.completed ? (
            <span className="badge bg-emerald-50 text-emerald-700">✓ Completed for this week</span>
          ) : (
            <button type="button" className="btn-primary px-3 py-1.5 text-sm" onClick={() => onCheckin(c)}>
              Check in
            </button>
          )}
        </div>
      </div>
    </li>
  );
}

export default function ChallengesPage() {
  const [list, setList] = useState(null);
  const [pets, setPets] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);
  const [checkingIn, setCheckingIn] = useState(null);
  const [done, setDone] = useState(null);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    api('/api/play/challenges')
      .then((l) => {
        if (cancelled) return;
        setList(l || []);
        setError('');
      })
      .catch((e) => !cancelled && setError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [reloadKey]);

  useEffect(() => {
    api('/api/pets')
      .then((l) => setPets(l || []))
      .catch(() => setPets([]));
  }, []);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);
  const daily = (list || []).filter((c) => c.kind === 'DAILY');
  const weekly = (list || []).filter((c) => c.kind === 'WEEKLY');

  return (
    <div className="space-y-6">
      <ModuleHeader
        badge="Play & Challenges"
        title="Challenges"
        subtitle="Small daily and weekly care habits. One check-in per challenge per day."
      >
        <Link href="/play" className="btn-outline">
          ← Back
        </Link>
      </ModuleHeader>

      <ErrorBanner message={error} onRetry={reload} />

      {done && (
        <div className="space-y-2" role="status">
          <p className="text-sm font-semibold text-emerald-700">
            {done.completedNow
              ? `🎉 Challenge complete: ${done.challenge.title} (+${done.pointsAwarded} pts)`
              : `✓ Checked in: ${done.challenge.title} (${done.challenge.progress}/${done.challenge.targetCount})`}
          </p>
          <AwardSummary award={done.award} />
        </div>
      )}

      {loading && !list ? (
        <Spinner />
      ) : list && list.length === 0 && !error ? (
        <EmptyState emoji="✅" title="No challenges yet">
          New challenges will appear here soon.
        </EmptyState>
      ) : (
        list && (
          <>
            <section className="space-y-3">
              <h2 className="text-lg font-bold text-slate-900">Daily</h2>
              <ul className="grid gap-3 md:grid-cols-2">
                {daily.map((c) => (
                  <ChallengeCard key={c.id} c={c} onCheckin={setCheckingIn} />
                ))}
              </ul>
            </section>
            {weekly.length > 0 && (
              <section className="space-y-3">
                <h2 className="text-lg font-bold text-slate-900">This week</h2>
                <ul className="grid gap-3 md:grid-cols-2">
                  {weekly.map((c) => (
                    <ChallengeCard key={c.id} c={c} onCheckin={setCheckingIn} />
                  ))}
                </ul>
              </section>
            )}
          </>
        )
      )}

      {checkingIn && (
        <CheckinDialog
          challenge={checkingIn}
          pets={pets}
          onClose={() => setCheckingIn(null)}
          onDone={(res) => {
            setCheckingIn(null);
            setDone(res);
            setList((l) => (l || []).map((c) => (c.id === res.challenge.id ? res.challenge : c)));
          }}
        />
      )}
    </div>
  );
}
