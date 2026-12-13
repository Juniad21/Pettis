// Labels, icons, colours and form checks for Emergency SOS Requests (Module 2, Moinuddin).

export const ASSISTANCE_TYPES = [
  'EMERGENCY_VET',
  'INJURY_FIRST_AID',
  'POISONING',
  'ACCIDENT_OR_TRAUMA',
  'BREATHING_OR_COLLAPSE',
  'RESCUE_OR_TRANSPORT',
  'OTHER',
];

export const ASSISTANCE_META = {
  EMERGENCY_VET: { label: 'Emergency vet', icon: '🏥', hint: 'Needs a vet right now' },
  INJURY_FIRST_AID: { label: 'Injury / first aid', icon: '🩹', hint: 'Cut, wound, limping or bleeding' },
  POISONING: { label: 'Poisoning', icon: '☠️', hint: 'Ate or touched something toxic' },
  ACCIDENT_OR_TRAUMA: { label: 'Accident / trauma', icon: '🚗', hint: 'Hit by a vehicle, fall or fight' },
  BREATHING_OR_COLLAPSE: { label: 'Breathing / collapse', icon: '🫁', hint: 'Struggling to breathe or collapsed' },
  RESCUE_OR_TRANSPORT: { label: 'Rescue / transport', icon: '🚑', hint: 'Stuck, trapped or needs a ride' },
  OTHER: { label: 'Other', icon: '❗', hint: 'Something else urgent' },
};

export const URGENCIES = ['CRITICAL', 'HIGH', 'MEDIUM'];

export const URGENCY_META = {
  CRITICAL: {
    label: 'Critical',
    hint: 'Life-threatening',
    badge: 'bg-red-600 text-white',
    ring: 'border-red-500 bg-red-50 text-red-800',
  },
  HIGH: {
    label: 'High',
    hint: 'Needs help soon',
    badge: 'bg-orange-100 text-orange-800',
    ring: 'border-orange-400 bg-orange-50 text-orange-800',
  },
  MEDIUM: {
    label: 'Medium',
    hint: 'Urgent but stable',
    badge: 'bg-sun-50 text-sun-600',
    ring: 'border-amber-300 bg-sun-50 text-sun-600',
  },
};

/** Same rule as SosService.defaultUrgency: used when the form leaves urgency on "Automatic". */
export function defaultUrgency(type) {
  if (['POISONING', 'ACCIDENT_OR_TRAUMA', 'BREATHING_OR_COLLAPSE'].includes(type)) return 'CRITICAL';
  if (['EMERGENCY_VET', 'INJURY_FIRST_AID'].includes(type)) return 'HIGH';
  return 'MEDIUM';
}

export const STATUSES = ['OPEN', 'ACKNOWLEDGED', 'RESOLVED', 'CANCELLED'];

export const STATUS_META = {
  OPEN: { label: 'Open', badge: 'bg-red-50 text-red-700 ring-1 ring-red-200', dot: 'bg-red-500' },
  ACKNOWLEDGED: { label: 'Acknowledged', badge: 'bg-sky-50 text-sky-700 ring-1 ring-sky-200', dot: 'bg-sky-500' },
  RESOLVED: { label: 'Resolved', badge: 'bg-brand-50 text-brand-700 ring-1 ring-brand-200', dot: 'bg-brand-600' },
  CANCELLED: { label: 'Cancelled', badge: 'bg-slate-100 text-slate-600 ring-1 ring-slate-200', dot: 'bg-slate-400' },
};

/** Buttons for PATCH /api/sos/{id}/status, in the order they are shown. */
export const STATUS_ACTIONS = {
  ACKNOWLEDGED: { label: 'Acknowledge', className: 'btn-outline !border-sky-200 !text-sky-700 hover:!bg-sky-50' },
  RESOLVED: { label: 'Mark resolved', className: 'btn-primary' },
  CANCELLED: { label: 'Cancel request', className: 'btn-outline !text-slate-600' },
};

export const MAX_ACTIVE = 3;

/** Column lengths in SosRequest. */
export const LIMITS = { description: 1000, incidentAddress: 300, landmark: 150, contactPhone: 30, contactName: 100, note: 500 };

const PHONE_CHARS = /^[0-9+()\-\s.]*$/;

/** Client-side copy of the backend rules, so most mistakes show before the request is sent. */
export function validateSosForm(form, { requirePet = true } = {}) {
  const e = {};
  if (requirePet && !form.petId) e.petId = 'Please choose a pet';
  if (!form.assistanceType) e.assistanceType = 'Please choose the type of help needed';
  if (!form.description.trim()) e.description = 'Please describe what happened';
  else if (form.description.length > LIMITS.description) e.description = 'Description must be at most 1000 characters';
  if (!form.incidentAddress.trim()) e.incidentAddress = 'Incident address is required';
  else if (form.incidentAddress.length > LIMITS.incidentAddress) e.incidentAddress = 'Address must be at most 300 characters';
  if (form.landmark.length > LIMITS.landmark) e.landmark = 'Landmark must be at most 150 characters';
  const phone = form.contactPhone.trim();
  if (!phone) e.contactPhone = 'Contact phone is required';
  else if (!PHONE_CHARS.test(phone)) e.contactPhone = 'Phone may contain only digits, spaces, + - ( )';
  else if (phone.replace(/\D/g, '').length < 6 || phone.length > LIMITS.contactPhone) e.contactPhone = 'Enter a valid phone number';
  if (form.contactName.length > LIMITS.contactName) e.contactName = 'Contact name must be at most 100 characters';
  const hasLat = form.latitude !== '' && form.latitude != null;
  const hasLng = form.longitude !== '' && form.longitude != null;
  if (hasLat !== hasLng) e[hasLat ? 'longitude' : 'latitude'] = 'Give both latitude and longitude, or neither';
  if (hasLat && (Number.isNaN(Number(form.latitude)) || Math.abs(Number(form.latitude)) > 90)) {
    e.latitude = 'Latitude must be between -90 and 90';
  }
  if (hasLng && (Number.isNaN(Number(form.longitude)) || Math.abs(Number(form.longitude)) > 180)) {
    e.longitude = 'Longitude must be between -180 and 180';
  }
  return e;
}

export function round5(n) {
  return Math.round(n * 1e5) / 1e5;
}

/** Plain Google Maps link (no key) for a coordinate pair, or the address when there are no coordinates. */
export function mapsLink(sos) {
  const q = sos.latitude != null && sos.longitude != null ? `${sos.latitude},${sos.longitude}` : sos.incidentAddress;
  return `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(q)}`;
}

export function petLine(sos) {
  const parts = [sos.species, sos.breed, sos.ageYears != null ? `${sos.ageYears} yr${sos.ageYears === 1 ? '' : 's'}` : null];
  return parts.filter(Boolean).join(' · ');
}

// ---------- Community SOS board ----------

export const OFFER_STATUS_META = {
  PENDING: { label: 'Waiting for owner', badge: 'bg-sun-50 text-sun-600 ring-1 ring-amber-200' },
  ACCEPTED: { label: 'Accepted', badge: 'bg-brand-50 text-brand-700 ring-1 ring-brand-200' },
  DECLINED: { label: 'Not needed', badge: 'bg-slate-100 text-slate-600 ring-1 ring-slate-200' },
  WITHDRAWN: { label: 'Withdrawn', badge: 'bg-slate-100 text-slate-500 ring-1 ring-slate-200' },
};

export const OFFER_LIMITS = { message: 300, etaMin: 1, etaMax: 600, thankYou: 300 };

/** How often the board and the open detail pages refresh themselves. */
export const BOARD_REFRESH_MS = 30000;

export function etaLabel(minutes) {
  if (minutes == null) return null;
  if (minutes < 60) return `${minutes} min away`;
  const h = Math.floor(minutes / 60);
  const m = minutes % 60;
  return `${h} h${m ? ` ${m} min` : ''} away`;
}

/** Digits and + only, for tel: links. */
export function telHref(phone) {
  return `tel:${(phone || '').replace(/[^0-9+]/g, '')}`;
}

/** Client copy of the offer rules (both fields optional). */
export function validateOfferForm(form) {
  const e = {};
  if (form.message.length > OFFER_LIMITS.message) e.message = 'Message must be at most 300 characters';
  if (form.etaMinutes !== '') {
    const n = Number(form.etaMinutes);
    if (!Number.isInteger(n) || n < OFFER_LIMITS.etaMin || n > OFFER_LIMITS.etaMax) {
      e.etaMinutes = 'ETA must be between 1 and 600 minutes';
    }
  }
  return e;
}
