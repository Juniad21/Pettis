import { OFFER_STATUS_META } from '@/lib/sosFormat';

export default function OfferStatusBadge({ status }) {
  const meta = OFFER_STATUS_META[status];
  if (!meta) return null;
  return <span className={`badge ${meta.badge}`}>{meta.label}</span>;
}
