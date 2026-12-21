// Parts shared by the game pages.
// Feature: Games and Challenges.
'use client';

// Building blocks for Play & Challenges (Module 3, Moune).

import { useState } from 'react';
import { api } from '@/lib/api';
import { formatDay } from '@/lib/dateFormat';
import { speciesEmoji } from '@/lib/media';
import { FieldError } from '@/components/ui/CareUi';
import Button from '@/components/ui/Button';
import Emoji from '@/components/ui/Emoji';
import Modal from '@/components/ui/Modal';
import OptionCards from '@/components/ui/OptionCards';
import PhotoPicker from '@/components/ui/PhotoPicker';

export const GAME_LABEL = { TRIVIA: 'Pet Trivia', MEMORY_MATCH: 'Memory Match' };
export const GAME_EMOJI = { TRIVIA: 'brain', MEMORY_MATCH: 'joker' };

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
        <span className="text-sm text-slate-600">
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
        <Emoji name="fire" decorative />
      </span>
      <div className="leading-tight">
        <div className="text-lg font-extrabold text-slate-900">{streak}</div>
        <div className="text-sm text-slate-600">day streak</div>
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
          className={`flex items-center gap-2 rounded-full border px-3.5 py-1.5 text-sm ${
            b.earned ? 'border-sun-200 bg-sun-50 text-sun-700' : 'border-slate-200 bg-slate-50 text-slate-600'
          }`}
          title={b.earned ? `Earned ${formatDay(b.earnedAt)}` : `Locked: ${b.requirement}`}
        >
          <span className={b.earned ? '' : 'grayscale opacity-50'} aria-hidden="true">
            <Emoji name={b.emoji} decorative />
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
          className={`fill-none transition-all ${done ? 'stroke-brand-500' : 'stroke-brand-600'}`}
        />
      </svg>
      <span className="absolute inset-0 flex items-center justify-center text-xs font-bold text-slate-700">
        {done ? <Emoji name="check" decorative /> : `${value}/${max}`}
      </span>
    </div>
  );
}

/** What a game or check-in earned: points, level up, new badges. */
export function AwardSummary({ award }) {
  if (!award) return null;
  return (
    <div className="space-y-2 rounded-lg bg-mint-100 px-4 py-3 text-sm text-brand-800">
      <p>
        <span className="font-bold">+{award.points} points</span> · total {award.totalPoints} · level {award.level}
        {award.levelUp && <span className="ml-2 font-bold"><Emoji name="party" decorative /> Level up!</span>}
      </p>
      <p><Emoji name="fire" decorative /> {award.currentStreak}-day streak</p>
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
  const [errors, setErrors] = useState({});
  const [message, setMessage] = useState('');
  const [busy, setBusy] = useState(false);

  function pick(f) {
    setErrors((e) => ({ ...e, photo: undefined }));
    setFile(f);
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
    <Modal open title={`Check in: ${challenge.title}`} icon="trophy" onClose={() => !busy && onClose()}>
      <form onSubmit={submit} className="space-y-4">
        <p className="text-sm text-slate-600">{challenge.description}</p>

        {pets.length > 0 && (
          <OptionCards
            legend="Which pet? (optional)"
            compact
            columns={2}
            options={[
              { value: '', label: 'No pet selected', icon: 'paw' },
              ...pets.map((p) => ({ value: String(p.id), label: p.name, icon: speciesEmoji(p.species) })),
            ]}
            value={petId}
            onChange={setPetId}
            error={errors.petId}
          />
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
          <div className="mt-1 text-right text-sm text-slate-600">{note.length}/200</div>
          <FieldError errors={errors} name="note" />
        </div>

        <PhotoPicker
          label={`Photo ${challenge.requiresPhoto ? '(required)' : '(optional)'}`}
          onFile={pick}
          onRemove={() => setFile(null)}
          error={errors.photo}
        />

        {message && !Object.keys(errors).length && <p className="text-sm text-danger-700">{message}</p>}

        <div className="flex justify-end gap-2">
          <button type="button" className="btn-outline" onClick={onClose} disabled={busy}>
            Cancel
          </button>
          <Button type="submit" variant="accent" icon="check" loading={busy}>
            Check in
          </Button>
        </div>
      </form>
    </Modal>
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
          {c.title} {c.requiresPhoto && <span title="Needs a photo"><Emoji name="camera" decorative /></span>}
        </p>
        <p className="text-sm text-slate-600">
          {c.kind === 'DAILY' ? 'Today' : 'This week'} · {c.points} pts
          {c.targetCount > 1 && ` · ${c.targetCount} days`}
        </p>
      </div>
      {c.checkedInToday ? (
        <span className="badge bg-mint-100 text-brand-800"><Emoji name="check" decorative /> Done today</span>
      ) : c.completed ? (
        <span className="badge bg-mint-100 text-brand-800"><Emoji name="check" decorative /> Completed</span>
      ) : (
        <button type="button" className="btn-accent shrink-0" onClick={() => onCheckin(c)}>
          <Emoji name="check" decorative /> Check in
        </button>
      )}
    </li>
  );
}
