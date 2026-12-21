// One request on the community board.
// Feature: Emergency SOS.
import Link from 'next/link';
import { ASSISTANCE_META } from '@/features/sos/utils/sosFormat';
import { StatusBadge, UrgencyBadge } from '@/features/sos/components/SosBadges';
import Emoji from '@/components/ui/Emoji';
import DateTimeBadge from '@/components/ui/DateTimeBadge';

/** One request on the community board: only the public version (area, first name), never contact details. */
export default function SosBoardCard({ item }) {
  const type = ASSISTANCE_META[item.assistanceType] || ASSISTANCE_META.OTHER;
  const accent =
    item.urgency === 'CRITICAL' ? 'border-l-danger-600' : item.urgency === 'HIGH' ? 'border-l-accent-500' : 'border-l-sun-300';

  return (
    <Link
      href={`/sos/board/${item.id}`}
      className={`card group flex h-full gap-3 border-l-4 p-4 transition hover:-translate-y-0.5 hover:shadow-md focus:outline-none focus-visible:ring-2 focus-visible:ring-danger-500/40 ${accent}`}
    >
      <span aria-hidden className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-danger-50 text-xl">
        <Emoji name={type.icon} decorative />
      </span>
      <div className="min-w-0 flex-1">
        <div className="flex flex-wrap items-center gap-1.5">
          <UrgencyBadge urgency={item.urgency} />
          {item.status !== 'OPEN' && <StatusBadge status={item.status} />}
          {item.offeredByMe && <span className="badge bg-mint-100 text-brand-700">You offered</span>}
          <DateTimeBadge value={item.createdAt} className="ml-auto" />
        </div>
        <h3 className="mt-1 truncate font-bold text-brand-900 group-hover:text-danger-700">
          {type.label} · {item.petName}
          <span className="font-normal text-slate-600"> ({item.species})</span>
        </h3>
        <p className="truncate text-sm text-slate-600">
          <span aria-hidden><Emoji name="pin" decorative /></span> {item.area}
          <span className="text-slate-600"> · posted by {item.ownerFirstName}</span>
        </p>
        <p className="mt-1 line-clamp-2 text-sm text-slate-600">{item.description}</p>
        <p className="mt-2 text-sm font-semibold text-slate-600">
          {item.helpOnTheWay ? (
            <span className="text-brand-700"><Emoji name="check" decorative /> Help is on the way</span>
          ) : item.offersCount === 0 ? (
            <span className="text-danger-700">No offers yet</span>
          ) : (
            `${item.offersCount} offer${item.offersCount === 1 ? '' : 's'} of help`
          )}
        </p>
      </div>
    </Link>
  );
}
