/**
 * The one way Pettis writes dates and times: "Tue, 16 Dec" and "12:18 PM", in the local time of the reader.
 * The year is added only when it is not this year. Show them with <DateTimeBadge value={...} />.
 */
const DATE_ONLY = /^\d{4}-\d{2}-\d{2}$/;

/** A Date from an ISO text, a plain "2026-12-16" (kept on that day everywhere), a number or a Date. Else null. */
export function toDate(value) {
  if (value === null || value === undefined || value === '') return null;
  const date = DATE_ONLY.test(value) ? new Date(`${value}T00:00:00`) : new Date(value);
  return Number.isNaN(date.getTime()) ? null : date;
}

export function isDateOnly(value) {
  return DATE_ONLY.test(value);
}

/** "Tue, 16 Dec" */
export function formatDay(value) {
  const date = toDate(value);
  if (!date) return '';
  const weekday = date.toLocaleDateString('en-GB', { weekday: 'short' });
  const month = date.toLocaleDateString('en-GB', { month: 'short' }).slice(0, 3);
  const year = date.getFullYear() === new Date().getFullYear() ? '' : ` ${date.getFullYear()}`;
  return `${weekday}, ${date.getDate()} ${month}${year}`;
}

/** "12:18 PM" */
export function formatTime(value) {
  const date = toDate(value);
  return date ? date.toLocaleTimeString('en-US', { hour: 'numeric', minute: '2-digit', hour12: true }) : '';
}

/** "Tue, 16 Dec, 12:18 PM" for places that can only hold text. */
export function formatDayTime(value) {
  if (isDateOnly(value)) return formatDay(value);
  return [formatDay(value), formatTime(value)].filter(Boolean).join(', ');
}

/** "in 2 hours", "3 days ago", "just now" */
export function relativeTime(value) {
  const date = toDate(value);
  if (!date) return '';
  const seconds = Math.round((date.getTime() - Date.now()) / 1000);
  const past = seconds < 0;
  const size = Math.abs(seconds);
  if (size < 60) return past ? 'just now' : 'in a moment';
  const [count, unit] = [
    [Math.round(size / 60), 'minute'],
    [Math.round(size / 3600), 'hour'],
    [Math.round(size / 86400), 'day'],
    [Math.round(size / 2629800), 'month'],
    [Math.round(size / 31557600), 'year'],
  ].filter(([n], i) => i === 0 || n >= 1).pop();
  const text = `${count} ${unit}${count === 1 ? '' : 's'}`;
  return past ? `${text} ago` : `in ${text}`;
}

/** The machine-readable value for <time dateTime="...">. */
export function isoValue(value) {
  if (isDateOnly(value)) return value;
  return toDate(value)?.toISOString() || undefined;
}
