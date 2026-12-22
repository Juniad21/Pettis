// Labels and helpers for services, bookings and rides.
// Feature: Services and Bookings.
// Module 3 (Zarif): service discovery, bookings and pet transport. Labels, colours and small helpers.

import { formatDayTime } from '@/lib/dateFormat';

export const PROVIDER_TYPES = [
  { value: 'VET_CLINIC', label: 'Vet clinic', title: 'Vet clinics', short: 'Vet', icon: 'hospital', hint: 'Check-ups and treatment' },
  { value: 'GROOMING', label: 'Grooming', title: 'Grooming', short: 'Grooming', icon: 'scissors', hint: 'Bath, haircut and nails' },
  { value: 'TRAINING', label: 'Training', title: 'Training', short: 'Training', icon: 'school', hint: 'Manners and obedience' },
  { value: 'TRANSPORT', label: 'Pet transport', short: 'Transport', icon: 'van', hint: 'Safe rides for pets' },
];

/** The kinds owners can browse and book (transport has its own board). */
export const DISCOVERABLE_TYPES = PROVIDER_TYPES.filter((t) => t.value !== 'TRANSPORT');

export function providerTypeMeta(value) {
  return PROVIDER_TYPES.find((t) => t.value === value) || { value, label: value, short: value, icon: 'paw' };
}

export const BOOKING_STATUS = {
  REQUESTED: { label: 'Requested', chip: 'bg-sun-50 text-sun-700' },
  CONFIRMED: { label: 'Confirmed', chip: 'bg-mint-100 text-brand-800' },
  DECLINED: { label: 'Declined', chip: 'bg-danger-50 text-danger-700' },
  COMPLETED: { label: 'Completed', chip: 'bg-info-50 text-info-700' },
  CANCELLED: { label: 'Cancelled', chip: 'bg-slate-100 text-slate-600' },
};

export const BOOKING_TABS = ['ALL', 'REQUESTED', 'CONFIRMED', 'COMPLETED', 'DECLINED', 'CANCELLED'];

export const TRANSPORT_STATUS = {
  REQUESTED: { label: 'Waiting for a driver', chip: 'bg-sun-50 text-sun-700' },
  ACCEPTED: { label: 'Accepted', chip: 'bg-mint-100 text-brand-800' },
  COMPLETED: { label: 'Completed', chip: 'bg-info-50 text-info-700' },
  CANCELLED: { label: 'Cancelled', chip: 'bg-slate-100 text-slate-600' },
  EXPIRED: { label: 'Expired', chip: 'bg-slate-100 text-slate-600' },
};

export const TRANSPORT_TABS = ['ALL', 'REQUESTED', 'ACCEPTED', 'COMPLETED', 'CANCELLED', 'EXPIRED'];

export const VEHICLES = [
  { value: 'ANY', label: 'Any vehicle', icon: 'check' },
  { value: 'AC', label: 'Car with AC', icon: 'car' },
  { value: 'OPEN', label: 'Open vehicle', icon: 'sun' },
  { value: 'VAN', label: 'Van', icon: 'van' },
];

export const TRANSPORT_SAFETY =
  'Share your phone number only with the provider who accepts. Pettis never shows it publicly.';

export const SORTS = [
  { value: 'rating', label: 'Top rated', icon: 'star' },
  { value: 'distance', label: 'Nearest', icon: 'pin' },
  { value: 'name', label: 'Name A-Z', icon: 'book' },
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

export const formatWhen = formatDayTime;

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
