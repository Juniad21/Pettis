// Picks the Google or the OpenStreetMap map.
// Feature: Nearby Services.
'use client';

import { useState } from 'react';
import dynamic from 'next/dynamic';
import NearbyGoogleMap from '@/features/nearby/components/NearbyGoogleMap';

function MapSkeleton() {
  return (
    <div className="flex h-full w-full animate-pulse items-center justify-center bg-slate-100 text-sm text-slate-600">
      Loading map…
    </div>
  );
}

// Leaflet touches window, so it is loaded in the browser only
const NearbyLeafletMap = dynamic(() => import('@/features/nearby/components/NearbyLeafletMap'), {
  ssr: false,
  loading: MapSkeleton,
});

/**
 * Chooses the map: Google Maps JavaScript API when NEXT_PUBLIC_GOOGLE_MAPS_API_KEY is set, otherwise (or when the
 * script fails or the key is rejected) Leaflet with OpenStreetMap tiles, which needs no key.
 *
 * props: places, center {lat, lng}, selectedId, onSelect(placeId)
 */
export default function NearbyMap(props) {
  const apiKey = process.env.NEXT_PUBLIC_GOOGLE_MAPS_API_KEY || '';
  const [fallbackReason, setFallbackReason] = useState('');
  const useGoogle = Boolean(apiKey) && !fallbackReason;

  return (
    <div className="relative isolate h-full w-full overflow-hidden rounded-2xl bg-slate-100">
      {useGoogle ? (
        <NearbyGoogleMap apiKey={apiKey} onFail={setFallbackReason} {...props} />
      ) : (
        <NearbyLeafletMap {...props} />
      )}
      {fallbackReason && (
        <p
          role="status"
          className="absolute left-2 top-2 z-[1000] max-w-[calc(100%-1rem)] rounded-lg bg-white/95 px-2 py-1 text-xs font-semibold text-sun-600 shadow"
        >
          {fallbackReason} Showing the OpenStreetMap map instead.
        </p>
      )}
    </div>
  );
}
