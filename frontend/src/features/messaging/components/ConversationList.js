// The list of direct chats.
// Feature: Messages and group chat.
import UserAvatar from '@/components/ui/UserAvatar';
import DateTimeBadge from '@/components/ui/DateTimeBadge';

/** Left column of the messenger: newest first, unread badges, the last message preview and a green dot when online. */
export default function ConversationList({ conversations, activeId, onOpen, online = {} }) {
  return (
    <ul className="divide-y divide-slate-100" aria-label="Conversations">
      {conversations.map((c) => {
        const active = c.id === activeId;
        const unread = c.unreadCount > 0 && !active;
        return (
          <li key={c.id}>
            <button
              type="button"
              onClick={() => onOpen(c.id)}
              aria-current={active ? 'true' : undefined}
              className={`flex w-full items-center gap-3 px-3 py-3 text-left transition focus:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-brand-500/40 ${
                active ? 'bg-mint-100' : 'hover:bg-slate-50'
              }`}
            >
              <span className="relative">
                <UserAvatar user={c.otherUser} />
                {online[c.otherUser.id] && (
                  <span
                    className="absolute bottom-0 right-0 h-3 w-3 rounded-full bg-brand-600 ring-2 ring-white"
                    aria-label="Online"
                    title="Online"
                  />
                )}
              </span>
              <span className="min-w-0 flex-1">
                <span className="flex items-baseline justify-between gap-2">
                  <span className={`truncate text-sm ${unread ? 'font-extrabold text-slate-900' : 'font-semibold text-slate-800'}`}>
                    {c.otherUser.displayName}
                  </span>
                  <span className="shrink-0 text-sm text-slate-600"><DateTimeBadge value={c.lastMessageAt || c.createdAt} variant="text" /></span>
                </span>
                <span className="flex items-center justify-between gap-2">
                  <span className={`truncate text-sm ${unread ? 'font-semibold text-slate-700' : 'text-slate-600'}`}>
                    {c.blockedByMe ? (
                      <span className="italic text-slate-600">Blocked</span>
                    ) : c.lastMessage ? (
                      `${c.lastMessageMine ? 'You: ' : ''}${c.lastMessage}`
                    ) : (
                      <span className="italic text-slate-600">No messages yet</span>
                    )}
                  </span>
                  {unread && (
                    <span
                      className="min-w-[1.25rem] shrink-0 rounded-full bg-brand-700 px-1.5 text-center text-xs font-bold text-white"
                      aria-label={`${c.unreadCount} unread`}
                    >
                      {c.unreadCount > 99 ? '99+' : c.unreadCount}
                    </span>
                  )}
                </span>
              </span>
            </button>
          </li>
        );
      })}
    </ul>
  );
}
