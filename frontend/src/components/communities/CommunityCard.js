import Link from 'next/link';
import { plural } from '@/lib/communityFormat';
import TopicBadge from '@/components/communities/TopicBadge';

/** One community on the home page. The Join button works in place; the rest of the card opens the community. */
export default function CommunityCard({ community, onJoin, joining }) {
  return (
    <div className="card group relative flex h-full flex-col p-4 transition hover:-translate-y-0.5 hover:shadow-md">
      <div className="flex items-start justify-between gap-2">
        <TopicBadge topic={community.topic} />
        {community.myRole === 'OWNER' && <span className="badge bg-brand-700 text-white">Owner</span>}
        {community.myRole === 'MODERATOR' && <span className="badge bg-brand-50 text-brand-700">Moderator</span>}
      </div>
      <h3 className="mt-2 font-bold text-slate-900 group-hover:text-brand-700">
        <Link
          href={`/communities/${community.id}`}
          className="after:absolute after:inset-0 after:rounded-2xl focus:outline-none focus-visible:after:ring-2 focus-visible:after:ring-brand-500/40"
        >
          {community.name}
        </Link>
      </h3>
      <p className="mt-1 line-clamp-3 flex-1 text-sm text-slate-500">
        {community.description || 'No description yet.'}
      </p>
      <div className="mt-3 flex items-center justify-between gap-2">
        <p className="text-xs text-slate-500">
          <span aria-hidden>👥</span> {plural(community.memberCount, 'member')} · {plural(community.threadCount, 'discussion')}
        </p>
        {community.joined ? (
          <span className="badge bg-brand-50 text-brand-700">✓ Joined</span>
        ) : (
          <button
            type="button"
            className="btn-primary relative z-10 !px-3 !py-1.5 text-xs"
            onClick={() => onJoin(community)}
            disabled={joining}
            aria-label={`Join ${community.name}`}
          >
            {joining ? 'Joining…' : 'Join'}
          </button>
        )}
      </div>
    </div>
  );
}
