// One vaccine with its next date.
// Feature: Vaccinations and reminders.
'use client';

import Link from 'next/link';
import { DUE_CHIPS, dueInLabel } from '@/features/vaccinations/utils/vaccineFormat';
import PetAvatar from '@/components/ui/PetAvatar';
import Emoji from '@/components/ui/Emoji';
import { mediaUrl } from '@/lib/media';
import DateTimeBadge from '@/components/ui/DateTimeBadge';

/** One row of the "Vaccination History" list (Figma 1.1). */
export default function VaccinationCard({ record }) {
  const chip = DUE_CHIPS[record.dueStatus];

  return (
    <article className="rounded-2xl border border-slate-200 bg-white p-4 transition hover:border-brand-300 hover:shadow-card">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="flex min-w-0 items-center gap-3">
          <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-mint-100 text-lg"><Emoji name="syringe" decorative /></span>
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-2">
              <h3 className="truncate text-base font-extrabold text-brand-900">{record.vaccineName}</h3>
              <span className="badge bg-brand-700 text-white">Completed</span>
            </div>
            <p className="mt-0.5 flex items-center gap-1.5 text-sm text-slate-600">
              <PetAvatar photoUrl={record.petPhotoUrl} name={record.petName} size="h-5 w-5 !ring-0 !text-xs" />
              {record.petName}
            </p>
          </div>
        </div>
        <Link href={`/vaccinations/${record.id}/edit`} className="btn-outline">
          Edit
        </Link>
      </div>

      <dl className="mt-3 grid grid-cols-2 gap-2 text-sm">
        <div className="rounded-xl bg-slate-50 p-3">
          <dt className="text-xs font-bold text-slate-600">Given on</dt>
          <dd className="mt-1"><DateTimeBadge value={record.vaccinatedOn} dateOnly /></dd>
        </div>
        <div className="rounded-xl bg-mint-50 p-3">
          <dt className="text-xs font-bold text-slate-600">Next dose</dt>
          <dd className="mt-1"><DateTimeBadge value={record.nextDueOn} dateOnly /></dd>
        </div>
      </dl>

      <div className="mt-3 flex flex-wrap items-center gap-2 text-sm">
        {chip && (
          <span className={`badge ${chip.className}`} title={dueInLabel(record.daysUntilDue)}>
            {chip.label}
          </span>
        )}
        {record.nextDueOn && <span className="text-slate-600">{dueInLabel(record.daysUntilDue)}</span>}
        {record.reminderEnabled && (
          <span
            className="flex items-center gap-1 text-brand-700"
            title={`Email reminder ${record.reminderDaysBefore} day(s) before`}
          >
            <span aria-hidden><Emoji name="bell" decorative /></span>
            <span className="font-semibold">
              {record.reminderSent ? 'Reminder sent' : `Email ${record.reminderDaysBefore} days before`}
            </span>
          </span>
        )}
        {record.certificateUrl && (
          <a
            href={mediaUrl(record.certificateUrl)}
            target="_blank"
            rel="noreferrer"
            className="text-btn ml-auto"
          >
            View certificate
          </a>
        )}
      </div>
    </article>
  );
}
