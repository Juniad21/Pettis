'use client';

import Link from 'next/link';
import PetAvatar from '@/components/PetAvatar';
import {
  TYPE_BADGES,
  eventLabel,
  formatDistance,
  reportTitle,
  statusBadge,
} from '@/lib/lostFoundFormat';

/** One report on the Lost & Found board. `onToggleCompare` is optional. */
export default function PetReportCard({ report, selected = false, compareDisabled = false, onToggleCompare }) {
  const badge = TYPE_BADGES[report.type];
  const resolved = report.status === 'RESOLVED';
  const status = statusBadge(report);
  const title = reportTitle(report);

  return (
    <article
      className={`card flex flex-col overflow-hidden transition hover:ring-brand-200 ${
        selected ? '!ring-2 !ring-brand-500' : ''
      } ${resolved ? 'opacity-80' : ''}`}
    >
      <Link href={`/lost-found/${report.id}`} className="relative block">
        {report.photoUrl ? (
          // eslint-disable-next-line @next/next/no-img-element
          <img src={report.photoUrl} alt={title} className="aspect-[4/3] w-full bg-slate-100 object-cover" />
        ) : (
          <div className="flex aspect-[4/3] w-full items-center justify-center bg-brand-50">
            <PetAvatar species={report.species} name={title} size="h-20 w-20" />
          </div>
        )}
        <div className="absolute left-2 top-2 flex flex-wrap gap-1">
          {badge && <span className={`badge ${badge.className} shadow-sm`}>{badge.label}</span>}
          {status && <span className={`badge ${status.className} shadow-sm`}>{status.label}</span>}
        </div>
        {report.distanceKm !== null && report.distanceKm !== undefined && (
          <span className="badge absolute bottom-2 right-2 bg-white/95 text-slate-700 shadow-sm">
            {formatDistance(report.distanceKm)}
          </span>
        )}
      </Link>

      <div className="flex flex-1 flex-col gap-1 p-4">
        <Link href={`/lost-found/${report.id}`} className="hover:underline">
          <h3 className="truncate text-base font-extrabold text-slate-900">{title}</h3>
        </Link>
        <p className="truncate text-xs text-slate-500">
          {report.species}
          {report.breed ? ` · ${report.breed}` : ''} · {report.color}
        </p>
        <p className="truncate text-xs text-slate-600" title={report.locationText}>
          <span aria-hidden>📍</span> {report.locationText}
        </p>
        <p className="text-xs text-slate-500">
          <span aria-hidden>📅</span> {eventLabel(report)}
        </p>

        <div className="mt-auto flex items-center justify-between gap-2 pt-3">
          {onToggleCompare ? (
            <label
              className={`flex items-center gap-2 text-xs font-semibold ${
                compareDisabled && !selected ? 'cursor-not-allowed text-slate-400' : 'cursor-pointer text-slate-700'
              }`}
            >
              <input
                type="checkbox"
                className="h-4 w-4 rounded border-slate-300 accent-brand-700"
                checked={selected}
                disabled={compareDisabled && !selected}
                onChange={() => onToggleCompare(report.id)}
              />
              Compare
            </label>
          ) : (
            <span />
          )}
          {report.isMine && <span className="badge bg-brand-50 text-brand-700">Your report</span>}
        </div>
      </div>
    </article>
  );
}

/** Grey placeholder shown while the board loads. */
export function PetReportCardSkeleton() {
  return (
    <div className="card overflow-hidden" aria-hidden>
      <div className="aspect-[4/3] w-full animate-pulse bg-slate-100" />
      <div className="space-y-2 p-4">
        <div className="h-4 w-2/3 animate-pulse rounded bg-slate-100" />
        <div className="h-3 w-1/2 animate-pulse rounded bg-slate-100" />
        <div className="h-3 w-3/4 animate-pulse rounded bg-slate-100" />
      </div>
    </div>
  );
}
