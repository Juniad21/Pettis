// Reports that could be the same pet.
// Feature: Lost and Found.
'use client';

import Link from 'next/link';
import PetAvatar from '@/components/ui/PetAvatar';
import Spinner from '@/components/ui/Spinner';
import { TYPE_BADGES, eventLabel, formatDistance, reportTitle } from '@/features/lostfound/utils/lostFoundFormat';
import Emoji from '@/components/ui/Emoji';

function scoreColor(score) {
  if (score >= 70) return 'bg-brand-600';
  if (score >= 50) return 'bg-sun-600';
  return 'bg-slate-400';
}

/**
 * "Possible matches" for a report: score bar (0-100) and the reasons behind it.
 * `selected` / `onToggle` drive the Compare checkboxes; `canSelectMore` caps the selection.
 */
export default function MatchList({ matches, loading, error, selected = [], onToggle, canSelectMore = true, type }) {
  const opposite = type === 'MISSING' ? 'found' : 'missing';

  return (
    <section className="card p-5">
      <h2 className="text-lg font-extrabold text-brand-900">Possible matches</h2>
      <p className="mb-4 text-sm text-slate-600">
        Open {opposite} reports of the same species, scored on color, breed, size, gender, dates, distance and shared
        details. Always check photos and details yourself.
      </p>

      {loading ? (
        <Spinner />
      ) : error ? (
        <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>
      ) : !matches || matches.length === 0 ? (
        <div className="flex flex-col items-center gap-2 rounded-xl border-2 border-dashed border-brand-100 px-4 py-8 text-center">
          <span className="text-4xl"><Emoji name="search-right" decorative /></span>
          <p className="text-sm font-bold text-slate-700">No likely matches yet</p>
          <p className="max-w-sm text-sm text-slate-600">
            We check again every time you open this page. New {opposite} reports may appear soon.
          </p>
        </div>
      ) : (
        <ul className="space-y-3">
          {matches.map((m) => {
            const r = m.report;
            const badge = TYPE_BADGES[r.type];
            const isSelected = selected.includes(r.id);
            return (
              <li key={r.id} className="rounded-xl border border-slate-100 p-3 transition hover:border-brand-200">
                <div className="flex items-start gap-3">
                  <Link href={`/lost-found/${r.id}`} className="shrink-0">
                    <PetAvatar photoUrl={r.photoUrl} species={r.species} name={reportTitle(r)} size="h-14 w-14 !ring-2" />
                  </Link>
                  <div className="min-w-0 flex-1">
                    <div className="flex flex-wrap items-center gap-2">
                      {badge && <span className={`badge ${badge.className}`}>{badge.label}</span>}
                      <Link href={`/lost-found/${r.id}`} className="truncate text-sm font-extrabold text-slate-900 hover:underline">
                        {reportTitle(r)}
                      </Link>
                    </div>
                    <p className="truncate text-sm text-slate-600">
                      {r.locationText} · {eventLabel(r)}
                      {r.distanceKm !== null && r.distanceKm !== undefined ? ` · ${formatDistance(r.distanceKm)}` : ''}
                    </p>
                    <div className="mt-2 flex items-center gap-2">
                      <div
                        className="h-2 flex-1 overflow-hidden rounded-full bg-slate-100"
                        role="progressbar"
                        aria-valuemin={0}
                        aria-valuemax={100}
                        aria-valuenow={m.score}
                        aria-label={`Match score ${m.score} out of 100`}
                      >
                        <div className={`h-full rounded-full ${scoreColor(m.score)}`} style={{ width: `${m.score}%` }} />
                      </div>
                      <span className="w-10 text-right text-sm font-extrabold text-slate-700">{m.score}%</span>
                    </div>
                    <ul className="mt-2 flex flex-wrap gap-1">
                      {m.reasons.map((reason) => (
                        <li key={reason} className="rounded-full bg-slate-100 px-2 py-0.5 text-xs text-slate-600">
                          {reason}
                        </li>
                      ))}
                    </ul>
                  </div>
                </div>
                {onToggle && (
                  <label
                    className={`mt-2 flex items-center gap-2 text-xs font-semibold ${
                      !canSelectMore && !isSelected ? 'cursor-not-allowed text-slate-600' : 'cursor-pointer text-slate-700'
                    }`}
                  >
                    <input
                      type="checkbox"
                      className="h-4 w-4 rounded border-slate-300 accent-brand-700"
                      checked={isSelected}
                      disabled={!canSelectMore && !isSelected}
                      onChange={() => onToggle(r.id)}
                    />
                    Compare with this report
                  </label>
                )}
              </li>
            );
          })}
        </ul>
      )}
    </section>
  );
}
