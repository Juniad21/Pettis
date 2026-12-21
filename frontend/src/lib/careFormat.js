// Module 3 (Tele-Vet Consultation and Pet Adoption): labels, colours and small helpers shared by the pages.

import { formatDay } from '@/lib/dateFormat';

export const VET_DISCLAIMER =
  'Online advice does not replace an in-person examination. In an emergency visit a vet immediately.';

export const ADOPTION_NOTICE = [
  'Meet in a public place first.',
  'Never send money before meeting the pet and the person.',
  'Check the vaccination papers.',
];

export const CONSULTATION_STATUS = {
  REQUESTED: { label: 'Requested', chip: 'bg-sun-50 text-sun-700' },
  ACCEPTED: { label: 'Accepted', chip: 'bg-mint-100 text-brand-800' },
  DECLINED: { label: 'Declined', chip: 'bg-danger-50 text-danger-700' },
  COMPLETED: { label: 'Completed', chip: 'bg-info-50 text-info-700' },
  CANCELLED: { label: 'Cancelled', chip: 'bg-slate-100 text-slate-600' },
};

export const CONSULTATION_TABS = ['ALL', 'REQUESTED', 'ACCEPTED', 'COMPLETED', 'DECLINED', 'CANCELLED'];

export const LISTING_STATUS = {
  AVAILABLE: { label: 'Available', chip: 'bg-mint-100 text-brand-800' },
  PENDING: { label: 'On hold', chip: 'bg-sun-50 text-sun-700' },
  ADOPTED: { label: 'Adopted', chip: 'bg-info-50 text-info-700' },
  WITHDRAWN: { label: 'Withdrawn', chip: 'bg-slate-100 text-slate-600' },
};

export const REQUEST_STATUS = {
  PENDING: { label: 'Pending', chip: 'bg-sun-50 text-sun-700' },
  ACCEPTED: { label: 'Accepted', chip: 'bg-mint-100 text-brand-800' },
  DECLINED: { label: 'Declined', chip: 'bg-danger-50 text-danger-700' },
  CANCELLED: { label: 'Cancelled', chip: 'bg-slate-100 text-slate-600' },
};

export const SPECIES = [
  { value: 'DOG', label: 'Dog', icon: 'dog' },
  { value: 'CAT', label: 'Cat', icon: 'cat' },
  { value: 'BIRD', label: 'Bird', icon: 'bird' },
  { value: 'RABBIT', label: 'Rabbit', icon: 'rabbit' },
  { value: 'OTHER', label: 'Other', icon: 'paw' },
];

export const GENDERS = [
  { value: 'MALE', label: 'Male' },
  { value: 'FEMALE', label: 'Female' },
  { value: 'UNKNOWN', label: 'Not sure' },
];

export const SIZES = [
  { value: 'SMALL', label: 'Small', hint: 'Up to 10 kg' },
  { value: 'MEDIUM', label: 'Medium', hint: '10 to 25 kg' },
  { value: 'LARGE', label: 'Large', hint: 'Over 25 kg' },
];

export function speciesMeta(value) {
  return SPECIES.find((s) => s.value === value) || SPECIES[SPECIES.length - 1];
}

export function labelOf(list, value) {
  return list.find((x) => x.value === value)?.label || '';
}

/** "4 months", "1 year", "2 years 3 months". */
export function ageMonthsLabel(months) {
  if (months === null || months === undefined || months === '') return 'Age unknown';
  const m = Number(months);
  if (m < 12) return m === 1 ? '1 month' : `${m} months`;
  const y = Math.floor(m / 12);
  const rest = m % 12;
  const years = y === 1 ? '1 year' : `${y} years`;
  return rest ? `${years} ${rest} mo` : years;
}

/** Best-effort guess from the free-text species on a Pet ("Dog", "cat"...). */
export function guessSpecies(text) {
  const t = (text || '').toLowerCase();
  if (t.includes('dog') || t.includes('puppy')) return 'DOG';
  if (t.includes('cat') || t.includes('kitten')) return 'CAT';
  if (t.includes('bird') || t.includes('parrot')) return 'BIRD';
  if (t.includes('rabbit') || t.includes('bunny')) return 'RABBIT';
  return 'OTHER';
}

export function formatFee(fee) {
  if (fee === null || fee === undefined || fee === '') return 'Fee not listed';
  return `৳${Number(fee).toLocaleString()}`;
}

export const formatDate = formatDay;

/** Value for <input type="datetime-local"> min: now, in local time. */
export function localDateTimeNow() {
  const d = new Date();
  d.setMinutes(d.getMinutes() - d.getTimezoneOffset());
  return d.toISOString().slice(0, 16);
}

export function todayIso() {
  const d = new Date();
  d.setMinutes(d.getMinutes() - d.getTimezoneOffset());
  return d.toISOString().slice(0, 10);
}
