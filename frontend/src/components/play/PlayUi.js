'use client';

// Building blocks for Play & Challenges (Module 3, Moune).

import { useEffect, useRef, useState } from 'react';
import { api } from '@/lib/api';
import { FieldError } from '@/components/care/CareUi';

export const GAME_LABEL = { TRIVIA: 'Pet Trivia', MEMORY_MATCH: 'Memory Match' };
export const GAME_EMOJI = { TRIVIA: '🧠', MEMORY_MATCH: '🃏' };
export const MAX_PHOTO_BYTES = 5 * 1024 * 1024;
const PHOTO_TYPES = ['image/jpeg', 'image/png', 'image/webp'];

/** null when the file is fine, otherwise a message for the user. */
export function photoProblem(file) {
  if (!file) return null;
  if (!PHOTO_TYPES.includes(file.type)) return 'Only JPG, PNG or WEBP photos are allowed';
  if (file.size > MAX_PHOTO_BYTES) return 'Photo is too large (max 5 MB)';
  return null;
}

export function formatSeconds(total) {
  const s = Math.max(0, Math.floor(total || 0));
  const m = Math.floor(s / 60);
  return `${m}:${String(s % 60).padStart(2, '0')}`;
}

export function LevelBar({ profile }) {
  if (!profile) return null;
  const pct = Math.min(100, Math.round((profile.pointsIntoLevel / profile.pointsPerLevel) * 100));
  return (
    <div>
      <div className="flex items-baseline justify-between text-sm">
        <span className="font-bold text-slate-800">Level {profile.level}</span>
        <span className="text-xs text-slate-500">
          {profile.pointsIntoLevel} / {profile.pointsPerLevel} pts to level {profile.level + 1}
        </span>
      </div>
      <div
        className="mt-1 h-3 overflow-hidden rounded-full bg-slate-100"
        role="progressbar"
        aria-valuenow={pct}
        aria-valuemin={0}
        aria-valuemax={100}
        aria-label="Progress to next level"
      >
        <div className="h-full rounded-full bg-brand-600 transition-all" style={{ width: `${pct}%` }} />
      </div>
    </div>
  );
}

export function StreakFlame({ streak = 0, longest }) {
  const lit = streak > 0;
  return (
    <div className="flex items-center gap-2" title={longest !== undefined ? `Longest streak: ${longest} days` : ''}>
      <span className={`text-2xl ${lit ? '' : 'opacity-30 grayscale'}`} aria-hidden="true">
        🔥
      </span>
      <div className="leading-tight">
        <div className="text-lg font-extrabold text-slate-900">{streak}</div>
        <div className="text-[11px] text-slate-500">day streak</div>
      </div>
    </div>
  );
}

export function BadgesRow({ badges = [] }) {
  return (
    <ul className="flex flex-wrap gap-2">
      {badges.map((b) => (
        <li
          key={b.id}
          className={`flex items-center gap-1.5 rounded-full border px-3 py-1 text-xs ${
            b.earned ? 'border-amber-200 bg-amber-50 text-amber-800' : 'border-slate-200 bg-slate-50 text-slate-400'
          }`}
          title={b.earned ? `Earned ${new Date(b.earnedAt).toLocaleDateString()}` : `Locked: ${b.requirement}`}
        >
          <span className={b.earned ? '' : 'grayscale opacity-50'} aria-hidden="true">
            {b.emoji}
          </span>
          <span className="font-semibold">{b.label}</span>
          {!b.earned && <span className="sr-only">(locked: {b.requirement})</span>}
        </li>
      ))}
    </ul>
  );
}

export function ProgressRing({ value = 0, max = 1, size = 56 }) {
  const stroke = 6;
  const r = (size - stroke) / 2;
  const c = 2 * Math.PI * r;
  const pct = Math.min(1, max ? value / max : 0);
  const done = value >= max;
  return (
    <div className="relative shrink-0" style={{ width: size, height: size }} aria-label={`${value} of ${max} done`}>
      <svg width={size} height={size} className="-rotate-90">
        <circle cx={size / 2} cy={size / 2} r={r} strokeWidth={stroke} className="fill-none stroke-slate-100" />
        <circle
          cx={size / 2}
          cy={size / 2}
          r={r}
          strokeWidth={stroke}
          strokeLinecap="round"
          strokeDasharray={c}
          strokeDashoffset={c * (1 - pct)}
          className={`fill-none transition-all ${done ? 'stroke-emerald-500' : 'stroke-brand-600'}`}
        />
      </svg>
      <span className="absolute inset-0 flex items-center justify-center text-xs font-bold text-slate-700">
        {done ? '✓' : `${value}/${max}`}
      </span>
    </div>
  );
}

/** What a game or check-in earned: points, level up, new badges. */
export function AwardSummary({ award }) {
  if (!award) return null;
  return (
    <div className="space-y-2 rounded-lg bg-brand-50 px-4 py-3 text-sm text-brand-800">
      <p>
        <span className="font-bold">+{award.points} points</span> · total {award.totalPoints} · level {award.level}
        {award.levelUp && <span className="ml-2 font-bold">🎉 Level up!</span>}
      </p>
      <p>🔥 {award.currentStreak}-day streak</p>
      {award.newBadges?.length > 0 && (
        <div>
          <p className="font-semibold">New badge{award.newBadges.length > 1 ? 's' : ''}!</p>
          <BadgesRow badges={award.newBadges} />
        </div>
      )}
    </div>
  );
}

/** Check-in dialog: optional pet, note and photo (required when the challenge says so). */
export function CheckinDialog({ challenge, pets = [], onClose, onDone }) {
  const [petId, setPetId] = useState('');
  const [note, setNote] = useState('');
  const [file, setFile] = useState(null);
  const [preview, setPreview] = useState('');
  const [errors, setErrors] = useState({});
  const [message, setMessage] = useState('');
  const [busy, setBusy] = useState(false);
  const inputRef = useRef(null);

  useEffect(() => {
    if (!file) {
      setPreview('');
      return undefined;
    }
    const url = URL.createObjectURL(file);
    setPreview(url);
    return () => URL.revokeObjectURL(url);
  }, [file]);

  useEffect(() => {
    function onKey(e) {
      if (e.key === 'Escape' && !busy) onClose();
    }
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [busy, onClose]);

  function pick(f) {
    const problem = photoProblem(f);
    setErrors((e) => ({ ...e, photo: problem || undefined }));
    setFile(problem ? null : f);
  }

  async function submit(e) {
    e.preventDefault();
    const local = {};
    if (note.length > 200) local.note = 'Keep the note under 200 characters';
    if (challenge.requiresPhoto && !file) local.photo = 'This challenge needs a photo';
    if (Object.keys(local).length) {
      setErrors(local);
      return;
    }
    setBusy(true);
    setErrors({});
    setMessage('');
    const form = new FormData();
    if (petId) form.append('petId', petId);
    if (note.trim()) form.append('note', note.trim());
    if (file) form.append('photo', file);
    try {
      const res = await api(`/api/play/challenges/${challenge.id}/checkin`, { method: 'POST', body: form });
      onDone(res);
    } catch (err) {
      setErrors(err.fieldErrors || {});
      setMessage(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-end justify-center bg-slate-900/40 p-0 sm:items-center sm:p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="checkin-title"
    >
      <form onSubmit={submit} className="card w-full max-w-md space-y-4 rounded-b-none p-5 sm:rounded-b-xl">
        <div>
          <h2 id="checkin-title" className="text-lg font-bold text-slate-900">
            Check in: {challenge.title}
          </h2>
          <p className="text-sm text-slate-500">{challenge.description}</p>
        </div>

        {pets.length > 0 && (
          <div>
            <label className="label" htmlFor="checkin-pet">
              Pet (optional)
            </label>
            <select id="checkin-pet" className="input" value={petId} onChange={(e) => setPetId(e.target.value)}>
              <option value="">No pet selected</option>
              {pets.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.name}
                </option>
              ))}
            </select>
            <FieldError errors={errors} name="petId" />
          </div>
        )}

        <div>
          <label className="label" htmlFor="checkin-note">
            Note (optional)
          </label>
          <textarea
            id="checkin-note"
            className="input"
            rows={2}
            maxLength={200}
            value={note}
            onChange={(e) => setNote(e.target.value)}
            placeholder="How did it go?"
          />
          <div className="mt-1 text-right text-[11px] text-slate-400">{note.length}/200</div>
          <FieldError errors={errors} name="note" />
        </div>

        <div>
          <span className="label">Photo {challenge.requiresPhoto ? '(required)' : '(optional)'}</span>
          <button
            type="button"
            onClick={() => inputRef.current?.click()}
            className="flex w-full items-center justify-center gap-3 rounded-lg border-2 border-dashed border-slate-200 p-3 text-sm text-slate-500 hover:border-brand-300"
          >
            {preview ? (
              // eslint-disable-next-line @next/next/no-img-element
              <img src={preview} alt="Selected" className="h-24 w-24 rounded-lg object-cover" />
            ) : (
              <span>📷 Tap to add a photo</span>
            )}
          </button>
          <input
            ref={inputRef}
            type="file"
            accept="image/jpeg,image/png,image/webp"
            className="hidden"
            onChange={(e) => pick(e.target.files?.[0] || null)}
          />
          <FieldError errors={errors} name="photo" />
        </div>

        {message && !Object.keys(errors).length && <p className="text-sm text-red-600">{message}</p>}

        <div className="flex justify-end gap-2">
          <button type="button" className="btn-outline" onClick={onClose} disabled={busy}>
            Cancel
          </button>
          <button type="submit" className="btn-primary" disabled={busy}>
            {busy ? 'Checking in…' : 'Check in'}
          </button>
        </div>
      </form>
    </div>
  );
}

/** One challenge row with its ring and a check-in button. */
export function ChallengeRow({ challenge, onCheckin }) {
  const c = challenge;
  return (
    <li className="flex items-center gap-3 py-3">
      <ProgressRing value={c.progress} max={c.targetCount} size={48} />
      <div className="min-w-0 flex-1">
        <p className="font-semibold text-slate-800">
          {c.title} {c.requiresPhoto && <span title="Needs a photo">📷</span>}
        </p>
        <p className="text-xs text-slate-500">
          {c.kind === 'DAILY' ? 'Today' : 'This week'} · {c.points} pts
          {c.targetCount > 1 && ` · ${c.targetCount} days`}
        </p>
      </div>
      {c.checkedInToday ? (
        <span className="badge bg-emerald-50 text-emerald-700">✓ Done today</span>
      ) : c.completed ? (
        <span className="badge bg-emerald-50 text-emerald-700">✓ Completed</span>
      ) : (
        <button type="button" className="btn-primary shrink-0 px-3 py-1.5 text-sm" onClick={() => onCheckin(c)}>
          Check in
        </button>
      )}
    </li>
  );
}
