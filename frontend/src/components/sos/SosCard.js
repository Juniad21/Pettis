import Link from 'next/link';
import { ASSISTANCE_META } from '@/lib/sosFormat';
import { timeAgo } from '@/lib/format';
import { StatusBadge, UrgencyBadge } from '@/components/sos/SosBadges';

/** One SOS request in the list. The whole card links to the details page. */
export default function SosCard({ sos }) {
  const type = ASSISTANCE_META[sos.assistanceType] || ASSISTANCE_META.OTHER;
  const active = sos.status === 'OPEN' || sos.status === 'ACKNOWLEDGED';
  const accent = active && sos.urgency === 'CRITICAL' ? 'border-l-red-600' : active ? 'border-l-orange-400' : 'border-l-slate-200';

  return (
    <Link
      href={`/sos/${sos.id}`}
      className={`card group flex gap-3 border-l-4 p-4 transition hover:-translate-y-0.5 hover:shadow-md focus:outline-none focus-visible:ring-2 focus-visible:ring-red-500/40 ${accent} ${
        active ? '' : 'opacity-80'
      }`}
    >
      <span
        aria-hidden
        className={`flex h-11 w-11 shrink-0 items-center justify-center rounded-xl text-xl ${active ? 'bg-red-50' : 'bg-slate-50'}`}
      >
        {type.icon}
      </span>
      <div className="min-w-0 flex-1">
        <div className="flex flex-wrap items-center gap-1.5">
          <UrgencyBadge urgency={sos.urgency} />
          <StatusBadge status={sos.status} />
          <span className="ml-auto text-[11px] text-slate-400" title={new Date(sos.createdAt).toLocaleString()}>
            {timeAgo(sos.createdAt)}
          </span>
        </div>
        <h3 className="mt-1 truncate font-bold text-slate-900 group-hover:text-red-700">
          {type.label} · {sos.petName}
        </h3>
        <p className="truncate text-sm text-slate-500">
          <span aria-hidden>📍</span> {sos.incidentAddress}
        </p>
        <p className="mt-1 line-clamp-2 text-xs text-slate-500">{sos.description}</p>
        {sos.responderFirstName && active ? (
          <p className="mt-2 text-xs font-semibold text-brand-700">🚗 Help is on the way from {sos.responderFirstName}</p>
        ) : sos.pendingOffersCount > 0 ? (
          <p className="mt-2 text-xs font-bold text-red-700">
            🙋 {sos.pendingOffersCount} offer{sos.pendingOffersCount === 1 ? '' : 's'} of help waiting
          </p>
        ) : null}
      </div>
    </Link>
  );
}
