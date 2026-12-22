'use client';

import Emoji from '@/components/ui/Emoji';

const WORDS = ['', 'Poor', 'Fair', 'Good', 'Very good', 'Excellent'];

/** Choose 1 to 5 stars. The chosen rating is also written in words, so it does not depend on colour. */
export default function StarPicker({ value, onChange, label = 'Your rating', error }) {
  return (
    <div>
      <span className="label">{label}</span>
      <div className="flex flex-wrap items-center gap-1" role="radiogroup" aria-label={label}>
        {[1, 2, 3, 4, 5].map((n) => (
          <button
            key={n}
            type="button"
            role="radio"
            aria-checked={value === n}
            aria-label={`${n} star${n > 1 ? 's' : ''}, ${WORDS[n]}`}
            onClick={() => onChange(n)}
            className="flex h-12 w-12 items-center justify-center rounded-xl transition hover:scale-110 hover:bg-sun-50"
          >
            <Emoji name="star" size={32} className={n <= value ? '' : 'opacity-25 grayscale'} decorative />
          </button>
        ))}
        <span className="ml-2 text-sm font-bold text-slate-700" aria-live="polite">
          {value ? WORDS[value] : 'Tap a star'}
        </span>
      </div>
      {error && <p className="field-error">{error}</p>}
    </div>
  );
}
