// Labels and date helpers for vaccines.
// Feature: Vaccinations and reminders.
// Helpers for the vaccination pages (Stage 2). Plain dates come from the API as "YYYY-MM-DD".

import { formatDay } from '@/lib/dateFormat';

/** Parses "YYYY-MM-DD" as a local calendar date (new Date(iso) would shift it by the UTC offset). */
export function parseLocalDate(iso) {
  const [y, m, d] = String(iso).slice(0, 10).split('-').map(Number);
  if (!y || !m || !d) return null;
  return new Date(y, m - 1, d);
}

/** "2026-03-15" -> "Sun, 15 Mar". Empty string for no date. */
export const formatDate = formatDay;

/** Today's local date as "YYYY-MM-DD" (for <input type="date"> min/max). */
export function todayIso() {
  return toIso(new Date());
}

/** Adds (or subtracts) whole days to a "YYYY-MM-DD" date. */
export function addDaysIso(iso, days) {
  const date = parseLocalDate(iso);
  if (!date) return '';
  date.setDate(date.getDate() + days);
  return toIso(date);
}

function toIso(date) {
  const pad = (n) => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

/** "Due today", "Due tomorrow", "Due in 7 days", "Overdue by 3 days". */
export function dueInLabel(days) {
  if (days === null || days === undefined) return 'No due date';
  if (days === 0) return 'Due today';
  if (days === 1) return 'Due tomorrow';
  if (days > 1) return `Due in ${days} days`;
  return days === -1 ? 'Overdue by 1 day' : `Overdue by ${-days} days`;
}

/** Chip text and colours for a DueStatus from the API. */
export const DUE_CHIPS = {
  OVERDUE: { label: 'Overdue', className: 'bg-danger-50 text-danger-700' },
  DUE_SOON: { label: 'Due soon', className: 'bg-sun-50 text-sun-600' },
  UPCOMING: { label: 'Upcoming', className: 'bg-mint-100 text-brand-700' },
};

const PROVIDER_NAMES = { brevo: 'Brevo', resend: 'Resend', sendgrid: 'SendGrid', smtp: 'your mail server' };

export function providerName(provider) {
  if (!provider) return 'Email';
  return PROVIDER_NAMES[provider] || provider.charAt(0).toUpperCase() + provider.slice(1);
}

export const VACCINE_SUGGESTIONS = ['Rabies', 'DHPP', 'FVRCP', 'Bordetella', 'Leptospirosis', 'Feline Leukemia'];

export const REMINDER_DAY_OPTIONS = [1, 3, 7, 14, 30];
