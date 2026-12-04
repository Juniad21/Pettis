'use client';

import Link from 'next/link';
import { DUE_CHIPS, dueInLabel, formatDate } from '@/lib/vaccineFormat';
import PetAvatar from '@/components/PetAvatar';

/** One row of the "Vaccination History" list (Figma 1.1). */
export default function VaccinationCard({ record }) {
  const chip = DUE_CHIPS[record.dueStatus];

  return (
    <article className="rounded-xl border border-slate-100 bg-white p-4 transition hover:border-brand-200">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="flex min-w-0 items-center gap-3">
          <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-brand-50 text-lg">💉</span>
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-2">
              <h3 className="truncate text-base font-extrabold text-slate-900">{record.vaccineName}</h3>
              <span className="badge bg-brand-700 text-white">Completed</span>
            </div>
            <p className="mt-0.5 flex items-center gap-1.5 text-xs text-slate-500">
              <PetAvatar photoUrl={record.petPhotoUrl} name={record.petName} size="h-5 w-5 !ring-0 !text-xs" />
              {record.petName}
            </p>
          </div>
        </div>
        <Link href={`/vaccinations/${record.id}/edit`} className="btn-outline !py-1.5 text-xs">
          Edit
        </Link>
      </div>

      <dl className="mt-3 grid grid-cols-2 gap-2 text-xs">
        <div className="rounded-lg bg-slate-50 p-2">
          <dt className="text-[10px] font-bold uppercase tracking-wide text-slate-400">Administered</dt>
          <dd className="font-bold text-slate-700">{formatDate(record.vaccinatedOn)}</dd>
        </div>
        <div className="rounded-lg bg-slate-50 p-2">
          <dt className="text-[10px] font-bold uppercase tracking-wide text-slate-400">Next due</dt>
          <dd className="font-bold text-slate-700">{record.nextDueOn ? formatDate(record.nextDueOn) : 'Not set'}</dd>
        </div>
      </dl>

      <div className="mt-3 flex flex-wrap items-center gap-2 text-xs">
        {chip && (
          <span className={`badge ${chip.className}`} title={dueInLabel(record.daysUntilDue)}>
            {chip.label}
          </span>
        )}
        {record.nextDueOn && <span className="text-slate-500">{dueInLabel(record.daysUntilDue)}</span>}
        {record.reminderEnabled && (
          <span
            className="flex items-center gap-1 text-brand-700"
            title={`Email reminder ${record.reminderDaysBefore} day(s) before`}
          >
            <span aria-hidden>🔔</span>
            <span className="font-semibold">
              {record.reminderSent ? 'Reminder sent' : `${record.reminderDaysBefore}d before`}
            </span>
          </span>
        )}
        {record.certificateUrl && (
          <a
            href={record.certificateUrl}
            target="_blank"
            rel="noreferrer"
            className="ml-auto font-semibold text-brand-700 hover:underline"
          >
            View certificate
          </a>
        )}
      </div>
    </article>
  );
}
