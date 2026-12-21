// A circle that empties while the next dose comes closer.
// Feature: Vaccinations and reminders.
'use client';

import { useEffect, useState } from 'react';

const RADIUS = 42;
const LENGTH = 2 * Math.PI * RADIUS;
const FULL_AT = 30; // days: with a month or more to go the circle is full

/** The number is real text, the circle is only decoration. It draws itself once when the card appears. */
export default function CountdownRing({ days }) {
  const left = Math.max(days, 0);
  const part = Math.min(left / FULL_AT, 1);
  const [shown, setShown] = useState(0);

  useEffect(() => {
    const frame = requestAnimationFrame(() => setShown(part));
    return () => cancelAnimationFrame(frame);
  }, [part]);

  return (
    <div className="relative h-28 w-28 shrink-0">
      <svg viewBox="0 0 100 100" aria-hidden="true" className="h-full w-full -rotate-90">
        <circle cx="50" cy="50" r={RADIUS} fill="none" stroke="#ffffff" strokeOpacity="0.2" strokeWidth="9" />
        <circle
          cx="50"
          cy="50"
          r={RADIUS}
          fill="none"
          stroke={left <= 3 ? '#fbcf6a' : '#8fcca7'}
          strokeWidth="9"
          strokeLinecap="round"
          strokeDasharray={LENGTH}
          strokeDashoffset={LENGTH * (1 - shown)}
          style={{ transition: 'stroke-dashoffset 900ms ease-out' }}
        />
      </svg>
      <p className="absolute inset-0 flex flex-col items-center justify-center text-white">
        <span className="text-4xl font-extrabold leading-none">{left}</span>
        <span className="text-sm font-semibold">{left === 1 ? 'day left' : 'days left'}</span>
      </p>
    </div>
  );
}
