// Label of a help offer.
// Feature: Emergency SOS.
import { OFFER_STATUS_META } from '@/features/sos/utils/sosFormat';

export default function OfferStatusBadge({ status }) {
  const meta = OFFER_STATUS_META[status];
  if (!meta) return null;
  return <span className={`badge ${meta.badge}`}>{meta.label}</span>;
}
