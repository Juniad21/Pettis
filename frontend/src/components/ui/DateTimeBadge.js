import { formatDay, formatTime, isDateOnly, isoValue, relativeTime, toDate } from '@/lib/dateFormat';
import Emoji from '@/components/ui/Emoji';

/**
 * Every date and time on the site: calendar icon + "Tue, 16 Dec", clock icon + "12:18 PM". Hover shows "in 2 hours".
 *   <DateTimeBadge value={booking.startAt} />            a list or a card
 *   <DateTimeBadge value={m.createdAt} variant="text" />  inside a sentence (no icons)
 * `column` gives it a fixed width, so dates line up in a list or a table.
 */
export default function DateTimeBadge({ value, variant = 'badge', column = false, dateOnly = false, fallback = 'Not set', className = '' }) {
  if (!toDate(value)) return <span className={className}>{fallback}</span>;
  const showTime = !dateOnly && !isDateOnly(value);
  const tooltip = relativeTime(value);

  if (variant === 'text') {
    return (
      <time dateTime={isoValue(value)} title={tooltip} className={`whitespace-nowrap ${className}`}>
        {formatDay(value)}
        {showTime && `, ${formatTime(value)}`}
      </time>
    );
  }
  return (
    <time
      dateTime={isoValue(value)}
      title={tooltip}
      className={`inline-flex flex-wrap items-center gap-x-3 gap-y-0.5 text-sm font-medium tabular-nums text-slate-700 ${column ? 'w-56 shrink-0' : ''} ${className}`}
    >
      <span className="inline-flex items-center gap-1.5 whitespace-nowrap">
        <Emoji name="calendar" size={16} decorative />
        {formatDay(value)}
      </span>
      {showTime && (
        <span className="inline-flex items-center gap-1.5 whitespace-nowrap">
          <Emoji name="clock" size={16} decorative />
          {formatTime(value)}
        </span>
      )}
    </time>
  );
}
