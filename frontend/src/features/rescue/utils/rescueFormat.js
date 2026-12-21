// Labels and helpers for blood, rescue and foster pages.
// Feature: Volunteers, Rescue and Foster.
// Module 3 (Pronoy): blood donors, volunteers, rescue cases and foster care. Labels, colours and small helpers.
// The eligibility and compatibility rules mirror backend BloodRules.java (keep them in step).

import { formatDay as formatDayName, formatDayTime } from '@/lib/dateFormat';
import { mapHref } from '@/lib/maps';

export const BLOOD_DISCLAIMER =
  'This registry only helps you find possible donors. Final health screening, blood typing and cross-matching are always done by a veterinarian before any transfusion.';

export const RULES = {
  minAge: 1,
  maxAge: 8,
  minWeight: { DOG: 25, CAT: 4 },
  cooldownDays: { DOG: 56, CAT: 84 },
};

export const BLOOD_SPECIES = [
  { value: 'DOG', label: 'Dog', icon: 'dog' },
  { value: 'CAT', label: 'Cat', icon: 'cat' },
];

export const BLOOD_TYPES = {
  DOG: [
    { value: 'DEA_1_1_NEGATIVE', label: 'DEA 1.1 negative' },
    { value: 'DEA_1_1_POSITIVE', label: 'DEA 1.1 positive' },
    { value: 'UNKNOWN', label: 'Unknown' },
  ],
  CAT: [
    { value: 'A', label: 'Type A' },
    { value: 'B', label: 'Type B' },
    { value: 'AB', label: 'Type AB' },
    { value: 'UNKNOWN', label: 'Unknown' },
  ],
};

export function bloodTypeLabel(type) {
  if (type === 'ANY') return 'Any type';
  const all = [...BLOOD_TYPES.DOG, ...BLOOD_TYPES.CAT];
  return all.find((t) => t.value === type)?.label || type || '';
}

export const URGENCY = {
  CRITICAL: { label: 'Critical', chip: 'bg-danger-600 text-white', icon: 'siren', hint: 'Needed within hours' },
  URGENT: { label: 'Urgent', chip: 'bg-sun-100 text-sun-700', icon: 'warning', hint: 'Needed in a day or two' },
  ROUTINE: { label: 'Routine', chip: 'bg-info-50 text-info-700', icon: 'calendar', hint: 'A planned treatment' },
};

export const BLOOD_REQUEST_STATUS = {
  OPEN: { label: 'Open', chip: 'bg-mint-100 text-brand-800' },
  FULFILLED: { label: 'Fulfilled', chip: 'bg-info-50 text-info-700' },
  CANCELLED: { label: 'Cancelled', chip: 'bg-slate-100 text-slate-600' },
  EXPIRED: { label: 'Expired', chip: 'bg-slate-100 text-slate-600' },
};

export const OFFER_STATUS = {
  OFFERED: { label: 'Offered', chip: 'bg-sun-50 text-sun-700' },
  ACCEPTED: { label: 'Accepted', chip: 'bg-mint-100 text-brand-800' },
  DECLINED: { label: 'Declined', chip: 'bg-danger-50 text-danger-700' },
  WITHDRAWN: { label: 'Withdrawn', chip: 'bg-slate-100 text-slate-600' },
};

/** "Dog", "puppy", "cat", "kitten" -> DOG or CAT; anything else -> null (same as BloodRules.speciesOf). */
export function bloodSpeciesOf(text) {
  const t = (text || '').toLowerCase();
  if (t.includes('dog') || t.includes('puppy')) return 'DOG';
  if (t.includes('cat') || t.includes('kitten')) return 'CAT';
  return null;
}

function addDays(isoDate, days) {
  const d = new Date(`${isoDate}T00:00:00`);
  d.setDate(d.getDate() + days);
  d.setMinutes(d.getMinutes() - d.getTimezoneOffset());
  return d.toISOString().slice(0, 10);
}

function todayIso() {
  const d = new Date();
  d.setMinutes(d.getMinutes() - d.getTimezoneOffset());
  return d.toISOString().slice(0, 10);
}

/** Same rules and wording as BloodRules.eligibility. */
export function eligibility({ species, weightKg, ageYears, vaccinationUpToDate, healthyNoMedication, lastDonationDate }) {
  const reasons = [];
  if (!species) return { eligible: false, reasons: ['Choose a dog or cat first.'], nextEligibleDate: null };
  const animal = species === 'CAT' ? 'Cats' : 'Dogs';
  const age = ageYears === '' || ageYears === null || ageYears === undefined ? null : Number(ageYears);
  if (age === null || age < RULES.minAge || age > RULES.maxAge) {
    reasons.push(`${animal} must be between ${RULES.minAge} and ${RULES.maxAge} years old to donate.`);
  }
  const weight = weightKg === '' || weightKg === null || weightKg === undefined ? null : Number(weightKg);
  if (weight === null || weight < RULES.minWeight[species]) {
    reasons.push(`${animal} must weigh at least ${RULES.minWeight[species]} kg to donate.`);
  }
  if (!vaccinationUpToDate) reasons.push('Vaccinations must be up to date.');
  if (!healthyNoMedication) reasons.push('The pet must be healthy and not taking any medication.');
  let nextEligibleDate = null;
  if (lastDonationDate) {
    const next = addDays(lastDonationDate, RULES.cooldownDays[species]);
    if (todayIso() < next) {
      nextEligibleDate = next;
      reasons.push(`${animal} must wait ${RULES.cooldownDays[species]} days between donations (next possible on ${next}).`);
    }
  }
  return { eligible: reasons.length === 0, reasons, nextEligibleDate };
}

// ---------- volunteers and rescue ----------

export const VOLUNTEER_SKILLS = [
  { value: 'FIRST_AID', label: 'First aid', icon: 'bandage' },
  { value: 'RESCUE_HANDLING', label: 'Rescue handling', icon: 'lifebuoy' },
  { value: 'TRANSPORT', label: 'Transport', icon: 'van' },
  { value: 'FOSTER_CARE', label: 'Foster care', icon: 'house' },
  { value: 'VET_ASSISTANCE', label: 'Helping a vet', icon: 'stethoscope' },
  { value: 'CAPTURE_AND_CALMING', label: 'Catching and calming', icon: 'paw' },
];

export function skillLabel(value) {
  return VOLUNTEER_SKILLS.find((s) => s.value === value)?.label || value;
}

export const VOLUNTEER_STATUS = {
  AVAILABLE: { label: 'Available', chip: 'bg-mint-100 text-brand-800', icon: 'check' },
  BUSY: { label: 'Busy', chip: 'bg-sun-50 text-sun-700', icon: 'clock' },
  OFFLINE: { label: 'Offline', chip: 'bg-slate-100 text-slate-600', icon: 'pause' },
};

export const CONDITIONS = {
  CRITICAL: { label: 'Critical', chip: 'bg-danger-600 text-white', icon: 'siren', hint: 'Life in danger now' },
  HIGH: { label: 'Serious', chip: 'bg-sun-100 text-sun-700', icon: 'bandage', hint: 'Hurt or very weak' },
  MEDIUM: { label: 'Stable', chip: 'bg-info-50 text-info-700', icon: 'paw', hint: 'Needs help, not in danger' },
};

export const RESCUE_STATUS = {
  OPEN: { label: 'Open', chip: 'bg-mint-100 text-brand-800' },
  CLAIMED: { label: 'Claimed', chip: 'bg-sun-50 text-sun-700' },
  IN_PROGRESS: { label: 'In progress', chip: 'bg-violet-50 text-violet-700' },
  RESOLVED: { label: 'Resolved', chip: 'bg-info-50 text-info-700' },
  CLOSED: { label: 'Closed', chip: 'bg-slate-100 text-slate-600' },
};

export const RESCUE_SOURCE = {
  SOS_REQUEST: { label: 'From SOS', icon: 'siren' },
  QR_SCAN: { label: 'Tag scan', icon: 'tag' },
  STRAY_REPORT: { label: 'Stray report', icon: 'paw' },
};

export const RESOLUTIONS = [
  { value: 'REUNITED_WITH_OWNER', label: 'Reunited with owner', icon: 'house' },
  { value: 'VET_TREATED', label: 'Treated by a vet', icon: 'stethoscope' },
  { value: 'FOSTER_PLACED', label: 'Placed in foster care', icon: 'heart' },
  { value: 'OTHER', label: 'Other', icon: 'paw' },
];

export function resolutionLabel(value) {
  return RESOLUTIONS.find((r) => r.value === value)?.label || value || '';
}

export const FOSTER_STATUS = {
  OPEN: { label: 'Open', chip: 'bg-mint-100 text-brand-800' },
  MATCHED: { label: 'Matched', chip: 'bg-violet-50 text-violet-700' },
  COMPLETED: { label: 'Completed', chip: 'bg-info-50 text-info-700' },
  CANCELLED: { label: 'Cancelled', chip: 'bg-slate-100 text-slate-600' },
};

export const ANIMAL_SPECIES = ['Dog', 'Cat', 'Bird', 'Rabbit', 'Other'];

/** The same list for <OptionCards>. */
export const ANIMAL_OPTIONS = [
  { value: 'Dog', label: 'Dog', icon: 'dog' },
  { value: 'Cat', label: 'Cat', icon: 'cat' },
  { value: 'Bird', label: 'Bird', icon: 'bird' },
  { value: 'Rabbit', label: 'Rabbit', icon: 'rabbit' },
  { value: 'Other', label: 'Other', icon: 'paw' },
];

/** { KEY: { label, icon, hint } } -> options for <OptionCards>. */
export function optionsOf(meta) {
  return Object.entries(meta).map(([value, m]) => ({ value, label: m.label, icon: m.icon, hint: m.hint }));
}

// ---------- small helpers ----------

export function mapUrl(lat, lng) {
  return mapHref(lat, lng);
}

/** Resolves {lat, lng} rounded to 5 decimals, or rejects with a readable message. */
export function getLocation() {
  return new Promise((resolve, reject) => {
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
      () => reject(new Error('Location permission was denied.')),
      { enableHighAccuracy: true, timeout: 15000 }
    );
  });
}

/** A tag code, or the last path segment of a pasted QR link. */
export function tagFromInput(raw) {
  let s = (raw || '').trim();
  if (!s) return '';
  s = s.split('#')[0].split('?')[0].replace(/\/+$/, '');
  const slash = s.lastIndexOf('/');
  if (slash >= 0) s = s.slice(slash + 1);
  return s.trim().toUpperCase();
}

/** <input type="datetime-local"> value -> ISO instant (or null). */
export function localToIso(value) {
  if (!value) return null;
  const d = new Date(value);
  return Number.isNaN(d.getTime()) ? null : d.toISOString();
}

export const formatWhen = formatDayTime;
export const formatDay = formatDayName;

export function distanceLabel(km) {
  if (km === null || km === undefined) return null;
  return km < 1 ? `${Math.round(km * 1000)} m away` : `${km.toFixed(1)} km away`;
}

export function numberOrNull(v) {
  if (v === '' || v === null || v === undefined) return null;
  const n = Number(v);
  return Number.isNaN(n) ? null : n;
}
