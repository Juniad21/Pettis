'use client';

import Link from 'next/link';
import { dueInLabel, formatDate } from '@/lib/vaccineFormat';

/** Left-column "Upcoming Reminders" card with the highlighted NEXT UP tile (Figma 1.1). */
export default function UpcomingReminderCard({ upcoming }) {
  const [next, ...rest] = upcoming;

  return (
    <section className="card p-5">
      <h2 className="text-lg font-extrabold text-slate-900">Upcoming Reminders</h2>
      <p className="text-xs text-slate-500">A little care, right on time.</p>

      {!next ? (
        <div className="mt-4 flex flex-col items-center gap-2 rounded-xl border-2 border-dashed border-brand-100 px-4 py-8 text-center">
          <span className="text-3xl">🗓️</span>
          <p className="text-sm font-bold text-slate-700">Nothing coming up</p>
          <p className="text-xs text-slate-500">Add a next due date to a record to see it here.</p>
        </div>
      ) : (
        <>
          <div className="mt-4 rounded-2xl bg-gradient-to-br from-brand-700 to-brand-900 p-5 text-white">
            <p className="text-[10px] font-bold tracking-[0.2em] text-brand-200">NEXT UP</p>
            <div className="mt-2 flex items-end gap-4">
              <div className="text-center">
                <p className="text-5xl font-extrabold leading-none">{Math.max(next.daysUntilDue, 0)}</p>
                <p className="mt-1 text-[11px] font-semibold text-brand-100">
                  {next.daysUntilDue === 1 ? 'day left' : 'days left'}
                </p>
              </div>
              <div className="min-w-0 flex-1 pb-1">
                <p className="truncate text-lg font-extrabold">{next.vaccineName}</p>
                <p className="truncate text-xs text-brand-100">
                  {next.petName} • {formatDate(next.nextDueOn)}
                </p>
                <span className="badge mt-2 bg-white/15 text-white">{dueInLabel(next.daysUntilDue)}</span>
              </div>
            </div>
            <div className="mt-3 flex items-center justify-between text-[11px] text-brand-100">
              <span>{next.reminderEnabled ? `🔔 Email ${next.reminderDaysBefore} day(s) before` : '🔕 Email reminder off'}</span>
              <Link href={`/vaccinations/${next.id}/edit`} className="font-semibold text-white hover:underline">
                Open →
              </Link>
            </div>
          </div>

          {rest.length > 0 && (
            <ul className="mt-3 divide-y divide-slate-100">
              {rest.map((r) => (
                <li key={r.id} className="flex items-center justify-between gap-3 py-2 text-xs">
                  <span className="min-w-0">
                    <span className="block truncate font-bold text-slate-800">{r.vaccineName}</span>
                    <span className="block truncate text-slate-500">{r.petName}</span>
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
