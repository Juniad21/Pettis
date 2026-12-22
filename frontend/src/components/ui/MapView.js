import { hasCoords, mapHref } from '@/lib/maps';
import Emoji from '@/components/ui/Emoji';

const KEY = process.env.NEXT_PUBLIC_GOOGLE_MAPS_API_KEY || '';

/** "Open in Google Maps" link. Renders nothing when there is no place to open. */
export function MapLink({ lat, lng, address, children = 'Open in Google Maps', className = 'btn-outline' }) {
  const href = mapHref(lat, lng, address);
  if (!href) return null;
  return (
    <a href={href} target="_blank" rel="noreferrer" className={className}>
      <Emoji name="pin" size={18} decorative />
      {children}
    </a>
  );
}

/**
 * One place on a map. With NEXT_PUBLIC_GOOGLE_MAPS_API_KEY it is an embedded Google map; without a key it is a card
 * with the address and a link, so it always works.
 */
export default function MapView({ lat, lng, address, label = 'Location', className = 'h-64' }) {
  if (!hasCoords(lat, lng) && !address) return null;
  if (KEY && hasCoords(lat, lng)) {
    return (
      <div className="space-y-2">
        <iframe
          title={`${label} on the map`}
          src={`https://www.google.com/maps/embed/v1/place?key=${encodeURIComponent(KEY)}&q=${Number(lat)},${Number(lng)}&zoom=15`}
          loading="lazy"
          referrerPolicy="no-referrer-when-downgrade"
          allowFullScreen
          className={`w-full rounded-2xl border-0 ring-1 ring-black/5 ${className}`}
        />
        <MapLink lat={lat} lng={lng} address={address} />
      </div>
    );
  }
  return (
    <div className="flex flex-wrap items-center justify-between gap-4 rounded-2xl bg-mint-100 p-5">
      <div className="flex min-w-0 items-center gap-3">
        <span className="flex h-12 w-12 shrink-0 items-center justify-center rounded-2xl bg-white">
          <Emoji name="map" size={28} decorative />
        </span>
        <div className="min-w-0">
          <p className="font-bold text-brand-900">{label}</p>
          {address && <p className="text-sm text-slate-700">{address}</p>}
          {hasCoords(lat, lng) && (
            <p className="text-sm tabular-nums text-slate-600">
              {Number(lat).toFixed(5)}, {Number(lng).toFixed(5)}
            </p>
          )}
        </div>
      </div>
      <MapLink lat={lat} lng={lng} address={address} />
    </div>
  );
}
