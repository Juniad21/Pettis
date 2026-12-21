// Every dose on one line through time.
// Feature: Vaccinations and reminders.
'use client';

import Link from 'next/link';
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import Emoji from '@/components/ui/Emoji';
import { SlideArrow } from '@/components/ui/SlideDeck';
import Tabs from '@/components/ui/Tabs';
import { CARD_WIDTH, layoutTimeline } from '@/features/vaccinations/utils/timeline';

const ROW = 76; // pixels per lane
const AXIS = 40; // pixels for the month names
const ZOOM = { year: 1.2, season: 3, month: 8 }; // pixels per day
const ZOOM_TABS = [
  { value: 'year', label: 'Years' },
  { value: 'season', label: 'Months' },
  { value: 'month', label: 'Weeks' },
];
const LOOK = {
  given: { icon: 'check', word: 'Given', style: 'border-brand-600 bg-mint-100' },
  next: { icon: 'syringe', word: 'Next dose', style: 'border-info-600 bg-info-50' },
  late: { icon: 'warning', word: 'Late', style: 'border-danger-600 bg-danger-50' },
};
const monthName = (date) =>
  date.toLocaleDateString('en-GB', date.getMonth() === 0 ? { month: 'short', year: 'numeric' } : { month: 'short' });

/** The past is on the left of the "Today" line and the next doses are on the right. Opens with today in the middle. */
export default function VaccineTimeline({ records }) {
  const [zoom, setZoom] = useState('season');
  const box = useRef(null);
  const line = useMemo(() => layoutTimeline(records, ZOOM[zoom]), [records, zoom]);

  const showToday = useCallback(
    (behavior) => box.current?.scrollTo({ left: line.today - box.current.clientWidth / 2, behavior }),
    [line.today]
  );
  useEffect(() => {
    showToday('instant');
  }, [showToday]);

  if (!line.events.length) return null;
  const slide = (way) => box.current.scrollBy({ left: way * box.current.clientWidth * 0.7, behavior: 'smooth' });

  return (
    <section aria-labelledby="timeline-title" className="card p-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 id="timeline-title" className="section-title">
            Vaccine timeline
          </h2>
          <p className="text-sm text-slate-600">Slide left for the past and right for the next doses.</p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <Tabs label="How much time to show" value={zoom} onChange={setZoom} tabs={ZOOM_TABS} />
          <button type="button" className="btn-outline" onClick={() => showToday('smooth')}>
            Today
          </button>
          <SlideArrow back aria-label="Earlier" onClick={() => slide(-1)} />
          <SlideArrow aria-label="Later" onClick={() => slide(1)} />
        </div>
      </div>

      <div ref={box} className="mt-4 overflow-x-auto rounded-2xl bg-mint-50 ring-1 ring-black/5">
        <div className="relative" style={{ width: line.width, height: AXIS + line.lanes * ROW + 12 }}>
          {line.months.map((m) => (
            <div key={m.left} aria-hidden="true" className="absolute inset-y-0 border-l border-slate-200" style={{ left: m.left }}>
              {/* With the years view there is only room for every third month */}
              {(zoom !== 'year' || m.date.getMonth() % 3 === 0) && (
                <span className="block whitespace-nowrap px-1.5 pt-2 text-xs font-bold text-slate-600">{monthName(m.date)}</span>
              )}
            </div>
          ))}

          <div aria-hidden="true" className="absolute inset-y-0 w-0.5 bg-accent-600" style={{ left: line.today }}>
            <span className="absolute bottom-1 left-1 rounded-full bg-accent-600 px-2 py-0.5 text-xs font-bold text-white">Today</span>
          </div>

          <ol>
            {line.events.map(({ key, record, date, state, left, lane }) => {
              const look = LOOK[state];
              return (
                <li key={key} className="absolute" style={{ left, top: AXIS + lane * ROW, width: CARD_WIDTH }}>
                  <Link
                    href={`/vaccinations/${record.id}/edit`}
                    className={`flex h-[66px] items-center gap-2 rounded-r-2xl border-l-4 px-3 shadow-card transition hover:-translate-y-0.5 hover:shadow-lift ${look.style}`}
                  >
                    <Emoji name={look.icon} size={22} decorative />
                    <span className="min-w-0 text-sm">
                      <span className="block truncate font-extrabold text-slate-900">{record.vaccineName}</span>
                      <span className="block truncate text-slate-700">
                        {look.word}, {record.petName}
                      </span>
                      <DateTimeBadge value={toIsoDay(date)} variant="text" dateOnly className="text-xs text-slate-600" />
                    </span>
                  </Link>
                </li>
              );
            })}
          </ol>
        </div>
      </div>
    </section>
  );
}

function toIsoDay(date) {
  const two = (n) => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${two(date.getMonth() + 1)}-${two(date.getDate())}`;
}
