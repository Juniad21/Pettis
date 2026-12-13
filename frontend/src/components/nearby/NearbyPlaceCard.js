'use client';

import {
  cardDomId,
  categoryStyle,
  directionsUrl,
  formatDistance,
  formatRating,
  osmDirectionsUrl,
  osmPageUrl,
  safeHttpUrl,
  telHref,
} from '@/lib/nearbyFormat';

/** One result. Names and addresses are plain text; links are checked to be http(s), tel:, or OSM / Google directions. */
export default function NearbyPlaceCard({ place, selected, saved, saving, onSelect, onToggleSave }) {
  const cat = categoryStyle(place.category);
  const directions = directionsUrl(place);
  const osmDirections = osmDirectionsUrl(place);
  const osmPage = osmPageUrl(place);
  const tel = telHref(place.phone);
  const website = safeHttpUrl(place.websiteUrl);
  const rating = formatRating(place.rating, place.ratingCount);
  const distance = formatDistance(place.distanceKm);
  const fromOsm = place.source === 'openstreetmap'; // OpenStreetMap has no ratings

  return (
    <article
      id={cardDomId(place.placeId)}
      className={`rounded-xl border bg-white p-4 transition ${
        selected ? 'border-brand-500 ring-2 ring-brand-500/20' : 'border-slate-100 hover:border-brand-200'
      }`}
    >
      <div className="flex items-start justify-between gap-3">
        <div className="flex min-w-0 items-start gap-3">
          <span
            className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-brand-50 text-lg"
            aria-hidden
          >
            {cat.icon}
          </span>
          <div className="min-w-0">
            <h3 className="text-base font-extrabold leading-snug text-slate-900">
              <button
                type="button"
                onClick={() => onSelect?.(place.placeId, 'list')}
                aria-pressed={selected}
                className="break-words text-left hover:text-brand-700 focus:outline-none focus-visible:rounded focus-visible:ring-2 focus-visible:ring-brand-500"
                title="Show on map"
              >
                {place.name}
              </button>
            </h3>
            <div className="mt-1 flex flex-wrap items-center gap-1.5">
              <span className={`badge ${cat.className}`}>{cat.label}</span>
              {place.openNow === true && <span className="badge bg-brand-700 text-white">Open now</span>}
              {place.openNow === false && <span className="badge bg-red-50 text-red-700">Closed</span>}
            </div>
          </div>
        </div>
        <button
          type="button"
          onClick={() => onToggleSave?.(place)}
          disabled={saving}
          aria-pressed={saved}
          aria-label={saved ? `Remove ${place.name} from saved places` : `Save ${place.name}`}
          title={saved ? 'Saved' : 'Save'}
          className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-full border text-lg transition disabled:opacity-60 ${
            saved ? 'border-red-200 bg-red-50 text-red-600' : 'border-slate-200 bg-white text-slate-400 hover:text-red-500'
          }`}
        >
          <span aria-hidden>{saved ? '♥' : '♡'}</span>
        </button>
      </div>

      <dl className="mt-3 grid grid-cols-2 gap-2 text-xs">
        <div className="rounded-lg bg-slate-50 p-2">
          <dt className="text-[10px] font-bold uppercase tracking-wide text-slate-400">Distance</dt>
          <dd className="font-bold text-slate-700">{distance || 'Unknown'}</dd>
        </div>
        <div className="rounded-lg bg-slate-50 p-2">
          <dt className="text-[10px] font-bold uppercase tracking-wide text-slate-400">Rating</dt>
          <dd className="font-bold text-slate-700">
            {fromOsm ? (
              <span className="font-semibold text-slate-500">Rating not available</span>
            ) : rating ? (
              <>
                <span className="text-sun-600" aria-hidden>
                  ★{' '}
                </span>
                {rating}
              </>
            ) : (
              'No ratings'
            )}
          </dd>
        </div>
      </dl>

      {place.address && <p className="mt-2 break-words text-xs text-slate-500">{place.address}</p>}
      {fromOsm && (place.phone || place.openingHours || website) && (
        <dl className="mt-2 space-y-0.5 break-words text-xs text-slate-600">
          {place.phone && (
            <div>
              <dt className="inline font-semibold">Phone: </dt>
              <dd className="inline">{place.phone}</dd>
            </div>
          )}
          {website && (
            <div>
              <dt className="inline font-semibold">Website: </dt>
              <dd className="inline">{website.replace(/^https?:\/\//, '')}</dd>
            </div>
          )}
          {place.openingHours && (
            <div>
              <dt className="inline font-semibold">Hours: </dt>
              <dd className="inline">{place.openingHours}</dd>
            </div>
          )}
        </dl>
      )}

      <div className="mt-3 flex flex-wrap gap-2">
        {osmDirections && (
          <a href={osmDirections} target="_blank" rel="noopener noreferrer" className="btn-outline !py-1.5 text-xs">
            Directions (OpenStreetMap)
          </a>
        )}
        {directions && (
          <a href={directions} target="_blank" rel="noopener noreferrer" className="btn-outline !py-1.5 text-xs">
            Directions (Google Maps)
          </a>
        )}
        {osmPage && (
          <a href={osmPage} target="_blank" rel="noopener noreferrer" className="btn-outline !py-1.5 text-xs">
            View on OpenStreetMap
          </a>
        )}
        {tel && (
          <a href={tel} className="btn-outline !py-1.5 text-xs">
            Call
          </a>
        )}
        {website && (
          <a href={website} target="_blank" rel="noopener noreferrer nofollow" className="btn-outline !py-1.5 text-xs">
            Website
          </a>
        )}
      </div>
    </article>
  );
}

/** Placeholder card while results load. */
export function NearbyPlaceCardSkeleton() {
  return (
    <div className="animate-pulse rounded-xl border border-slate-100 bg-white p-4" aria-hidden>
      <div className="flex gap-3">
        <div className="h-10 w-10 rounded-xl bg-slate-100" />
        <div className="flex-1 space-y-2">
          <div className="h-4 w-2/3 rounded bg-slate-100" />
          <div className="h-3 w-1/3 rounded bg-slate-100" />
        </div>
      </div>
      <div className="mt-3 grid grid-cols-2 gap-2">
        <div className="h-10 rounded-lg bg-slate-50" />
        <div className="h-10 rounded-lg bg-slate-50" />
      </div>
    </div>
  );
}
