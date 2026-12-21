// Pet care challenges and check-ins.
// Feature: Games and Challenges.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { EmptyState, ErrorBanner, ModuleHeader } from '@/components/ui/CareUi';
import { AwardSummary, CheckinDialog, ProgressRing } from '@/features/play/components/PlayUi';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import { formatDay } from '@/lib/dateFormat';

function ChallengeCard({ c, onCheckin }) {
  return (
    <li className="card flex gap-4 p-4">
      <ProgressRing value={c.progress} max={c.targetCount} size={64} />
      <div className="min-w-0 flex-1 space-y-1">
        <div className="flex flex-wrap items-center gap-2">
          <h3 className="font-bold text-brand-900">{c.title}</h3>
          {c.requiresPhoto && <span className="badge bg-info-50 text-info-700"><Emoji name="camera" decorative /> Photo</span>}
        </div>
        <p className="text-sm text-slate-600">{c.description}</p>
        <p className="text-sm text-slate-600">
          {c.points} pts ·{' '}
          {c.kind === 'DAILY'
            ? 'once today'
            : `${c.targetCount} day${c.targetCount > 1 ? 's' : ''} between ${formatDay(c.periodStart)} and ${formatDay(c.periodEnd)}`}
        </p>
        <div className="pt-1">
          {c.checkedInToday ? (
            <span className="badge bg-mint-100 text-brand-800"><Emoji name="check" decorative /> Checked in today</span>
          ) : c.completed ? (
            <span className="badge bg-mint-100 text-brand-800"><Emoji name="check" decorative /> Completed for this week</span>
          ) : (
            <button type="button" className="btn-accent" onClick={() => onCheckin(c)}>
              <Emoji name="check" decorative /> Check in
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
        icon="trophy"
        pets={['dog', 'rabbit']}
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
          <p className="text-sm font-semibold text-brand-800">
            {done.completedNow
              ? <><Emoji name="party" decorative /> {`Challenge complete: ${done.challenge.title} (+${done.pointsAwarded} pts)`}</>
              : <><Emoji name="check" decorative /> {`Checked in: ${done.challenge.title} (${done.challenge.progress}/${done.challenge.targetCount})`}</>}
          </p>
          <AwardSummary award={done.award} />
        </div>
      )}

      {loading && !list ? (
        <Spinner />
      ) : list && list.length === 0 && !error ? (
        <EmptyState emoji="check" title="No challenges yet" action={{ label: 'Play a game', href: '/play', icon: 'game' }}>
          New challenges will appear here soon.
        </EmptyState>
      ) : (
        list && (
          <>
            <section className="space-y-3">
              <h2 className="text-lg font-bold text-brand-900">Daily</h2>
              <ul className="auto-grid auto-grid-wide">
                {daily.map((c) => (
                  <ChallengeCard key={c.id} c={c} onCheckin={setCheckingIn} />
                ))}
              </ul>
            </section>
            {weekly.length > 0 && (
              <section className="space-y-3">
                <h2 className="text-lg font-bold text-brand-900">This week</h2>
                <ul className="auto-grid auto-grid-wide">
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
