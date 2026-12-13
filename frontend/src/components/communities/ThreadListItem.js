import Link from 'next/link';
import { timeAgo } from '@/lib/format';
import UserAvatar from '@/components/communities/UserAvatar';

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
          {thread.pinned && <span className="badge bg-brand-50 text-brand-700">📌 Pinned</span>}
          {thread.locked && (
            <span className="badge bg-slate-100 text-slate-600" title="Locked: no new replies">
              🔒 Locked
            </span>
          )}
        </div>
        <h3 className="mt-0.5 truncate font-bold text-slate-900 group-hover:text-brand-700">{thread.title}</h3>
        <p className="line-clamp-2 text-sm text-slate-500">{thread.excerpt}</p>
        <p className="mt-1.5 text-xs text-slate-400">
          {thread.author?.displayName || 'Former member'} · {thread.replyCount} {thread.replyCount === 1 ? 'reply' : 'replies'} ·
          <span title={new Date(thread.lastActivityAt).toLocaleString()}> active {timeAgo(thread.lastActivityAt).toLowerCase()}</span>
        </p>
      </div>
    </Link>
  );
}
