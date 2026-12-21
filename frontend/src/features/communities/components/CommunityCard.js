// One community in the list.
// Feature: Communities.
import Link from 'next/link';
import { plural, topicMeta } from '@/features/communities/utils/communityFormat';
import TopicBadge from '@/features/communities/components/TopicBadge';
import Emoji from '@/components/ui/Emoji';

/** One community on the home page. The Join button works in place; the rest of the card opens the community. */
export default function CommunityCard({ community, onJoin, joining }) {
  const topic = topicMeta(community.topic);
  return (
    <div className="card card-link group relative flex h-full flex-col overflow-hidden p-4">
      <div aria-hidden="true" className={`relative -mx-4 -mt-4 mb-3 h-24 overflow-hidden ${topic.className}`}>
        <Emoji name={topic.icon} size={130} decorative className="absolute -bottom-9 right-3 transition duration-300 group-hover:-translate-y-2 group-hover:rotate-6" />
        <Emoji name="paw" size={40} decorative className="absolute left-4 top-4 opacity-30" />
      </div>
      <div className="flex items-start justify-between gap-2">
        <TopicBadge topic={community.topic} />
        {community.myRole === 'OWNER' && <span className="badge bg-brand-700 text-white">Owner</span>}
        {community.myRole === 'MODERATOR' && <span className="badge bg-mint-100 text-brand-700">Moderator</span>}
      </div>
      <h3 className="mt-2 font-bold text-brand-900 group-hover:text-brand-700">
        <Link
          href={`/communities/${community.id}`}
          className="after:absolute after:inset-0 after:rounded-2xl focus:outline-none focus-visible:after:ring-2 focus-visible:after:ring-brand-500/40"
        >
          {community.name}
        </Link>
      </h3>
      <p className="mt-1 line-clamp-3 flex-1 text-sm text-slate-600">
        {community.description || 'No description yet.'}
      </p>
      <div className="mt-3 flex items-center justify-between gap-2">
        <p className="text-sm text-slate-600">
          <span aria-hidden><Emoji name="people" decorative /></span> {plural(community.memberCount, 'member')} · {plural(community.threadCount, 'discussion')}
        </p>
        {community.joined ? (
          <span className="badge bg-mint-100 text-brand-700"><Emoji name="check" decorative /> Joined</span>
        ) : (
          <button
            type="button"
            className="btn-primary relative z-10"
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
