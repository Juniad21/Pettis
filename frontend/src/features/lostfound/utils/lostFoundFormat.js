// Labels and helpers for reports.
// Feature: Lost and Found.
// Helpers for the Lost & Found pages (Module 2). Dates come from the API as "YYYY-MM-DD".
import { formatDay, formatTime } from '@/lib/dateFormat';
import { mapHref } from '@/lib/maps';
import { formatDate, todayIso } from '@/features/vaccinations/utils/vaccineFormat';

export { formatDate, todayIso };

export const MAX_COMPARE = 3;
export const RADIUS_OPTIONS = [5, 10, 25, 50];
export const SPECIES_OPTIONS = ['Dog', 'Cat', 'Bird', 'Rabbit', 'Other'];

/** The same animals as cards with a picture. */
export const SPECIES_CARDS = [
  { value: 'Dog', label: 'Dog', icon: 'dog' },
  { value: 'Cat', label: 'Cat', icon: 'cat' },
  { value: 'Bird', label: 'Bird', icon: 'bird' },
  { value: 'Rabbit', label: 'Rabbit', icon: 'rabbit' },
  { value: 'Other', label: 'Other', icon: 'paw' },
];

export const SIZE_OPTIONS = [
  { value: 'SMALL', label: 'Small', hint: 'Cat or small dog', icon: 'cat' },
  { value: 'MEDIUM', label: 'Medium', hint: 'Knee high', icon: 'dog' },
  { value: 'LARGE', label: 'Large', hint: 'Taller than your knee', icon: 'guide-dog' },
];

export const GENDER_OPTIONS = [
  { value: 'UNKNOWN', label: 'Not sure' },
  { value: 'MALE', label: 'Male' },
  { value: 'FEMALE', label: 'Female' },
];

/** Badge text and colours: MISSING in red, FOUND in green. */
export const TYPE_BADGES = {
  MISSING: { label: 'Missing', className: 'bg-danger-600 text-white' },
  FOUND: { label: 'Found', className: 'bg-brand-700 text-white' },
};

export const RESOLVED_BADGE = { label: 'Resolved · Reunited', className: 'bg-slate-200 text-slate-700' };

/** GOOD / CAUTION / POOR search conditions. */
export const LEVEL_STYLES = {
  GOOD: { label: 'Good time to search', short: 'Good', className: 'bg-brand-700 text-white', box: 'border-brand-200 bg-mint-100' },
  CAUTION: { label: 'Search with caution', short: 'Caution', className: 'bg-sun-600 text-white', box: 'border-sun-200 bg-sun-50' },
  POOR: { label: 'Poor conditions', short: 'Poor', className: 'bg-danger-600 text-white', box: 'border-danger-100 bg-danger-50' },
};

/** Compare-table cell colours: matching in green, differing in amber. */
export const FLAG_STYLES = {
  MATCH: { label: 'Match', className: 'bg-mint-100 text-brand-800', dot: 'bg-brand-600' },
  DIFFERENT: { label: 'Differs', className: 'bg-sun-50 text-sun-700', dot: 'bg-sun-500' },
  UNKNOWN: { label: 'Unknown', className: 'bg-white text-slate-600', dot: 'bg-slate-300' },
};

export function sizeLabel(value) {
  return SIZE_OPTIONS.find((o) => o.value === value)?.label || '';
}

export function genderLabel(value) {
  if (!value || value === 'UNKNOWN') return 'Unknown';
  return GENDER_OPTIONS.find((o) => o.value === value)?.label || value;
}

/** "Bruno" or, for an unnamed found pet, "Brown dog". */
export function reportTitle(r) {
  if (r.petName) return r.petName;
  const species = (r.species || 'pet').toLowerCase();
  return r.color ? `${capitalize(r.color)} ${species}` : `Unnamed ${species}`;
}

/** "Last seen 3 Mar 2026" or "Found 3 Mar 2026". */
export function eventLabel(r) {
  return `${r.type === 'FOUND' ? 'Found' : 'Last seen'} ${formatDate(r.eventDate)}`;
}

/** 0.85 -> "850 m away", 4.23 -> "4.2 km away". */
export function formatDistance(km) {
  if (km === null || km === undefined) return '';
  if (km < 1) return `${Math.max(50, Math.round((km * 1000) / 50) * 50)} m away`;
  return `${Number(km).toFixed(1)} km away`;
}

/** Best window "2026-03-15T14:00" .. "2026-03-15T16:00" -> "Today 2 PM – 4 PM" (location's local time). */
export function formatWindow(startIso, endIso) {
  if (!startIso || !endIso) return '';
  const start = parseLocalDateTime(startIso);
  const end = parseLocalDateTime(endIso);
  if (!start || !end) return '';
  const today = new Date();
  const tomorrow = new Date(today.getFullYear(), today.getMonth(), today.getDate() + 1);
  const sameDay = (a, b) =>
    a.getFullYear() === b.getFullYear() && a.getMonth() === b.getMonth() && a.getDate() === b.getDate();
  const day = sameDay(start, today)
    ? 'Today'
    : sameDay(start, tomorrow)
      ? 'Tomorrow'
      : formatDay(start);
  return `${day}, ${formatTime(start)} to ${formatTime(end)}`;
}

function parseLocalDateTime(iso) {
  const m = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})/.exec(String(iso));
  if (!m) return null;
  return new Date(Number(m[1]), Number(m[2]) - 1, Number(m[3]), Number(m[4]), Number(m[5]));
}

/** Plain map link from coordinates (no API key, nothing is called). */
export function mapsUrl(lat, lng) {
  return mapHref(lat, lng);
}

export function telHref(phone) {
  return `tel:${String(phone || '').replace(/[^\d+]/g, '')}`;
}

/**
 * Browser geolocation as a promise: resolves {lat, lng} rounded to 5 decimals (about 1 m).
 * Rejects with a friendly Error. Safe to call where geolocation is missing or blocked.
 */
export function getCurrentPosition() {
  return new Promise((resolve, reject) => {
    try {
      if (typeof navigator === 'undefined' || !navigator.geolocation) {
        reject(new Error('Your browser cannot share its location.'));
        return;
      }
      navigator.geolocation.getCurrentPosition(
        (pos) =>
          resolve({
            lat: Math.round(pos.coords.latitude * 1e5) / 1e5,
            lng: Math.round(pos.coords.longitude * 1e5) / 1e5,
          }),
        (err) =>
          reject(
            new Error(
              err && err.code === 1
                ? 'Location permission was denied. Allow it in your browser settings, or type the area instead.'
                : 'Could not get your location. Try again, or type the area instead.',
            ),
          ),
        { enableHighAccuracy: false, timeout: 10000, maximumAge: 60000 },
      );
    } catch {
      reject(new Error('Could not get your location.'));
    }
  });
}

/** Builds a query string, skipping empty values. */
export function toQuery(params) {
  const q = new URLSearchParams();
  Object.entries(params).forEach(([k, v]) => {
    if (v !== undefined && v !== null && v !== '') q.set(k, String(v));
  });
  const s = q.toString();
  return s ? `?${s}` : '';
}

function capitalize(s) {
  const t = String(s).trim();
  return t.charAt(0).toUpperCase() + t.slice(1);
}

// ---------- QR scan + Lost & Found link ----------

/** A resolved MISSING report reads "Found" (green); a resolved FOUND report keeps "Resolved · Reunited". */
export const FOUND_STATUS_BADGE = { label: 'Found', className: 'bg-brand-600 text-white' };

/** The status badge for a report, or null while it is open. */
export function statusBadge(report) {
  if (!report || report.status !== 'RESOLVED') return null;
  return report.type === 'MISSING' ? FOUND_STATUS_BADGE : RESOLVED_BADGE;
}

export const RESOLVED_REASON_OPTIONS = [
  { value: 'FOUND_VIA_QR_SCAN', label: 'Someone scanned the QR tag or sent a message', icon: 'camera' },
  { value: 'FOUND_OTHER_WAY', label: 'Found another way', icon: 'search' },
  { value: 'NO_LONGER_MISSING', label: 'Came home / no longer missing', icon: 'home' },
];

export function resolvedReasonLabel(value) {
  return RESOLVED_REASON_OPTIONS.find((o) => o.value === value)?.label || '';
}

/** "after 1 day" / "after 5 days" / "the same day". */
export function daysLabel(days) {
  if (days === null || days === undefined) return '';
  if (days === 0) return 'the same day';
  return `after ${days} ${days === 1 ? 'day' : 'days'}`;
}
