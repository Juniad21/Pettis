// One of the owner's own requests.
// Feature: Emergency SOS.
import Link from 'next/link';
import { ASSISTANCE_META } from '@/features/sos/utils/sosFormat';
import { StatusBadge, UrgencyBadge } from '@/features/sos/components/SosBadges';
import Emoji from '@/components/ui/Emoji';
import DateTimeBadge from '@/components/ui/DateTimeBadge';

/** One SOS request in the list. The whole card links to the details page. */
export default function SosCard({ sos }) {
  const type = ASSISTANCE_META[sos.assistanceType] || ASSISTANCE_META.OTHER;
  const active = sos.status === 'OPEN' || sos.status === 'ACKNOWLEDGED';
  const accent = active && sos.urgency === 'CRITICAL' ? 'border-l-danger-600' : active ? 'border-l-accent-500' : 'border-l-slate-200';

  return (
    <Link
      href={`/sos/${sos.id}`}
      className={`card group flex gap-3 border-l-4 p-4 transition hover:-translate-y-0.5 hover:shadow-md focus:outline-none focus-visible:ring-2 focus-visible:ring-danger-500/40 ${accent} ${
        active ? '' : 'opacity-80'
      }`}
    >
      <span
        aria-hidden
        className={`flex h-11 w-11 shrink-0 items-center justify-center rounded-xl text-xl ${active ? 'bg-danger-50' : 'bg-slate-50'}`}
      >
        <Emoji name={type.icon} decorative />
      </span>
      <div className="min-w-0 flex-1">
        <div className="flex flex-wrap items-center gap-1.5">
          <UrgencyBadge urgency={sos.urgency} />
          <StatusBadge status={sos.status} />
          <DateTimeBadge value={sos.createdAt} className="ml-auto" />
        </div>
        <h3 className="mt-1 truncate font-bold text-brand-900 group-hover:text-danger-700">
          {type.label} · {sos.petName}
        </h3>
        <p className="truncate text-sm text-slate-600">
          <span aria-hidden><Emoji name="pin" decorative /></span> {sos.incidentAddress}
        </p>
        <p className="mt-1 line-clamp-2 text-sm text-slate-600">{sos.description}</p>
        {sos.responderFirstName && active ? (
          <p className="mt-2 text-sm font-semibold text-brand-700"><Emoji name="car" decorative /> Help is on the way from {sos.responderFirstName}</p>
        ) : sos.pendingOffersCount > 0 ? (
          <p className="mt-2 text-sm font-bold text-danger-700">
            <Emoji name="raised-hand" decorative /> {sos.pendingOffersCount} offer{sos.pendingOffersCount === 1 ? '' : 's'} of help waiting
          </p>
        ) : null}
      </div>
    </Link>
  );
}
