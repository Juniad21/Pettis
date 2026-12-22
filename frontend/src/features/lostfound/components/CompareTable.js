// Puts reports side by side.
// Feature: Lost and Found.
'use client';

import Link from 'next/link';
import PetAvatar from '@/components/ui/PetAvatar';
import {
  FLAG_STYLES,
  RESOLVED_BADGE,
  TYPE_BADGES,
  genderLabel,
  reportTitle,
  sizeLabel,
} from '@/features/lostfound/utils/lostFoundFormat';
import DateTimeBadge from '@/components/ui/DateTimeBadge';

/** Turns the raw compare value into display text for its field. */
function display(field, value) {
  if (value === null || value === undefined || value === '') return 'Not given';
  switch (field) {
    case 'type':
      return TYPE_BADGES[value]?.label || value;
    case 'sizeLabel':
      return sizeLabel(value);
    case 'gender':
      return genderLabel(value);
    case 'eventDate':
      return <DateTimeBadge value={value} dateOnly />;
    case 'approxAgeYears':
      return Number(value) === 1 ? '1 year' : `${value} years`;
    default:
      return value;
  }
}

/** 2-3 reports side by side. Matching rows are green, differing rows amber, unknown rows plain. */
export default function CompareTable({ data }) {
  const { reports, fields } = data;

  return (
    <div className="card overflow-hidden">
      <div className="overflow-x-auto">
        <table className="w-full min-w-[520px] border-collapse text-left text-sm">
          <thead>
            <tr className="border-b border-slate-100">
              <th scope="col" className="w-32 p-3 text-xs font-bold uppercase tracking-wide text-slate-600">
                Field
              </th>
              {reports.map((r) => {
                const badge = TYPE_BADGES[r.type];
                return (
                  <th key={r.id} scope="col" className="p-3 align-top">
                    <Link href={`/lost-found/${r.id}`} className="flex flex-col items-start gap-2 hover:underline">
                      <PetAvatar photoUrl={r.photoUrl} species={r.species} name={reportTitle(r)} size="h-16 w-16 !ring-2" />
                      <span className="flex flex-wrap gap-1">
                        {badge && <span className={`badge ${badge.className}`}>{badge.label}</span>}
                        {r.status === 'RESOLVED' && <span className={`badge ${RESOLVED_BADGE.className}`}>Resolved</span>}
                      </span>
                      <span className="text-sm font-extrabold text-slate-900">{reportTitle(r)}</span>
                    </Link>
                  </th>
                );
              })}
              <th scope="col" className="w-24 p-3 text-xs font-bold uppercase tracking-wide text-slate-600">
                Result
              </th>
            </tr>
          </thead>
          <tbody>
            {fields.map((f) => {
              const style = FLAG_STYLES[f.flag] || FLAG_STYLES.UNKNOWN;
              return (
                <tr key={f.field} className={`border-b border-slate-100 ${style.className}`}>
                  <th scope="row" className="p-3 text-sm font-bold text-slate-600">
                    {f.label}
                  </th>
                  {f.values.map((v, i) => (
                    <td key={reports[i]?.id ?? i} className="break-words p-3 align-top text-slate-800">
                      {display(f.field, v)}
                    </td>
                  ))}
                  <td className="p-3">
                    <span className="flex items-center gap-1.5 text-sm font-semibold">
                      <span className={`h-2 w-2 rounded-full ${style.dot}`} aria-hidden />
                      {style.label}
                    </span>
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
      <p className="border-t border-slate-100 p-3 text-sm text-slate-600">
        Green: the values match. Amber: they differ. Plain: at least one report did not say. Dates match within 7 days;
        locations match within 5 km when both have coordinates.
      </p>
    </div>
  );
}
