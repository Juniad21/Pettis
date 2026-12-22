import { formatDayTime, relativeTime } from '@/lib/dateFormat';

/** Plain-text date and time. On a page prefer <DateTimeBadge value={iso} />. */
export function formatDateTime(iso) {
  return iso ? formatDayTime(iso) : '';
}

export function timeAgo(iso) {
  return iso ? relativeTime(iso) : 'Never';
}

export function ageLabel(years) {
  if (years === null || years === undefined || years === '') return '';
  return Number(years) === 1 ? '1 year' : `${years} years`;
}
