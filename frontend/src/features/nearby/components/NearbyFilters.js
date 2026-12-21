// Kind, distance and rating filters.
// Feature: Nearby Services.
'use client';

import { CATEGORY_OPTIONS, MIN_RATING_OPTIONS, SORT_OPTIONS } from '@/features/nearby/utils/nearbyFormat';
import Emoji from '@/components/ui/Emoji';
import OptionCards from '@/components/ui/OptionCards';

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
        <button type="button" onClick={onUseLocation} disabled={locating} className="btn-accent btn-lg">
          <span aria-hidden><Emoji name="pin" decorative /></span>
          {locating ? 'Finding you…' : 'Use my location'}
        </button>
        {locationNote && <p className="min-w-0 flex-1 text-sm text-slate-600">{locationNote}</p>}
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

      <OptionCards
        legend="What are you looking for?"
        options={CATEGORY_OPTIONS}
        value={filters.category}
        onChange={(category) => onChange({ category })}
        columns={3}
        compact
      />

      <div>
        <label htmlFor="nearby-radius" className="label">
          How far away? <span className="text-slate-800">{filters.radiusKm} km</span>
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

      <div className="space-y-4">
        <div>
          <label htmlFor="nearby-open" className="flex min-h-[44px] cursor-pointer items-center gap-2 text-sm font-semibold text-slate-700">
            <input
              id="nearby-open"
              type="checkbox"
              className="h-5 w-5 accent-brand-700"
              checked={filters.openNow}
              onChange={(e) => onChange({ openNow: e.target.checked })}
            />
            Open now
          </label>
        </div>
        <OptionCards
          legend="Rating"
          options={MIN_RATING_OPTIONS}
          value={filters.minRating}
          onChange={(minRating) => onChange({ minRating })}
          columns={5}
          compact
          hint={ratingsUnavailable ? 'These places have no ratings, so this choice is not used.' : undefined}
        />
        <OptionCards
          legend="Show first"
          options={SORT_OPTIONS}
          value={filters.sort}
          onChange={(sort) => onChange({ sort })}
          columns={3}
          compact
        />
      </div>
    </section>
  );
}
