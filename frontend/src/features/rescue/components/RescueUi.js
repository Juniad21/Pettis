// Parts shared by blood, rescue and foster pages.
// Feature: Volunteers, Rescue and Foster.
'use client';

// Small building blocks for the blood donor, volunteer, rescue and foster pages.
// ErrorBanner, EmptyState, FieldError, Notice and Pager come from components/ui/CareUi.

import { useState } from 'react';
import { getLocation } from '@/features/rescue/utils/rescueFormat';
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import Emoji from '@/components/ui/Emoji';
import BaseModal from '@/components/ui/Modal';
import { EmptyState, Notice } from '@/components/ui/CareUi';

export { default as Tabs } from '@/components/ui/Tabs';

/** A dialog that is open for as long as it is on the page. */
export function Modal(props) {
  return <BaseModal open {...props} />;
}

/** "Use my location" button; calls onLocated({lat, lng}) or shows the problem under itself. */
export function LocationButton({ onLocated, label = 'Use my location', located }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  async function locate() {
    setBusy(true);
    setError('');
    try {
      onLocated(await getLocation());
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div>
      <button type="button" className="btn-outline min-h-[48px]" onClick={locate} disabled={busy}>
        <Emoji name={located ? 'check' : 'pin'} size={18} decorative />
        {busy ? 'Finding you' : located ? 'Location set' : label}
      </button>
      {error && <p className="field-error">{error}</p>}
    </div>
  );
}

export function Chip({ meta, value }) {
  const m = meta[value] || { label: value, chip: 'bg-slate-100 text-slate-700' };
  return <span className={`badge ${m.chip}`}>{m.label}</span>;
}

export function Timeline({ updates }) {
  if (!updates || updates.length === 0) {
    return <p className="text-base text-slate-600">No updates yet.</p>;
  }
  return (
    <ol className="space-y-4 border-l-2 border-brand-200 pl-5">
      {updates.map((u) => (
        <li key={u.id} className="relative">
          <span className="absolute -left-[27px] top-1.5 h-3 w-3 rounded-full bg-brand-600 ring-4 ring-white" aria-hidden="true" />
          <p className="text-base text-slate-800">{u.text}</p>
          <p className="text-sm text-slate-600">
            {u.authorName}, <DateTimeBadge value={u.createdAt} variant="text" />
            {u.statusAfter ? ` (${u.statusAfter.replace('_', ' ').toLowerCase()})` : ''}
          </p>
        </li>
      ))}
    </ol>
  );
}

export function SuccessBanner({ message }) {
  if (!message) return null;
  return (
    <div role="status">
      <Notice icon="check" tone="green">
        {message}
      </Notice>
    </div>
  );
}

/** Shown to accounts that cannot use a volunteer-only page. */
export function VolunteersOnly() {
  return (
    <EmptyState emoji="raised-hand" title="For volunteer accounts" action={{ label: 'Go to rescue and foster', href: '/rescue', icon: 'ambulance' }}>
      This page is for animal-welfare volunteers. Pet owners can report strays and follow rescues under Rescue and Foster.
    </EmptyState>
  );
}
