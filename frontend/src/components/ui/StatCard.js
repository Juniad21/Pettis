'use client';

import { useEffect, useState } from 'react';
import Emoji from '@/components/ui/Emoji';

/** Counts up to a number once, quickly. Skipped when the reader prefers less motion. */
function useCountUp(target) {
  const [shown, setShown] = useState(target);
  useEffect(() => {
    if (typeof target !== 'number' || target <= 0 || window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
      setShown(target);
      return undefined;
    }
    const start = performance.now();
    let frame;
    const step = (now) => {
      const part = Math.min(1, (now - start) / 700);
      setShown(Math.round(target * (1 - (1 - part) ** 3)));
      if (part < 1) frame = requestAnimationFrame(step);
    };
    frame = requestAnimationFrame(step);
    return () => cancelAnimationFrame(frame);
  }, [target]);
  return shown;
}

const TONES = { green: 'bg-mint-100', orange: 'bg-accent-100', red: 'bg-danger-100', blue: 'bg-info-100', amber: 'bg-sun-100' };

/** One number of the stats strip. icon is an Emoji name. */
export default function StatCard({ icon, label, value, badge, tone = 'green' }) {
  const shown = useCountUp(value);
  return (
    <div className="card flex items-center gap-4 p-4">
      <span className={`flex h-12 w-12 shrink-0 items-center justify-center rounded-2xl ${TONES[tone] || TONES.green}`}>
        <Emoji name={icon} size={26} decorative />
      </span>
      <div className="min-w-0">
        <p className="text-sm font-medium text-slate-600">{label}</p>
        <p className="flex items-center gap-2 text-2xl font-extrabold text-brand-900">
          <span aria-label={String(value)}>{shown}</span>
          {badge ? <span className="badge bg-accent-600 text-white">{badge}</span> : null}
        </p>
      </div>
    </div>
  );
}
