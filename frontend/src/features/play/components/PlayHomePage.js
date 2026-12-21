// Choose a game and see points and badges.
// Feature: Games and Challenges.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import ModuleTiles from '@/components/ModuleTiles';
import { EmptyState, ErrorBanner, ModuleHeader } from '@/components/ui/CareUi';
import {
  AwardSummary,
  BadgesRow,
  ChallengeRow,
  CheckinDialog,
  GAME_EMOJI,
  GAME_LABEL,
  LevelBar,
  StreakFlame,
} from '@/features/play/components/PlayUi';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import StatCard from '@/components/ui/StatCard';
import DateTimeBadge from '@/components/ui/DateTimeBadge';

const GAMES = [
  {
    href: '/play/trivia',
    icon: 'brain',
    title: 'Pet Trivia',
    text: '10 questions on pet care, food, behaviour and safety. Faster answers earn a bonus.',
  },
  {
    href: '/play/memory',
    icon: 'joker',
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
        icon="game"
        pets={['dog', 'cat', 'bird']}
        title="Play and earn badges"
        subtitle="Play a quick game or finish a care challenge to earn points."
      >
        <Link href="/play/trivia" className="btn-accent btn-lg">
          <Emoji name="brain" decorative /> Play a game
        </Link>
      </ModuleHeader>

      <ModuleTiles of="play" />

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
                  <p className="text-sm text-slate-600">Player</p>
                  <p className="text-xl font-extrabold text-slate-900">{profile.displayName}</p>
                </div>
                <StreakFlame streak={profile.currentStreak} longest={profile.longestStreak} />
              </div>
              <div className="grid gap-3 sm:grid-cols-3">
                <StatCard icon="star" label="Points" value={profile.totalPoints} />
                <StatCard icon="game" label="Games played" value={profile.gamesPlayed} />
                <StatCard icon="trophy" label="Challenges done" value={profile.challengesCompleted} />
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
                  <h2 className="text-lg font-bold text-brand-900">Today&apos;s challenges</h2>
                  <Link href="/play/challenges" className="text-btn">
                    All challenges →
                  </Link>
                </div>
                {daily.length === 0 ? (
                  <p className="py-6 text-center text-sm text-slate-600">No daily challenges right now.</p>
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
                    className="card card-link flex items-center gap-4 p-5"
                  >
                    <span className="text-4xl" aria-hidden="true">
                      <Emoji name={g.icon} decorative />
                    </span>
                    <div>
                      <h3 className="text-lg font-bold text-brand-900">{g.title}</h3>
                      <p className="text-sm text-slate-600">{g.text}</p>
                    </div>
                  </Link>
                ))}
              </section>
            </div>

            {/* recent results */}
            <section className="space-y-3">
              <h2 className="text-lg font-bold text-brand-900">Recent results</h2>
              {me.recentResults.length === 0 ? (
                <EmptyState emoji="game" title="No games yet" action={{ label: 'Play the quiz', href: '/play/trivia', icon: 'brain' }}>
                  Play your first game to earn points and the First game badge.
                </EmptyState>
              ) : (
                <ul className="card divide-y divide-slate-100">
                  {me.recentResults.map((r) => (
                    <li key={r.id} className="flex items-center gap-3 px-4 py-3">
                      <span className="text-2xl" aria-hidden="true">
                        <Emoji name={GAME_EMOJI[r.gameType] || 'game'} decorative />
                      </span>
                      <div className="min-w-0 flex-1">
                        <p className="font-semibold text-slate-800">{GAME_LABEL[r.gameType] || r.gameType}</p>
                        <p className="text-sm text-slate-600">{r.details}</p>
                      </div>
                      <DateTimeBadge value={r.completedAt} column className="hidden sm:inline-flex" />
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
