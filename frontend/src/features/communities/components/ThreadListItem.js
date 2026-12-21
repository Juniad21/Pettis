// One discussion in the list.
// Feature: Communities.
import Link from 'next/link';
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import UserAvatar from '@/components/ui/UserAvatar';
import Emoji from '@/components/ui/Emoji';

export default function ThreadListItem({ thread }) {
  return (
    <Link
      href={`/communities/threads/${thread.id}`}
      className={`card group flex gap-3 p-4 transition hover:-translate-y-0.5 hover:shadow-md focus:outline-none focus-visible:ring-2 focus-visible:ring-brand-500/40 ${
        thread.pinned ? 'border-l-4 border-l-brand-500' : ''
      }`}
    >
      <UserAvatar user={thread.author} />
      <div className="min-w-0 flex-1">
        <div className="flex flex-wrap items-center gap-1.5">
          {thread.pinned && <span className="badge bg-mint-100 text-brand-700"><Emoji name="push-pin" decorative /> Pinned</span>}
          {thread.locked && (
            <span className="badge bg-slate-100 text-slate-600" title="Locked: no new replies">
              <Emoji name="lock" decorative /> Locked
            </span>
          )}
        </div>
        <h3 className="mt-0.5 truncate font-bold text-brand-900 group-hover:text-brand-700">{thread.title}</h3>
        <p className="line-clamp-2 text-sm text-slate-600">{thread.excerpt}</p>
        <p className="mt-1.5 text-sm text-slate-600">
          {thread.author?.displayName || 'Former member'}, {thread.replyCount} {thread.replyCount === 1 ? 'reply' : 'replies'}, last
          active <DateTimeBadge value={thread.lastActivityAt} variant="text" />
        </p>
      </div>
    </Link>
  );
}
