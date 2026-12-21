// Short health summary of a pet.
// Feature: Health Records.
'use client';

import {
  RECORD_TYPES,
  SEVERITY_META,
  TYPE_META,
  daysFromToday,
  followUpLabel,
  severityLabel } from '@/features/healthrecords/utils/healthFormat';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import DateTimeBadge from '@/components/ui/DateTimeBadge';

/**
 * Top-of-page summary: allergies as red chips, last vet visit, next follow-up and counts per type.
 * `allPets` adds the pet name to each allergy chip.
 */
export default function HealthSummaryCard({ summary, loading, allPets, petName }) {
  const nextDays = summary?.nextFollowUp ? daysFromToday(summary.nextFollowUp) : null;

  return (
    <section className="card p-5" aria-labelledby="health-summary-title">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <div>
          <h2 id="health-summary-title" className="text-lg font-extrabold text-brand-900">
            Health Summary
          </h2>
          <p className="text-sm text-slate-600">
            {allPets ? 'All your pets at a glance.' : `${petName || 'This pet'} at a glance.`}
          </p>
        </div>
        {summary && (
          <span className="text-sm font-semibold text-slate-600">
            {summary.totalRecords} {summary.totalRecords === 1 ? 'record' : 'records'}
          </span>
        )}
      </div>

      {loading && !summary ? (
        <Spinner />
      ) : !summary ? null : (
        <div className="mt-4 grid gap-4 lg:grid-cols-[1fr_auto]">
          <div>
            <h3 className="text-xs font-bold uppercase tracking-wide text-slate-600">Known allergies</h3>
            {summary.allergies.length === 0 ? (
              <p className="mt-2 text-sm text-slate-600">No allergies recorded.</p>
            ) : (
              <ul className="mt-2 flex flex-wrap gap-2">
                {summary.allergies.map((a) => (
                  <li
                    key={a.id}
                    className={`inline-flex max-w-full items-center gap-1.5 rounded-full px-3 py-1 text-xs font-semibold ${
                      SEVERITY_META[a.severity]?.chip || 'bg-danger-50 text-danger-700 ring-1 ring-danger-100'
                    }`}
                  >
                    <span aria-hidden><Emoji name="warning" decorative /></span>
                    <span className="truncate">
                      {a.title}
                      {allPets && <span className="font-normal opacity-80"> ({a.petName})</span>}
                    </span>
                    <span className="shrink-0 font-bold uppercase tracking-wide opacity-90">
                      · {severityLabel(a.severity)}
                    </span>
                  </li>
                ))}
              </ul>
            )}

            <dl className="mt-4 grid grid-cols-2 gap-2 sm:grid-cols-4">
              {RECORD_TYPES.map((t) => (
                <div key={t} className="rounded-lg bg-slate-50 p-2">
                  <dt className="truncate text-xs font-bold uppercase tracking-wide text-slate-600">
                    <span aria-hidden><Emoji name={TYPE_META[t].icon} decorative /> </span>
                    {TYPE_META[t].tab}
                  </dt>
                  <dd className="text-lg font-extrabold text-slate-800">{summary.countsByType?.[t] ?? 0}</dd>
                </div>
              ))}
            </dl>
          </div>

          <div className="grid gap-2 sm:grid-cols-2 lg:w-[300px] lg:grid-cols-1">
            <div className="rounded-xl border border-slate-100 bg-white p-3">
              <p className="text-xs font-bold uppercase tracking-wide text-slate-600">Last vet visit</p>
              <p className="mt-0.5 text-base font-extrabold text-slate-800">
                {summary.lastVetVisit ? <DateTimeBadge value={summary.lastVetVisit} variant="text" dateOnly /> : 'None recorded'}
              </p>
            </div>
            <div className="rounded-2xl bg-gradient-to-br from-brand-700 to-brand-900 p-3 text-white">
              <p className="text-sm font-bold text-brand-100">Next visit to the vet</p>
              <p className="mt-0.5 text-base font-extrabold">
                {summary.nextFollowUp ? <DateTimeBadge value={summary.nextFollowUp} variant="text" dateOnly /> : 'Nothing scheduled'}
              </p>
              {nextDays !== null && <p className="text-sm text-brand-100">{followUpLabel(nextDays)}</p>}
            </div>
          </div>
        </div>
      )}
    </section>
  );
}
