import Link from 'next/link';
import { ASSISTANCE_META } from '@/lib/sosFormat';
import { timeAgo } from '@/lib/format';
import { StatusBadge, UrgencyBadge } from '@/components/sos/SosBadges';

/** One request on the community board: only the public version (area, first name), never contact details. */
export default function SosBoardCard({ item }) {
  const type = ASSISTANCE_META[item.assistanceType] || ASSISTANCE_META.OTHER;
  const accent =
    item.urgency === 'CRITICAL' ? 'border-l-red-600' : item.urgency === 'HIGH' ? 'border-l-orange-400' : 'border-l-amber-300';

  return (
    <Link
      href={`/sos/board/${item.id}`}
      className={`card group flex h-full gap-3 border-l-4 p-4 transition hover:-translate-y-0.5 hover:shadow-md focus:outline-none focus-visible:ring-2 focus-visible:ring-red-500/40 ${accent}`}
    >
      <span aria-hidden className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-red-50 text-xl">
        {type.icon}
      </span>
      <div className="min-w-0 flex-1">
        <div className="flex flex-wrap items-center gap-1.5">
          <UrgencyBadge urgency={item.urgency} />
          {item.status !== 'OPEN' && <StatusBadge status={item.status} />}
          {item.offeredByMe && <span className="badge bg-brand-50 text-brand-700">You offered</span>}
          <span className="ml-auto text-[11px] text-slate-400" title={new Date(item.createdAt).toLocaleString()}>
            {timeAgo(item.createdAt)}
          </span>
        </div>
        <h3 className="mt-1 truncate font-bold text-slate-900 group-hover:text-red-700">
          {type.label} · {item.petName}
          <span className="font-normal text-slate-400"> ({item.species})</span>
        </h3>
        <p className="truncate text-sm text-slate-500">
          <span aria-hidden>📍</span> {item.area}
          <span className="text-slate-400"> · posted by {item.ownerFirstName}</span>
        </p>
        <p className="mt-1 line-clamp-2 text-xs text-slate-500">{item.description}</p>
        <p className="mt-2 text-xs font-semibold text-slate-600">
          {item.helpOnTheWay ? (
            <span className="text-brand-700">✅ Help is on the way</span>
          ) : item.offersCount === 0 ? (
            <span className="text-red-700">No offers yet</span>
          ) : (
            `${item.offersCount} offer${item.offersCount === 1 ? '' : 's'} of help`
          )}
        </p>
      </div>
    </Link>
  );
}
