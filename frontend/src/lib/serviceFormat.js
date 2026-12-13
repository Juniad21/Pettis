// Module 3 (Zarif): service discovery, bookings and pet transport. Labels, colours and small helpers.

export const PROVIDER_TYPES = [
  { value: 'VET_CLINIC', label: 'Vet clinic', short: 'Vet', emoji: '🏥' },
  { value: 'GROOMING', label: 'Grooming', short: 'Grooming', emoji: '✂️' },
  { value: 'TRAINING', label: 'Training', short: 'Training', emoji: '🎓' },
  { value: 'TRANSPORT', label: 'Pet transport', short: 'Transport', emoji: '🚐' },
];

/** The kinds owners can browse and book (transport has its own board). */
export const DISCOVERABLE_TYPES = PROVIDER_TYPES.filter((t) => t.value !== 'TRANSPORT');

export function providerTypeMeta(value) {
  return PROVIDER_TYPES.find((t) => t.value === value) || { value, label: value, short: value, emoji: '🐾' };
}

export const BOOKING_STATUS = {
  REQUESTED: { label: 'Requested', chip: 'bg-amber-50 text-amber-700' },
  CONFIRMED: { label: 'Confirmed', chip: 'bg-emerald-50 text-emerald-700' },
  DECLINED: { label: 'Declined', chip: 'bg-red-50 text-red-700' },
  COMPLETED: { label: 'Completed', chip: 'bg-sky-50 text-sky-700' },
  CANCELLED: { label: 'Cancelled', chip: 'bg-slate-100 text-slate-600' },
};

export const BOOKING_TABS = ['ALL', 'REQUESTED', 'CONFIRMED', 'COMPLETED', 'DECLINED', 'CANCELLED'];

export const TRANSPORT_STATUS = {
  REQUESTED: { label: 'Waiting for a driver', chip: 'bg-amber-50 text-amber-700' },
  ACCEPTED: { label: 'Accepted', chip: 'bg-emerald-50 text-emerald-700' },
  COMPLETED: { label: 'Completed', chip: 'bg-sky-50 text-sky-700' },
  CANCELLED: { label: 'Cancelled', chip: 'bg-slate-100 text-slate-600' },
  EXPIRED: { label: 'Expired', chip: 'bg-slate-100 text-slate-500' },
};

export const TRANSPORT_TABS = ['ALL', 'REQUESTED', 'ACCEPTED', 'COMPLETED', 'CANCELLED', 'EXPIRED'];

export const VEHICLES = [
  { value: 'ANY', label: 'Any vehicle' },
  { value: 'AC', label: 'AC car' },
  { value: 'OPEN', label: 'Open vehicle' },
  { value: 'VAN', label: 'Van' },
];

export const TRANSPORT_SAFETY =
  'Share your phone number only with the provider who accepts. Pettis never shows it publicly.';

export const SORTS = [
  { value: 'rating', label: 'Top rated' },
  { value: 'distance', label: 'Nearest' },
  { value: 'name', label: 'Name A-Z' },
];

export function vehicleLabel(value) {
  return VEHICLES.find((v) => v.value === value)?.label || value;
}

/** "৳1,200", or "Ask for price" when null. */
export function formatPrice(price) {
  if (price === null || price === undefined || price === '') return 'Ask for price';
  return `৳${Number(price).toLocaleString()}`;
}

export function formatDuration(minutes) {
  const m = Number(minutes) || 0;
  if (m < 60) return `${m} min`;
  const h = Math.floor(m / 60);
  const rest = m % 60;
  return rest ? `${h} h ${rest} min` : `${h} h`;
}

export function formatWhen(iso) {
  if (!iso) return '';
  return new Date(iso).toLocaleString(undefined, {
    weekday: 'short',
    day: 'numeric',
    month: 'short',
    hour: 'numeric',
    minute: '2-digit',
  });
}

/** <input type="datetime-local"> value -> ISO instant for the API (null when empty). */
export function localToIso(value) {
  if (!value) return null;
  const d = new Date(value);
  return Number.isNaN(d.getTime()) ? null : d.toISOString();
}

/** ISO instant -> <input type="datetime-local"> value in local time. */
export function isoToLocal(iso) {
  if (!iso) return '';
  const d = new Date(iso);
  d.setMinutes(d.getMinutes() - d.getTimezoneOffset());
  return d.toISOString().slice(0, 16);
}

/** "" -> null, otherwise a number (for optional numeric inputs). */
export function numberOrNull(value) {
  if (value === '' || value === null || value === undefined) return null;
  const n = Number(value);
  return Number.isNaN(n) ? null : n;
}
