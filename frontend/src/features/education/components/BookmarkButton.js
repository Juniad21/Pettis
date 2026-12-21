// Button to save a guide.
// Feature: Education Hub.
'use client';

import Emoji from '@/components/ui/Emoji';

/** Star toggle for saving a guide. compact: icon only (cards); otherwise icon and text. */
export default function BookmarkButton({ saved, busy, onToggle, compact = false }) {
  const label = saved ? 'Remove from saved' : 'Save guide';
  return (
    <button
      type="button"
      onClick={onToggle}
      disabled={busy}
      aria-pressed={saved}
      aria-label={label}
      title={label}
      className={
        compact
          ? `flex h-11 w-11 shrink-0 items-center justify-center rounded-full text-xl transition hover:bg-sun-50 disabled:opacity-50 ${
              saved ? 'text-sun-600' : 'text-slate-300'
            }`
          : `btn-outline ${saved ? '!border-sun-200 !bg-sun-50 !text-sun-600' : ''}`
      }
    >
      <span aria-hidden="true"><Emoji name={saved ? 'star' : 'star'} decorative /></span>
      {!compact && <span>{saved ? 'Saved' : 'Save'}</span>}
    </button>
  );
}
