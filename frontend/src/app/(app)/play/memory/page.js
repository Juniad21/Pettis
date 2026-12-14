'use client';

import { useEffect, useRef, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { ErrorBanner, FieldError, ModuleHeader } from '@/components/care/CareUi';
import { AwardSummary, formatSeconds } from '@/components/play/PlayUi';

const EMOJIS = ['🐶', '🐱', '🐰', '🐹', '🦜', '🐠', '🐢', '🐴', '🦴', '🧶'];
const PAIR_OPTIONS = [6, 8, 10];

/** Small seeded random generator (mulberry32), so the layout comes from the server's seed. */
function seeded(seed) {
  let a = seed >>> 0;
  return () => {
    a = (a + 0x6d2b79f5) >>> 0;
    let t = a;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

function layout(pairs, seed) {
  const rand = seeded(seed);
  const cards = [];
  EMOJIS.slice(0, pairs).forEach((emoji, i) => {
    cards.push({ key: `${i}a`, pair: i, emoji });
    cards.push({ key: `${i}b`, pair: i, emoji });
  });
  for (let i = cards.length - 1; i > 0; i -= 1) {
    const j = Math.floor(rand() * (i + 1));
    [cards[i], cards[j]] = [cards[j], cards[i]];
  }
  return cards;
}

export default function MemoryPage() {
  const [pairs, setPairs] = useState(8);
  const [phase, setPhase] = useState('start'); // start | playing | result
  const [game, setGame] = useState(null);
  const [cards, setCards] = useState([]);
  const [open, setOpen] = useState([]);
  const [matched, setMatched] = useState(() => new Set());
  const [moves, setMoves] = useState(0);
  const [elapsed, setElapsed] = useState(0);
  const [result, setResult] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [errors, setErrors] = useState({});
  const startRef = useRef(0);
  const lockRef = useRef(false);

  useEffect(() => {
    if (phase !== 'playing') return undefined;
    const t = setInterval(() => setElapsed(Math.floor((Date.now() - startRef.current) / 1000)), 500);
    return () => clearInterval(t);
  }, [phase]);

  async function start() {
    setBusy(true);
    setError('');
    setErrors({});
    try {
      const g = await api('/api/play/memory/start', { method: 'POST', body: { pairs } });
      setGame(g);
      setCards(layout(g.pairs, g.seed));
      setOpen([]);
      setMatched(new Set());
      setMoves(0);
      setElapsed(0);
      setResult(null);
      lockRef.current = false;
      startRef.current = Date.now();
      setPhase('playing');
    } catch (e) {
      setErrors(e.fieldErrors || {});
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  async function submit(finalMoves) {
    setBusy(true);
    setError('');
    try {
      const res = await api(`/api/play/memory/${game.sessionId}/submit`, {
        method: 'POST',
        body: { moves: finalMoves, durationSec: Math.max(0, Math.floor((Date.now() - startRef.current) / 1000)) },
      });
      setResult(res);
      setPhase('result');
    } catch (e) {
      setError(e.message);
      setPhase('start');
    } finally {
      setBusy(false);
    }
  }

  function flip(index) {
    if (lockRef.current || busy) return;
    if (open.includes(index) || matched.has(cards[index].pair)) return;
    if (open.length === 0) {
      setOpen([index]);
      return;
    }
    const first = open[0];
    const nextMoves = moves + 1;
    setMoves(nextMoves);
    setOpen([first, index]);
    if (cards[first].pair === cards[index].pair) {
      const done = new Set(matched);
      done.add(cards[index].pair);
      setMatched(done);
      setOpen([]);
      if (done.size === game.pairs) submit(nextMoves);
    } else {
      lockRef.current = true;
      setTimeout(() => {
        setOpen([]);
        lockRef.current = false;
      }, 800);
    }
  }

  const cols = game?.pairs === 10 ? 'grid-cols-4 sm:grid-cols-5' : 'grid-cols-4';

  return (
    <div className="mx-auto max-w-2xl space-y-6">
      <ModuleHeader badge="Play & Challenges" title="Memory Match" subtitle="Find every pair in as few moves as you can.">
        <Link href="/play" className="btn-outline">
          ← Back
        </Link>
      </ModuleHeader>

      <ErrorBanner message={error} />

      {phase === 'start' && (
        <section className="card space-y-5 p-6 text-center">
          <div className="text-5xl" aria-hidden="true">
            🃏
          </div>
          <div>
            <p className="label">How many pairs?</p>
            <div className="mt-2 flex justify-center gap-2" role="radiogroup" aria-label="Number of pairs">
              {PAIR_OPTIONS.map((p) => (
                <button
                  key={p}
                  type="button"
                  role="radio"
                  aria-checked={pairs === p}
                  onClick={() => setPairs(p)}
                  className={`min-w-[64px] rounded-xl border-2 px-4 py-3 font-bold ${
                    pairs === p ? 'border-brand-600 bg-brand-50 text-brand-800' : 'border-slate-200 text-slate-600'
                  }`}
                >
                  {p}
                </button>
              ))}
            </div>
            <FieldError errors={errors} name="pairs" />
          </div>
          <p className="text-sm text-slate-500">
            Fewer moves mean more points, and a quick finish adds up to 20 bonus points.
          </p>
          <button type="button" className="btn-primary w-full sm:w-auto" onClick={start} disabled={busy}>
            {busy ? 'Shuffling…' : 'Start game'}
          </button>
        </section>
      )}

      {phase === 'playing' && (
        <section className="space-y-4">
          <div className="flex items-center justify-between rounded-lg bg-white px-4 py-2 text-sm font-semibold text-slate-700 shadow-sm">
            <span>Moves: {moves}</span>
            <span>
              Pairs: {matched.size}/{game.pairs}
            </span>
            <span className="font-mono">⏱️ {formatSeconds(elapsed)}</span>
          </div>
          <div className={`grid gap-2 sm:gap-3 ${cols}`}>
            {cards.map((card, i) => {
              const faceUp = open.includes(i) || matched.has(card.pair);
              const isMatched = matched.has(card.pair);
              return (
                <button
                  key={card.key}
                  type="button"
                  onClick={() => flip(i)}
                  aria-label={faceUp ? card.emoji : 'Hidden card'}
                  className="aspect-square [perspective:600px]"
                  disabled={isMatched}
                >
                  <span
                    className={`relative block h-full w-full rounded-xl transition-transform duration-300 [transform-style:preserve-3d] ${
                      faceUp ? '[transform:rotateY(180deg)]' : ''
                    }`}
                  >
                    <span className="absolute inset-0 flex items-center justify-center rounded-xl bg-brand-600 text-2xl text-white shadow [backface-visibility:hidden]">
                      🐾
                    </span>
                    <span
                      className={`absolute inset-0 flex items-center justify-center rounded-xl border-2 text-3xl shadow [backface-visibility:hidden] [transform:rotateY(180deg)] sm:text-4xl ${
                        isMatched ? 'border-emerald-300 bg-emerald-50' : 'border-brand-200 bg-white'
                      }`}
                    >
                      {card.emoji}
                    </span>
                  </span>
                </button>
              );
            })}
          </div>
          {busy && <p className="text-center text-sm text-slate-500">Saving your result…</p>}
        </section>
      )}

      {phase === 'result' && result && (
        <section className="space-y-4">
          <div className="card space-y-2 p-6 text-center">
            <div className="text-5xl" aria-hidden="true">
              🎉
            </div>
            <h2 className="text-2xl font-extrabold text-slate-900">All {result.pairs} pairs found!</h2>
            <p className="text-slate-600">
              {result.moves} moves in {formatSeconds(result.durationSec)} · time bonus {result.timeBonus}
            </p>
            <p className="text-3xl font-extrabold text-brand-700">{result.score} points</p>
          </div>
          <AwardSummary award={result.award} />
          <div className="flex flex-wrap justify-center gap-2">
            <button type="button" className="btn-primary" onClick={start} disabled={busy}>
              Play again
            </button>
            <button type="button" className="btn-outline" onClick={() => setPhase('start')}>
              Change pairs
            </button>
            <Link href="/play" className="btn-outline">
              Back to Play
            </Link>
          </div>
        </section>
      )}
    </div>
  );
}
