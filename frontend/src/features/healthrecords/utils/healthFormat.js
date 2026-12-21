// Labels, limits and form checks for health entries.
// Feature: Health Records.
// Helpers for the health records pages (Stage 3). Plain dates come from the API as "YYYY-MM-DD".
// Date helpers are shared with the vaccination pages so both format dates the same way.
import { addDaysIso, formatDate, todayIso } from '@/features/vaccinations/utils/vaccineFormat';

export { addDaysIso, formatDate, todayIso };

/** Order of the tabs and of the type picker. */
export const RECORD_TYPES = ['MEDICAL_HISTORY', 'ALLERGY', 'TREATMENT', 'VET_VISIT'];

/** Label (singular), tab label (plural), icon and chip colours for each RecordType. */
export const TYPE_META = {
  MEDICAL_HISTORY: {
    label: 'Medical history',
    tab: 'Medical history',
    icon: 'stethoscope',
    chip: 'bg-info-50 text-info-700',
    dot: 'bg-info-600',
  },
  ALLERGY: { label: 'Allergy', tab: 'Allergies', icon: 'warning', chip: 'bg-danger-50 text-danger-700', dot: 'bg-danger-600' },
  TREATMENT: {
    label: 'Treatment',
    tab: 'Treatments',
    icon: 'pill',
    chip: 'bg-violet-50 text-violet-700',
    dot: 'bg-violet-500',
  },
  VET_VISIT: {
    label: 'Vet visit',
    tab: 'Vet visits',
    icon: 'hospital',
    chip: 'bg-mint-100 text-brand-700',
    dot: 'bg-brand-600',
  },
};

export const SEVERITIES = ['MILD', 'MODERATE', 'SEVERE'];

/** Allergy chips are always red; the shade gets stronger with severity. */
export const SEVERITY_META = {
  MILD: { label: 'Mild', icon: 'smile', hint: 'A little itching or upset', chip: 'bg-danger-50 text-danger-700 ring-1 ring-danger-100' },
  MODERATE: { label: 'Moderate', icon: 'warning', hint: 'Needs care', chip: 'bg-danger-100 text-danger-800 ring-1 ring-danger-100' },
  SEVERE: { label: 'Severe', icon: 'siren', hint: 'Dangerous', chip: 'bg-danger-600 text-white ring-1 ring-danger-700' },
};

export function severityLabel(severity) {
  return SEVERITY_META[severity]?.label || 'Severity not set';
}

/**
 * Optional fields shown for each type. The form also shows any other field that already has a value,
 * so switching type or editing an older record never hides (and silently drops) data.
 */
export const TYPE_FIELDS = {
  MEDICAL_HISTORY: ['diagnosis', 'vetName', 'clinicName'],
  ALLERGY: ['severity'],
  TREATMENT: ['treatment', 'medication', 'vetName', 'followUpDate'],
  VET_VISIT: ['vetName', 'clinicName', 'diagnosis', 'treatment', 'medication', 'followUpDate'],
};

/** Title placeholder per type, to hint what to write. */
export const TITLE_HINTS = {
  MEDICAL_HISTORY: 'Hip dysplasia screening',
  ALLERGY: 'Chicken protein allergy',
  TREATMENT: 'Ear infection treatment',
  VET_VISIT: 'Annual check-up',
};

/** Same limits as the backend DTO (HealthRecordRequest). */
export const LIMITS = {
  title: 120,
  details: 4000,
  vetName: 100,
  clinicName: 120,
  diagnosis: 500,
  treatment: 500,
  medication: 300,
};

export const ATTACHMENT_TYPES = ['application/pdf', 'image/jpeg', 'image/png'];
export const ATTACHMENT_ACCEPT = ATTACHMENT_TYPES.join(',');
export const MAX_ATTACHMENT_BYTES = 5 * 1024 * 1024;

/** Returns an error message for a file the backend would reject, or '' when it is fine. */
export function attachmentProblem(file) {
  if (!ATTACHMENT_TYPES.includes(file.type)) return 'Please choose a PDF, JPG or PNG file.';
  if (file.size > MAX_ATTACHMENT_BYTES) return 'File is too large. Maximum size is 5 MB.';
  return '';
}

/** Attachment URLs from the API end in .pdf for PDFs; anything else is an image. */
export function isPdfUrl(url) {
  return /\.pdf($|[?#])/i.test(url || '');
}

/**
 * The same cross-field rules as HealthRecordService.validate, run before submitting.
 * Returns { field: message }; empty when the form looks valid.
 */
export function validateHealthForm(form, today = todayIso()) {
  const errors = {};
  if (!form.petId) errors.petId = 'Please choose a pet';
  if (!form.type) errors.type = 'Please choose a record type';
  if (!form.title.trim()) errors.title = 'Title is required';
  else if (form.title.trim().length > LIMITS.title) errors.title = `Title must be at most ${LIMITS.title} characters`;
  if (!form.recordDate) errors.recordDate = 'Record date is required';
  else if (form.recordDate > today) errors.recordDate = 'Record date cannot be in the future';
  if (form.followUpDate && form.recordDate && form.followUpDate < form.recordDate) {
    errors.followUpDate = 'Follow-up date cannot be before the record date';
  }
  if (form.type === 'ALLERGY' && !form.severity) errors.severity = 'Please choose how severe the allergy is';
  return errors;
}

/** "Follow-up today", "Follow-up tomorrow", "Follow-up in 7 days", "Follow-up was 3 days ago". */
export function followUpLabel(days) {
  if (days === null || days === undefined) return '';
  if (days === 0) return 'Follow-up today';
  if (days === 1) return 'Follow-up tomorrow';
  if (days > 1) return `Follow-up in ${days} days`;
  return days === -1 ? 'Follow-up was yesterday' : `Follow-up was ${-days} days ago`;
}

/** Whole days from today (browser date) to a "YYYY-MM-DD" date; negative when it has passed. */
export function daysFromToday(iso) {
  const [y, m, d] = String(iso || '').split('-').map(Number);
  if (!y || !m || !d) return null;
  const now = new Date();
  // Date.UTC on both sides so a daylight-saving change can't make it off by one
  return Math.round((Date.UTC(y, m - 1, d) - Date.UTC(now.getFullYear(), now.getMonth(), now.getDate())) / 86400000);
}

/** "March 2026" heading for the timeline groups. */
export function monthLabel(iso) {
  if (!iso) return '';
  const [y, m] = String(iso).split('-').map(Number);
  if (!y || !m) return '';
  return new Date(y, m - 1, 1).toLocaleDateString(undefined, { month: 'long', year: 'numeric' });
}
