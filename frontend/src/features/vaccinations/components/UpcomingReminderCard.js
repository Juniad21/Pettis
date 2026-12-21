// The next vaccines that are due.
// Feature: Vaccinations and reminders.
'use client';

import Link from 'next/link';
import CountdownRing from '@/features/vaccinations/components/CountdownRing';
import { dueInLabel } from '@/features/vaccinations/utils/vaccineFormat';
import Emoji from '@/components/ui/Emoji';
import DateTimeBadge from '@/components/ui/DateTimeBadge';

/** Left-column "Upcoming Reminders" card with the highlighted NEXT UP tile (Figma 1.1). */
export default function UpcomingReminderCard({ upcoming }) {
  const [next, ...rest] = upcoming;

  return (
    <section className="card p-5">
      <h2 className="text-lg font-extrabold text-brand-900">Upcoming Reminders</h2>
      <p className="text-sm text-slate-600">A little care, right on time.</p>

      {!next ? (
        <div className="mt-4 flex flex-col items-center gap-2 rounded-xl border-2 border-dashed border-brand-100 px-4 py-8 text-center">
          <span className="text-3xl"><Emoji name="calendar-pad" decorative /></span>
          <p className="text-sm font-bold text-slate-700">Nothing coming up</p>
          <p className="text-sm text-slate-600">Add a next due date to a record to see it here.</p>
        </div>
      ) : (
        <>
          <div className="mt-4 rounded-2xl bg-gradient-to-br from-brand-700 to-brand-900 p-5 text-white">
            <p className="text-sm font-bold text-brand-100">Next vaccine</p>
            <div className="mt-2 flex items-center gap-4">
              <CountdownRing days={next.daysUntilDue} />
              <div className="min-w-0 flex-1 pb-1">
                <p className="truncate text-lg font-extrabold">{next.vaccineName}</p>
                <p className="truncate text-sm text-brand-100">
                  {next.petName} • <DateTimeBadge value={next.nextDueOn} variant="text" dateOnly />
                </p>
                <span className="badge mt-2 bg-white/15 text-white">{dueInLabel(next.daysUntilDue)}</span>
              </div>
            </div>
            <div className="mt-3 flex items-center justify-between text-sm text-brand-100">
              <span>{next.reminderEnabled ? <><Emoji name="bell" decorative /> {`Email ${next.reminderDaysBefore} day(s) before`}</> : <><Emoji name="bell-off" decorative /> Email reminder off</>}</span>
              <Link href={`/vaccinations/${next.id}/edit`} className="text-btn !text-white">
                Open →
              </Link>
            </div>
          </div>

          {rest.length > 0 && (
            <ul className="mt-3 divide-y divide-slate-100">
              {rest.map((r) => (
                <li key={r.id} className="flex items-center justify-between gap-3 py-2 text-sm">
                  <span className="min-w-0">
                    <span className="block truncate font-bold text-slate-800">{r.vaccineName}</span>
                    <span className="block truncate text-slate-600">{r.petName}</span>
                  </span>
                  <span className="shrink-0 font-semibold text-brand-700">{dueInLabel(r.daysUntilDue)}</span>
                </li>
              ))}
            </ul>
          )}
        </>
      )}
    </section>
  );
}
