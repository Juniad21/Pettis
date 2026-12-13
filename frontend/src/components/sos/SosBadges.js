import { STATUS_META, URGENCY_META } from '@/lib/sosFormat';

export function UrgencyBadge({ urgency }) {
  const meta = URGENCY_META[urgency];
  if (!meta) return null;
  return (
    <span className={`badge ${meta.badge}`}>
      {urgency === 'CRITICAL' && (
        <span aria-hidden className="mr-1 inline-block h-1.5 w-1.5 animate-pulse rounded-full bg-white" />
      )}
      {meta.label}
    </span>
  );
}

export function StatusBadge({ status }) {
  const meta = STATUS_META[status];
  if (!meta) return null;
  return <span className={`badge ${meta.badge}`}>{meta.label}</span>;
}
