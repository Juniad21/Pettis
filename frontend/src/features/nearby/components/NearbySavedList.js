// The user's saved places.
// Feature: Nearby Services.
'use client';

import Emoji from '@/components/ui/Emoji';
import NearbyPlaceCard from '@/features/nearby/components/NearbyPlaceCard';
import { categoryStyle } from '@/features/nearby/utils/nearbyFormat';

/**
 * The "Saved" tab. A favorite whose details cannot be fetched right now (for example Google is unavailable)
 * still shows its saved name and can be removed.
 */
export default function NearbySavedList({ favorites, loading, error, selectedId, busyId, onSelect, onRemove, onToggleSave }) {
  if (loading) {
    return <p className="py-8 text-center text-sm text-slate-600">Loading saved places…</p>;
  }
  if (error) {
    return <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>;
  }
  if (favorites.length === 0) {
    return (
      <div className="flex flex-col items-center gap-2 rounded-xl border-2 border-dashed border-brand-100 px-4 py-10 text-center">
        <Emoji name="heart" size={40} decorative />
        <h3 className="text-base font-bold text-brand-900">No saved places yet</h3>
        <p className="max-w-xs text-sm text-slate-600">Tap the heart on a result to keep it here.</p>
      </div>
    );
  }

  return (
    <ul className="space-y-3">
      {favorites.map((f) =>
        f.detailsAvailable && f.place ? (
          <li key={f.placeId}>
            <NearbyPlaceCard
              place={f.place}
              selected={selectedId === f.placeId}
              saved
              saving={busyId === f.placeId}
              onSelect={onSelect}
              onToggleSave={onToggleSave}
            />
          </li>
        ) : (
          <li key={f.placeId} className="rounded-xl border border-slate-100 bg-white p-4">
            <div className="flex items-start justify-between gap-3">
              <div className="min-w-0">
                <h3 className="break-words text-base font-extrabold text-brand-900">{f.name}</h3>
                <div className="mt-1 flex flex-wrap items-center gap-1.5">
                  <span className={`badge ${categoryStyle(f.category).className}`}>{categoryStyle(f.category).label}</span>
                  <span className="badge bg-sun-50 text-sun-600">Details unavailable</span>
                </div>
                <p className="mt-2 text-sm text-slate-600">
                  Live details could not be loaded right now. Your saved place is kept.
                </p>
              </div>
              <button
                type="button"
                onClick={() => onRemove(f.placeId)}
                disabled={busyId === f.placeId}
                className="btn-outline"
                aria-label={`Remove ${f.name} from saved places`}
              >
                Remove
              </button>
            </div>
          </li>
        )
      )}
    </ul>
  );
}
