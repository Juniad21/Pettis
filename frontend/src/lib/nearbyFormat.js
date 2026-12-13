// Helpers for the Nearby Services Map (Module 2, Anik). Everything from Google is shown as plain text only.

/** Central Dhaka, used when the browser location is unavailable. */
export const DEFAULT_CENTER = { lat: 23.8103, lng: 90.4125 };

export const CATEGORY_OPTIONS = [
  { value: '', label: 'All' },
  { value: 'VET_CLINIC', label: 'Vet clinics' },
  { value: 'PET_HOSPITAL', label: 'Pet hospitals' },
  { value: 'PET_STORE', label: 'Pet stores' },
  { value: 'GROOMING', label: 'Grooming' },
  { value: 'TRAINING_BOARDING', label: 'Training and boarding' },
];

/** Badge text, chip classes and marker colour for each NearbyCategory. */
export const CATEGORY_STYLES = {
  VET_CLINIC: { label: 'Vet clinic', className: 'bg-brand-50 text-brand-700', color: '#1f6b45', icon: '🩺' },
  PET_HOSPITAL: { label: 'Pet hospital', className: 'bg-red-50 text-red-700', color: '#b91c1c', icon: '🏥' },
  PET_STORE: { label: 'Pet store', className: 'bg-sky-50 text-sky-700', color: '#0369a1', icon: '🛍️' },
  GROOMING: { label: 'Grooming', className: 'bg-fuchsia-50 text-fuchsia-700', color: '#a21caf', icon: '✂️' },
  TRAINING_BOARDING: {
    label: 'Training & boarding',
    className: 'bg-sun-50 text-sun-600',
    color: '#c2770a',
    icon: '🦮',
  },
  OTHER: { label: 'Pet services', className: 'bg-slate-100 text-slate-600', color: '#475569', icon: '🐾' },
};

export const USER_MARKER_COLOR = '#2563eb';

export function categoryStyle(category) {
  return CATEGORY_STYLES[category] || CATEGORY_STYLES.OTHER;
}

export const MIN_RATING_OPTIONS = [
  { value: '', label: 'Any rating' },
  { value: '3', label: '3+ stars' },
  { value: '3.5', label: '3.5+ stars' },
  { value: '4', label: '4+ stars' },
  { value: '4.5', label: '4.5+ stars' },
];

export const SORT_OPTIONS = [
  { value: 'distance', label: 'Nearest first' },
  { value: 'rating', label: 'Highest rated' },
  { value: 'name', label: 'Name (A-Z)' },
];

/** 0.35 -> "350 m", 2.44 -> "2.4 km". Empty string when unknown. */
export function formatDistance(km) {
  if (km === null || km === undefined || Number.isNaN(km)) return '';
  if (km < 1) return `${Math.max(10, Math.round((km * 1000) / 10) * 10)} m`;
  return `${km < 10 ? km.toFixed(1) : Math.round(km)} km`;
}

/** 4.56, 120 -> "4.6 (120 ratings)". Empty string when there is no rating. */
export function formatRating(rating, count) {
  if (rating === null || rating === undefined) return '';
  const base = Number(rating).toFixed(1);
  if (!count) return base;
  return `${base} (${count.toLocaleString()} ${count === 1 ? 'rating' : 'ratings'})`;
}

/** Plain Google Maps directions link (no key needed). */
export function directionsUrl(place) {
  if (place?.latitude == null || place?.longitude == null) return null;
  return `https://www.google.com/maps/dir/?api=1&destination=${place.latitude},${place.longitude}`;
}

/** Plain OpenStreetMap directions link (no key needed). */
export function osmDirectionsUrl(place) {
  if (place?.latitude == null || place?.longitude == null) return null;
  return `https://www.openstreetmap.org/directions?to=${place.latitude}%2C${place.longitude}`;
}

/** The place's own OpenStreetMap page (only for openstreetmap.org links the server built from the osm id). */
export function osmPageUrl(place) {
  const url = safeHttpUrl(place?.mapsUrl);
  return url && url.startsWith('https://www.openstreetmap.org/') ? url : null;
}

/** Search sources that are real OpenStreetMap places (live or the copy stored on the server). */
export function isOsmSource(source) {
  return source === 'OPENSTREETMAP' || source === 'OPENSTREETMAP_STORED';
}

export const OSM_BANNER = 'Real places from OpenStreetMap (community data, may be incomplete)';

/**
 * Turns a typed area ("Dhanmondi 27", "Uttara sector 7") into a map centre with OpenStreetMap Nominatim, limited to
 * Bangladesh. Called only when the user submits the search (Nominatim allows about one request a second).
 */
export async function geocodeArea(text) {
  const q = String(text || '').trim();
  if (!q) return null;
  const url = `https://nominatim.openstreetmap.org/search?format=jsonv2&limit=1&countrycodes=bd&q=${encodeURIComponent(q)}`;
  const res = await fetch(url, { headers: { Accept: 'application/json' } });
  if (!res.ok) throw new Error('Area search is not available right now.');
  const list = await res.json();
  if (!Array.isArray(list) || list.length === 0) return null;
  const lat = Number(list[0].lat);
  const lng = Number(list[0].lon);
  if (!Number.isFinite(lat) || !Number.isFinite(lng)) return null;
  return { lat: Math.round(lat * 1e5) / 1e5, lng: Math.round(lng * 1e5) / 1e5, label: String(list[0].display_name || q) };
}

/** tel: link with only digits and a leading +, or null. */
export function telHref(phone) {
  if (!phone) return null;
  const cleaned = String(phone).replace(/[^\d+]/g, '');
  return cleaned.replace(/\+/g, '').length >= 3 ? `tel:${cleaned}` : null;
}

/** Only plain http(s) links, never javascript: or data: URLs. */
export function safeHttpUrl(url) {
  if (!url) return null;
  try {
    const u = new URL(url);
    return u.protocol === 'https:' || u.protocol === 'http:' ? u.href : null;
  } catch {
    return null;
  }
}

/** DOM id of a result card, so a marker click can scroll to it. */
export function cardDomId(placeId) {
  return `nearby-card-${placeId}`;
}
