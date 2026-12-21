// Right column of the social space: people online, group chats and communities to join.
// Feature: Communities.
'use client';

import Link from 'next/link';
import { useState } from 'react';
import Emoji from '@/components/ui/Emoji';
import UserAvatar from '@/components/ui/UserAvatar';
import { plural, topicMeta } from '@/features/communities/utils/communityFormat';
import { useSocial } from '@/features/communities/hooks/SocialHub';
import { ConnectionBadge } from '@/features/notifications/components/NotificationBell';

const SHOWN = 7;

function Panel({ title, side, children }) {
  return (
    <section aria-label={title} className="card p-3">
      <div className="flex items-center justify-between px-2 pb-1">
        <h2 className="text-base font-extrabold text-brand-900">{title}</h2>
        {side}
      </div>
      {children}
    </section>
  );
}

/** One person or group. A click opens the chat in a small window, without leaving the page. */
function ChatRow({ picture, name, text, unread, onClick }) {
  return (
    <li>
      <button type="button" onClick={onClick} className="flex min-h-[52px] w-full items-center gap-3 rounded-xl px-2 py-1.5 text-left transition hover:bg-mint-100">
        {picture}
        <span className="min-w-0 flex-1">
          <span className={`block truncate text-sm ${unread ? 'font-extrabold text-slate-900' : 'font-bold text-slate-800'}`}>{name}</span>
          <span className="block truncate text-sm text-slate-600">{text}</span>
        </span>
        {unread > 0 && (
          <span className="h-3 w-3 shrink-0 rounded-full bg-danger-600" role="img" aria-label={`${unread} unread`} />
        )}
      </button>
    </li>
  );
}

function Suggestion({ community, onJoin }) {
  const [state, setState] = useState({ busy: false, error: '' });
  const topic = topicMeta(community.topic);

  async function join() {
    setState({ busy: true, error: '' });
    try {
      await onJoin(community); // the row disappears once the server says yes
    } catch (e) {
      setState({ busy: false, error: e.message });
    }
  }

  return (
    <li className="px-2 py-1.5">
      <div className="flex items-center gap-3">
        <span aria-hidden="true" className={`flex h-11 w-11 shrink-0 items-center justify-center rounded-xl ${topic.className}`}>
          <Emoji name={topic.icon} size={24} decorative />
        </span>
        <span className="min-w-0 flex-1">
          <Link href={`/communities/${community.id}`} className="block truncate text-sm font-bold text-slate-800 hover:underline">
            {community.name}
          </Link>
          <span className="block text-sm text-slate-600">{plural(community.memberCount, 'member')}</span>
        </span>
        <button type="button" onClick={join} disabled={state.busy} aria-label={`Join ${community.name}`} className="btn-outline">
          {state.busy ? 'Joining' : 'Join'}
        </button>
      </div>
      {state.error && <p role="alert" className="mt-1 text-sm text-danger-700">{state.error}</p>}
    </li>
  );
}

export default function SocialSidebar() {
  const { ready, contacts, rooms, suggested, join, openChat } = useSocial();

  return (
    <div className="sticky top-20 hidden max-h-[calc(100vh-6rem)] space-y-4 overflow-y-auto 2xl:block">
      <Panel title="Contacts" side={<ConnectionBadge />}>
        {ready && contacts.length === 0 ? (
          <p className="px-2 py-3 text-sm text-slate-600">People you chat with appear here. Open a community and say hello to a member.</p>
        ) : (
          <ul>
            {contacts.slice(0, SHOWN).map((c) => (
              <ChatRow
                key={c.id}
                name={c.otherUser.displayName}
                text={c.online ? 'Online now' : c.lastMessage || 'Say hello'}
                unread={c.unreadCount}
                onClick={() => openChat({ kind: 'dm', id: c.id, name: c.otherUser.displayName, person: c.otherUser })}
                picture={
                  <span className="relative">
                    <UserAvatar user={c.otherUser} />
                    {c.online && <span aria-hidden="true" className="absolute bottom-0 right-0 h-3 w-3 rounded-full bg-brand-500 ring-2 ring-white" />}
                  </span>
                }
              />
            ))}
          </ul>
        )}
      </Panel>

      {rooms.length > 0 && (
        <Panel title="Group chats">
          <ul>
            {rooms.slice(0, SHOWN).map((r) => (
              <ChatRow
                key={r.communityId}
                name={r.name}
                text={r.lastMessage || 'No messages yet'}
                unread={r.unreadCount}
                onClick={() => openChat({ kind: 'room', id: r.communityId, name: r.name, topic: r.topic })}
                picture={
                  <span aria-hidden="true" className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-mint-100">
                    <Emoji name={topicMeta(r.topic).icon} size={22} decorative />
                  </span>
                }
              />
            ))}
          </ul>
        </Panel>
      )}

      {suggested.length > 0 && (
        <Panel title="You may like">
          <ul>
            {suggested.map((c) => (
              <Suggestion key={c.id} community={c} onJoin={join} />
            ))}
          </ul>
        </Panel>
      )}
    </div>
  );
}
