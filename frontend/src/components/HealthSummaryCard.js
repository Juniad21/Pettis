'use client';

import {
  RECORD_TYPES,
  SEVERITY_META,
  TYPE_META,
  daysFromToday,
  followUpLabel,
  formatDate,
  severityLabel,
} from '@/lib/healthFormat';
import Spinner from '@/components/Spinner';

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
          <h2 id="health-summary-title" className="text-lg font-extrabold text-slate-900">
            Health Summary
          </h2>
          <p className="text-xs text-slate-500">
            {allPets ? 'All your pets at a glance.' : `${petName || 'This pet'} at a glance.`}
          </p>
        </div>
        {summary && (
          <span className="text-xs font-semibold text-slate-500">
            {summary.totalRecords} {summary.totalRecords === 1 ? 'record' : 'records'}
          </span>
        )}
      </div>

      {loading && !summary ? (
        <Spinner />
      ) : !summary ? null : (
        <div className="mt-4 grid gap-4 lg:grid-cols-[1fr_auto]">
          <div>
            <h3 className="text-[10px] font-bold uppercase tracking-wide text-slate-400">Known allergies</h3>
            {summary.allergies.length === 0 ? (
              <p className="mt-2 text-sm text-slate-500">No allergies recorded.</p>
            ) : (
              <ul className="mt-2 flex flex-wrap gap-2">
                {summary.allergies.map((a) => (
                  <li
                    key={a.id}
                    className={`inline-flex max-w-full items-center gap-1.5 rounded-full px-3 py-1 text-xs font-semibold ${
                      SEVERITY_META[a.severity]?.chip || 'bg-red-50 text-red-700 ring-1 ring-red-100'
                    }`}
                  >
                    <span aria-hidden>⚠️</span>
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
                  <dt className="truncate text-[10px] font-bold uppercase tracking-wide text-slate-400">
                    <span aria-hidden>{TYPE_META[t].icon} </span>
                    {TYPE_META[t].tab}
                  </dt>
                  <dd className="text-lg font-extrabold text-slate-800">{summary.countsByType?.[t] ?? 0}</dd>
                </div>
              ))}
            </dl>
          </div>

          <div className="grid gap-2 sm:grid-cols-2 lg:w-[300px] lg:grid-cols-1">
            <div className="rounded-xl border border-slate-100 bg-white p-3">
              <p className="text-[10px] font-bold uppercase tracking-wide text-slate-400">Last vet visit</p>
              <p className="mt-0.5 text-base font-extrabold text-slate-800">
                {summary.lastVetVisit ? formatDate(summary.lastVetVisit) : 'None recorded'}
              </p>
            </div>
            <div className="rounded-2xl bg-gradient-to-br from-brand-700 to-brand-900 p-3 text-white">
              <p className="text-[10px] font-bold tracking-[0.2em] text-brand-200">NEXT FOLLOW-UP</p>
              <p className="mt-0.5 text-base font-extrabold">
                {summary.nextFollowUp ? formatDate(summary.nextFollowUp) : 'Nothing scheduled'}
              </p>
              {nextDays !== null && <p className="text-[11px] text-brand-100">{followUpLabel(nextDays)}</p>}
            </div>
          </div>
        </div>
      )}
    </section>
  );
}
