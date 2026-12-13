'use client';

import { CATEGORY_OPTIONS, MIN_RATING_OPTIONS, SORT_OPTIONS } from '@/lib/nearbyFormat';

/**
 * Search controls. filters: {q, category, radiusKm, openNow, minRating, sort}; onChange(patch).
 * ratingsUnavailable: the results come from OpenStreetMap, which has no ratings, so the server skips minRating.
 * Every input has a label.
 */
export default function NearbyFilters({
  filters,
  onChange,
  maxRadiusKm = 30,
  locating,
  onUseLocation,
  locationNote,
  ratingsUnavailable = false,
}) {
  return (
    <section className="card space-y-4 p-4" aria-label="Search filters">
      <div className="flex flex-wrap items-center gap-2">
        <button type="button" onClick={onUseLocation} disabled={locating} className="btn-primary !py-2">
          <span aria-hidden>📍</span>
          {locating ? 'Finding you…' : 'Use my location'}
        </button>
        {locationNote && <p className="min-w-0 flex-1 text-xs text-slate-500">{locationNote}</p>}
      </div>

      <div>
        <label htmlFor="nearby-q" className="label">
          Search by name or area
        </label>
        <input
          id="nearby-q"
          type="search"
          className="input"
          placeholder="e.g. emergency vet"
          maxLength={100}
          value={filters.q}
          onChange={(e) => onChange({ q: e.target.value })}
        />
      </div>

      <fieldset>
        <legend className="label">Category</legend>
        <div className="flex flex-wrap gap-1.5">
          {CATEGORY_OPTIONS.map((c) => {
            const active = filters.category === c.value;
            return (
              <button
                key={c.value || 'all'}
                type="button"
                aria-pressed={active}
                onClick={() => onChange({ category: c.value })}
                className={`rounded-full border px-3 py-1 text-xs font-semibold transition ${
                  active
                    ? 'border-brand-700 bg-brand-700 text-white'
                    : 'border-slate-200 bg-white text-slate-600 hover:bg-slate-50'
                }`}
              >
                {c.label}
              </button>
            );
          })}
        </div>
      </fieldset>

      <div>
        <label htmlFor="nearby-radius" className="label">
          Radius: <span className="text-slate-800">{filters.radiusKm} km</span>
        </label>
        <input
          id="nearby-radius"
          type="range"
          min={1}
          max={maxRadiusKm}
          step={1}
          value={filters.radiusKm}
          onChange={(e) => onChange({ radiusKm: Number(e.target.value) })}
          className="w-full accent-brand-700"
        />
      </div>

      <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
        <div className="flex items-end">
          <label htmlFor="nearby-open" className="flex cursor-pointer items-center gap-2 text-sm font-semibold text-slate-700">
            <input
              id="nearby-open"
              type="checkbox"
              className="h-4 w-4 accent-brand-700"
              checked={filters.openNow}
              onChange={(e) => onChange({ openNow: e.target.checked })}
            />
            Open now
          </label>
        </div>
        <div>
          <label htmlFor="nearby-rating" className="label">
            Minimum rating
          </label>
          <select
            id="nearby-rating"
            className="input !py-2"
            value={filters.minRating}
            onChange={(e) => onChange({ minRating: e.target.value })}
            aria-describedby={ratingsUnavailable ? 'nearby-rating-note' : undefined}
          >
            {MIN_RATING_OPTIONS.map((o) => (
              <option key={o.value || 'any'} value={o.value}>
                {o.label}
              </option>
            ))}
          </select>
          {ratingsUnavailable && (
            <p id="nearby-rating-note" className="mt-1 text-[11px] text-slate-500">
              Rating not available for OpenStreetMap places, so this filter is not applied.
            </p>
          )}
        </div>
        <div>
          <label htmlFor="nearby-sort" className="label">
            Sort by
          </label>
          <select
            id="nearby-sort"
            className="input !py-2"
            value={filters.sort}
            onChange={(e) => onChange({ sort: e.target.value })}
          >
            {SORT_OPTIONS.map((o) => (
              <option key={o.value} value={o.value}>
                {o.label}
              </option>
            ))}
          </select>
        </div>
      </div>
    </section>
  );
}
