'use client';

import { useEffect, useRef, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { ErrorBanner, ModuleHeader } from '@/components/care/CareUi';
import { AwardSummary, formatSeconds } from '@/components/play/PlayUi';

const LETTERS = ['A', 'B', 'C', 'D'];

export default function TriviaPage() {
  const [phase, setPhase] = useState('start'); // start | playing | result
  const [game, setGame] = useState(null);
  const [index, setIndex] = useState(0);
  const [answers, setAnswers] = useState([]);
  const [elapsed, setElapsed] = useState(0);
  const [result, setResult] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const startRef = useRef(0);

  useEffect(() => {
    if (phase !== 'playing') return undefined;
    const t = setInterval(() => setElapsed(Math.floor((Date.now() - startRef.current) / 1000)), 500);
    return () => clearInterval(t);
  }, [phase]);

  async function start() {
    setBusy(true);
    setError('');
    try {
      const g = await api('/api/play/trivia/start', { method: 'POST' });
      setGame(g);
      setAnswers(new Array(g.questions.length).fill(null));
      setIndex(0);
      setElapsed(0);
      setResult(null);
      startRef.current = Date.now();
      setPhase('playing');
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  function choose(option) {
    setAnswers((a) => a.map((v, i) => (i === index ? option : v)));
  }

  async function submit(finalAnswers) {
    setBusy(true);
    setError('');
    try {
      const res = await api(`/api/play/trivia/${game.sessionId}/submit`, {
        method: 'POST',
        body: { answers: finalAnswers, durationSec: Math.floor((Date.now() - startRef.current) / 1000) },
      });
      setResult(res);
      setPhase('result');
    } catch (e) {
      setError(e.message);
      if (e.status === 409 || e.status === 404) setPhase('start');
    } finally {
      setBusy(false);
    }
  }

  function next() {
    if (index + 1 < game.questions.length) setIndex(index + 1);
    else submit(answers);
  }

  function skip() {
    choose(null);
    if (index + 1 < game.questions.length) setIndex(index + 1);
    else submit(answers.map((v, i) => (i === index ? null : v)));
  }

  const q = game?.questions?.[index];
  const total = game?.questions?.length || 0;
  const remaining = game ? game.timeLimitSeconds - elapsed : 0;

  return (
    <div className="mx-auto max-w-2xl space-y-6">
      <ModuleHeader badge="Play & Challenges" title="Pet Trivia" subtitle="How well do you know pet care?">
        <Link href="/play" className="btn-outline">
          ← Back
        </Link>
      </ModuleHeader>

      <ErrorBanner message={error} />

      {phase === 'start' && (
        <section className="card space-y-4 p-6 text-center">
          <div className="text-5xl" aria-hidden="true">
            🧠
          </div>
          <h2 className="text-xl font-bold text-slate-900">Ready for 10 questions?</h2>
          <ul className="mx-auto max-w-sm space-y-1 text-left text-sm text-slate-600">
            <li>✅ 10 points for each correct answer</li>
            <li>⚡ Up to 20 bonus points for finishing within a minute</li>
            <li>⏱️ You have 15 minutes to submit</li>
          </ul>
          <button type="button" className="btn-primary w-full sm:w-auto" onClick={start} disabled={busy}>
            {busy ? 'Starting…' : 'Start trivia'}
          </button>
        </section>
      )}

      {phase === 'playing' && q && (
        <section className="space-y-4">
          <div className="flex items-center justify-between text-sm text-slate-600">
            <span>
              Question {index + 1} of {total}
            </span>
            <span className={`font-mono font-semibold ${remaining < 60 ? 'text-red-600' : ''}`}>
              ⏱️ {formatSeconds(elapsed)}
            </span>
          </div>
          <div className="h-2 overflow-hidden rounded-full bg-slate-100">
            <div
              className="h-full rounded-full bg-brand-600 transition-all"
              style={{ width: `${((index + 1) / total) * 100}%` }}
            />
          </div>

          <div className="card space-y-4 p-5">
            <div className="flex flex-wrap gap-2 text-[11px]">
              <span className="badge bg-slate-100 text-slate-600">{q.category.replace('_', ' ').toLowerCase()}</span>
              <span className="badge bg-slate-100 text-slate-600">{q.difficulty.toLowerCase()}</span>
            </div>
            <h2 className="text-lg font-bold text-slate-900 sm:text-xl">{q.text}</h2>
            <div className="grid gap-3">
              {q.options.map((opt, i) => {
                const selected = answers[index] === i;
                return (
                  <button
                    key={i}
                    type="button"
                    onClick={() => choose(i)}
                    aria-pressed={selected}
                    className={`flex min-h-[56px] items-center gap-3 rounded-xl border-2 px-4 py-3 text-left text-base transition ${
                      selected
                        ? 'border-brand-600 bg-brand-50 text-brand-800'
                        : 'border-slate-200 bg-white hover:border-brand-300'
                    }`}
                  >
                    <span
                      className={`flex h-8 w-8 shrink-0 items-center justify-center rounded-full text-sm font-bold ${
                        selected ? 'bg-brand-600 text-white' : 'bg-slate-100 text-slate-600'
                      }`}
                    >
                      {LETTERS[i]}
                    </span>
                    <span>{opt}</span>
                  </button>
                );
              })}
            </div>
          </div>

          <div className="flex justify-between gap-2">
            <button type="button" className="btn-outline" onClick={skip} disabled={busy}>
              Skip
            </button>
            <button type="button" className="btn-primary" onClick={next} disabled={busy || answers[index] === null}>
              {busy ? 'Checking…' : index + 1 < total ? 'Next →' : 'Finish'}
            </button>
          </div>
        </section>
      )}

      {phase === 'result' && result && (
        <section className="space-y-4">
          <div className="card space-y-2 p-6 text-center">
            <div className="text-5xl" aria-hidden="true">
              {result.correctCount >= 8 ? '🏆' : result.correctCount >= 5 ? '🎉' : '🐾'}
            </div>
            <h2 className="text-2xl font-extrabold text-slate-900">
              {result.correctCount} / {result.questionCount} correct
            </h2>
            <p className="text-slate-600">
              Score {result.score} ({result.correctCount * 10} + {result.speedBonus} speed bonus)
            </p>
          </div>
          <AwardSummary award={result.award} />

          <ol className="space-y-3">
            {result.answers.map((a, i) => (
              <li key={`${a.questionId}-${i}`} className="card space-y-2 p-4">
                <p className="font-semibold text-slate-800">
                  {a.correct ? '✅' : '❌'} {i + 1}. {a.text}
                </p>
                {a.options.length > 0 && (
                  <ul className="space-y-1 text-sm">
                    {a.options.map((opt, j) => (
                      <li
                        key={j}
                        className={`rounded-md px-2 py-1 ${
                          j === a.correctIndex
                            ? 'bg-emerald-50 font-semibold text-emerald-800'
                            : j === a.yourAnswer
                              ? 'bg-red-50 text-red-700 line-through'
                              : 'text-slate-600'
                        }`}
                      >
                        {LETTERS[j]}. {opt}
                        {j === a.yourAnswer && ' (your answer)'}
                      </li>
                    ))}
                  </ul>
                )}
                {a.yourAnswer === null && <p className="text-xs text-slate-500">Skipped</p>}
                {a.explanation && <p className="text-sm text-slate-600">💡 {a.explanation}</p>}
              </li>
            ))}
          </ol>

          <div className="flex flex-wrap justify-center gap-2">
            <button type="button" className="btn-primary" onClick={start} disabled={busy}>
              Play again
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
