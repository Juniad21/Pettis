// Loads the map only when it is needed.
// Feature: Emergency SOS.
'use client';

import dynamic from 'next/dynamic';

function MapSkeleton() {
  return (
    <div className="flex h-full w-full animate-pulse items-center justify-center bg-slate-100 text-sm text-slate-600">
      Loading map…
    </div>
  );
}

// Leaflet touches window, so it is loaded in the browser only (same as the Nearby map)
const SosLocationMap = dynamic(() => import('@/features/sos/components/SosLocationMap'), {
  ssr: false,
  loading: MapSkeleton,
});

export default function SosMap({ className = 'h-56', ...props }) {
  return (
    <div className={`relative isolate w-full overflow-hidden rounded-xl bg-slate-100 ring-1 ring-black/5 ${className}`}>
      <SosLocationMap {...props} />
    </div>
  );
}
