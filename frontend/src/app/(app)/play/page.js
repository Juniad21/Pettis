'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { formatDateTime } from '@/lib/format';
import { EmptyState, ErrorBanner, ModuleHeader } from '@/components/care/CareUi';
import {
  AwardSummary,
  BadgesRow,
  ChallengeRow,
  CheckinDialog,
  GAME_EMOJI,
  GAME_LABEL,
  LevelBar,
  StreakFlame,
} from '@/components/play/PlayUi';
import Spinner from '@/components/Spinner';

const GAMES = [
  {
    href: '/play/trivia',
    emoji: '🧠',
    title: 'Pet Trivia',
    text: '10 questions on pet care, food, behaviour and safety. Faster answers earn a bonus.',
  },
  {
    href: '/play/memory',
    emoji: '🃏',
    title: 'Memory Match',
    text: 'Flip the cards and find every pair in as few moves as you can.',
  },
];

export default function PlayHubPage() {
  const [me, setMe] = useState(null);
  const [challenges, setChallenges] = useState(null);
  const [pets, setPets] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);
  const [checkingIn, setCheckingIn] = useState(null);
  const [lastAward, setLastAward] = useState(null);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    Promise.all([api('/api/play/me'), api('/api/play/challenges')])
      .then(([m, c]) => {
        if (cancelled) return;
        setMe(m);
        setChallenges(c || []);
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
      .then((list) => setPets(list || []))
      .catch(() => setPets([]));
  }, []);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  const daily = (challenges || []).filter((c) => c.kind === 'DAILY');
  const profile = me?.profile;

  return (
    <div className="space-y-6">
      <ModuleHeader
        badge="Module 3 · Play & Challenges"
        title="Play & Challenges"
        subtitle="Play pet games, complete care challenges, earn points and badges."
      >
        <Link href="/play/leaderboard" className="btn-outline">
          🏆 Leaderboard
        </Link>
      </ModuleHeader>

      <ErrorBanner message={error} onRetry={reload} />

      {loading && !me ? (
        <Spinner />
      ) : (
        me && (
          <>
            {/* player card */}
            <section className="card space-y-4 p-5">
              <div className="flex flex-wrap items-center justify-between gap-4">
                <div>
                  <p className="text-sm text-slate-500">Player</p>
                  <p className="text-xl font-extrabold text-slate-900">{profile.displayName}</p>
                  <p className="text-sm text-slate-500">
                    {profile.totalPoints} points · {profile.gamesPlayed} games · {profile.challengesCompleted}{' '}
                    challenges completed
                  </p>
                </div>
                <StreakFlame streak={profile.currentStreak} longest={profile.longestStreak} />
              </div>
              <LevelBar profile={profile} />
              <div>
                <p className="mb-2 text-sm font-semibold text-slate-700">Badges</p>
                <BadgesRow badges={me.badges} />
              </div>
            </section>

            {lastAward && <AwardSummary award={lastAward} />}

            <div className="grid gap-6 lg:grid-cols-2">
              {/* today's challenges */}
              <section className="card p-5">
                <div className="flex items-center justify-between">
                  <h2 className="text-lg font-bold text-slate-900">Today's challenges</h2>
                  <Link href="/play/challenges" className="text-sm font-semibold text-brand-700 hover:underline">
                    All challenges →
                  </Link>
                </div>
                {daily.length === 0 ? (
                  <p className="py-6 text-center text-sm text-slate-500">No daily challenges right now.</p>
                ) : (
                  <ul className="divide-y divide-slate-100">
                    {daily.map((c) => (
                      <ChallengeRow key={c.id} challenge={c} onCheckin={setCheckingIn} />
                    ))}
                  </ul>
                )}
              </section>

              {/* games */}
              <section className="space-y-4">
                {GAMES.map((g) => (
                  <Link
                    key={g.href}
                    href={g.href}
                    className="card flex items-center gap-4 p-5 transition hover:border-brand-300 hover:shadow-md"
                  >
                    <span className="text-4xl" aria-hidden="true">
                      {g.emoji}
                    </span>
                    <div>
                      <h3 className="text-lg font-bold text-slate-900">{g.title}</h3>
                      <p className="text-sm text-slate-500">{g.text}</p>
                    </div>
                  </Link>
                ))}
              </section>
            </div>

            {/* recent results */}
            <section className="space-y-3">
              <h2 className="text-lg font-bold text-slate-900">Recent results</h2>
              {me.recentResults.length === 0 ? (
                <EmptyState emoji="🎮" title="No games yet">
                  Play your first game to earn points and the First game badge.
                </EmptyState>
              ) : (
                <ul className="card divide-y divide-slate-100">
                  {me.recentResults.map((r) => (
                    <li key={r.id} className="flex items-center gap-3 px-4 py-3">
                      <span className="text-2xl" aria-hidden="true">
                        {GAME_EMOJI[r.gameType]}
                      </span>
                      <div className="min-w-0 flex-1">
                        <p className="font-semibold text-slate-800">{GAME_LABEL[r.gameType] || r.gameType}</p>
                        <p className="text-xs text-slate-500">
                          {r.details} · {formatDateTime(r.completedAt)}
                        </p>
                      </div>
                      <span className="font-bold text-brand-700">+{r.pointsAwarded}</span>
                    </li>
                  ))}
                </ul>
              )}
            </section>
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
            setLastAward(res.award);
            reload();
          }}
        />
      )}
    </div>
  );
}
