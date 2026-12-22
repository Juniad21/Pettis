// Small parts shared by the two photo match pages.
// Feature: Lost and Found.
import SafeImage from '@/components/ui/SafeImage';

const LABELS = {
  HIGH: { text: 'High match', ring: 'text-brand-600', words: 'text-brand-700' },
  MEDIUM: { text: 'Medium match', ring: 'text-sun-500', words: 'text-sun-700' },
  LOW: { text: 'Low match', ring: 'text-slate-400', words: 'text-slate-600' },
};

/** A circle that fills up with the score (0 to 100), with the label under it. */
export function ScoreRing({ score, label }) {
  const style = LABELS[label] || LABELS.LOW;
  return (
    <div className="flex shrink-0 flex-col items-center gap-1">
      <div className="relative h-20 w-20">
        <svg viewBox="0 0 36 36" className="h-full w-full -rotate-90" aria-hidden="true">
          <circle cx="18" cy="18" r="16" fill="none" strokeWidth="4" stroke="currentColor" className="text-slate-400 opacity-25" />
          <circle
            cx="18"
            cy="18"
            r="16"
            fill="none"
            strokeWidth="4"
            strokeLinecap="round"
            stroke="currentColor"
            pathLength="100"
            strokeDasharray={`${score} 100`}
            className={style.ring}
          />
        </svg>
        <span className="absolute inset-0 flex items-center justify-center text-lg font-extrabold text-slate-800">{score}%</span>
      </div>
      <span className={`text-sm font-bold ${style.words}`}>{style.text}</span>
    </div>
  );
}

/** Two photos next to each other, each with a caption. */
export function PhotoPair({ left, right }) {
  return (
    <div className="grid grid-cols-2 gap-3">
      {[left, right].map((photo) => (
        <figure key={photo.caption}>
          <SafeImage src={photo.src} alt={photo.caption} className="aspect-square w-full rounded-2xl" />
          <figcaption className="mt-1 text-center text-sm font-semibold text-slate-700">{photo.caption}</figcaption>
        </figure>
      ))}
    </div>
  );
}

export function ReasonChips({ reasons }) {
  return (
    <ul className="flex flex-wrap gap-1.5" aria-label="Why it looks similar">
      {reasons.map((reason) => (
        <li key={reason} className="badge bg-mint-100 text-brand-800">
          {reason}
        </li>
      ))}
    </ul>
  );
}

export function MatchNotice() {
  return (
    <p className="rounded-2xl border border-info-200 bg-info-50 px-4 py-3 text-sm font-semibold text-info-700">
      This is a possible match, not proof. The owner will check it. Your contact details stay private.
    </p>
  );
}
