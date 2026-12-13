'use client';

import { Suspense, useCallback, useEffect, useMemo, useState } from 'react';
import Link from 'next/link';
import { useRouter, useSearchParams } from 'next/navigation';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import { chatTime, topicMeta } from '@/lib/communityFormat';
import { useMessenger, useMessengerEvents } from '@/lib/messenger/MessengerContext';
import ConversationList from '@/components/communities/ConversationList';
import NewMessageDialog from '@/components/communities/NewMessageDialog';
import UserAvatar from '@/components/communities/UserAvatar';
import ChatPanel from '@/components/messenger/ChatPanel';
import Spinner from '@/components/Spinner';

/** Group chats the user belongs to (from the overview), newest activity first. */
function RoomList({ rooms, activeId, onOpen }) {
  return (
    <ul className="divide-y divide-slate-100" aria-label="Group chats">
      {rooms.map((r) => {
        const active = r.communityId === activeId;
        const unread = r.unreadCount > 0 && !active;
        const meta = topicMeta(r.topic);
        return (
          <li key={r.communityId}>
            <button
              type="button"
              onClick={() => onOpen(r.communityId)}
              aria-current={active ? 'true' : undefined}
              className={`flex w-full items-center gap-3 px-3 py-3 text-left transition focus:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-brand-500/40 ${
                active ? 'bg-brand-50' : 'hover:bg-slate-50'
              }`}
            >
              <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-slate-100 text-xl" aria-hidden>
                {meta?.icon || '👥'}
              </span>
              <span className="min-w-0 flex-1">
                <span className="flex items-baseline justify-between gap-2">
                  <span className={`truncate text-sm ${unread ? 'font-extrabold text-slate-900' : 'font-semibold text-slate-800'}`}>
                    {r.name}
                  </span>
                  {r.lastMessageAt && <span className="shrink-0 text-[11px] text-slate-400">{chatTime(r.lastMessageAt)}</span>}
                </span>
                <span className="flex items-center justify-between gap-2">
                  <span className={`truncate text-xs ${unread ? 'font-semibold text-slate-700' : 'text-slate-500'}`}>
                    {r.lastMessage ? (
                      `${r.lastSender ? `${r.lastSender.displayName}: ` : ''}${r.lastMessage}`
                    ) : (
                      <span className="italic text-slate-400">No messages yet</span>
                    )}
                  </span>
                  {unread && (
                    <span
                      className="min-w-[1.25rem] shrink-0 rounded-full bg-brand-700 px-1.5 text-center text-[11px] font-bold text-white"
                      aria-label={`${r.unreadCount} unread`}
                    >
                      {r.unreadCount > 99 ? '99+' : r.unreadCount}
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

function MessagesInner() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const { user } = useAuth();
  const { online: liveOnline, refreshOverview } = useMessenger();
  const conversationId = Number(searchParams.get('c')) || null;
  const roomId = Number(searchParams.get('room')) || null;
  const [tab, setTab] = useState(roomId ? 'groups' : 'chats');

  const [overview, setOverview] = useState(null);
  const [listError, setListError] = useState('');
  const [presence, setPresence] = useState({});
  const [menuOpen, setMenuOpen] = useState(false);
  const [newOpen, setNewOpen] = useState(false);
  const [blockError, setBlockError] = useState('');

  const load = useCallback(async () => {
    const o = await refreshOverview();
    if (o) {
      setOverview(o);
      setListError('');
    } else {
      setListError('Could not load your chats. Is the backend running?');
    }
    return o;
  }, [refreshOverview]);

  useEffect(() => {
    load();
    api('/api/presence')
      .then((list) => setPresence(Object.fromEntries(list.map((p) => [p.userId, p.online]))))
      .catch(() => {});
  }, [load]);

  useEffect(() => {
    if (roomId) setTab('groups');
    else if (conversationId) setTab('chats');
  }, [roomId, conversationId]);

  // Sidebars follow new messages, reads, the 5 s poll and reconnects
  useMessengerEvents((e) => {
    if (['dm.message', 'dm.update', 'dm.read', 'room.message', 'poll', 'reconnected'].includes(e.type)) load();
  });

  const online = useMemo(() => ({ ...presence, ...liveOnline }), [presence, liveOnline]);
  const conversations = overview?.conversations || null;
  const rooms = overview?.rooms || null;
  const active = conversations?.find((c) => c.id === conversationId) || null;
  const activeRoom = rooms?.find((r) => r.communityId === roomId) || null;

  // A ?c= link to a conversation that is not in the list yet (just started elsewhere): reload the list once.
  useEffect(() => {
    if (conversationId && conversations && !active) load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [conversationId, Boolean(active)]);

  // Opened chats show no unread badge
  const shownConversations = conversations?.map((c) => (c.id === conversationId ? { ...c, unreadCount: 0 } : c));

  function openConversation(id) {
    setMenuOpen(false);
    setBlockError('');
    router.replace(`/communities/messages?c=${id}`, { scroll: false });
  }

  function openRoom(id) {
    router.replace(`/communities/messages?room=${id}`, { scroll: false });
  }

  function closeChat() {
    router.replace('/communities/messages', { scroll: false });
  }

  async function setBlocked(block) {
    if (!active) return;
    const name = active.otherUser.displayName;
    if (block && !window.confirm(`Block ${name}? They will not be able to send you messages. They are not told.`)) return;
    setMenuOpen(false);
    try {
      await api(`/api/messages/block/${active.otherUser.id}`, { method: block ? 'POST' : 'DELETE' });
      setBlockError('');
      load();
    } catch (e) {
      setBlockError(e.message);
    }
  }

  async function startWith(person) {
    const c = await api('/api/messages/conversations', { method: 'POST', body: { userId: person.id } });
    setOverview((o) => (o && !o.conversations.some((x) => x.id === c.id) ? { ...o, conversations: [c, ...o.conversations] } : o));
    setNewOpen(false);
    setTab('chats');
    openConversation(c.id);
  }

  const chatOpen = Boolean(conversationId || roomId);
  const otherOnline = active && online[active.otherUser.id];

  const dmHeader = (
    <header className="relative flex items-center gap-3 border-b border-slate-100 bg-white px-3 py-2">
      <button
        type="button"
        className="rounded-lg px-2 py-1 text-lg text-slate-500 hover:bg-slate-100 md:hidden"
        onClick={closeChat}
        aria-label="Back to chats"
      >
        ←
      </button>
      {active ? (
        <span className="relative">
          <UserAvatar user={active.otherUser} size="sm" />
          {otherOnline && <span className="absolute bottom-0 right-0 h-2.5 w-2.5 rounded-full bg-emerald-500 ring-2 ring-white" />}
        </span>
      ) : null}
      <div className="min-w-0 flex-1">
        <p className="truncate font-bold text-slate-900">{active?.otherUser.displayName || 'Conversation'}</p>
        <p className="text-[11px] text-slate-400">
          {active?.blockedByMe ? 'You blocked this person' : otherOnline ? 'Online' : active ? 'Offline' : ''}
        </p>
      </div>
      {active && (
        <div className="relative">
          <button
            type="button"
            className="rounded-lg px-2 py-1 text-lg text-slate-500 hover:bg-slate-100"
            aria-haspopup="menu"
            aria-expanded={menuOpen}
            aria-label="Chat options"
            onClick={() => setMenuOpen((o) => !o)}
          >
            ⋯
          </button>
          {menuOpen && (
            <div role="menu" className="card absolute right-0 top-full z-10 mt-1 w-48 p-1">
              <button
                type="button"
                role="menuitem"
                className={`w-full rounded-lg px-3 py-2 text-left text-sm font-semibold hover:bg-slate-50 ${
                  active.blockedByMe ? 'text-brand-700' : 'text-red-600'
                }`}
                onClick={() => setBlocked(!active.blockedByMe)}
              >
                {active.blockedByMe ? `Unblock ${active.otherUser.displayName}` : `Block ${active.otherUser.displayName}`}
              </button>
            </div>
          )}
        </div>
      )}
      {blockError && (
        <p className="absolute left-3 right-3 top-full z-10 mt-1 rounded-lg bg-red-50 px-3 py-2 text-xs text-red-700">{blockError}</p>
      )}
    </header>
  );

  const roomHeader = (
    <header className="flex items-center gap-3 border-b border-slate-100 bg-white px-3 py-2">
      <button
        type="button"
        className="rounded-lg px-2 py-1 text-lg text-slate-500 hover:bg-slate-100 md:hidden"
        onClick={closeChat}
        aria-label="Back to group chats"
      >
        ←
      </button>
      <span className="flex h-8 w-8 items-center justify-center rounded-full bg-slate-100 text-lg" aria-hidden>
        {topicMeta(activeRoom?.topic)?.icon || '👥'}
      </span>
      <div className="min-w-0 flex-1">
        <p className="truncate font-bold text-slate-900">{activeRoom?.name || 'Group chat'}</p>
        <p className="text-[11px] text-slate-400">Community group chat</p>
      </div>
      <Link href={`/communities/${roomId}`} className="btn-outline !py-1 text-xs">
        Open community
      </Link>
    </header>
  );

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <span className="badge bg-brand-50 text-brand-700">Module 2 · Community</span>
          <h1 className="mt-2 text-3xl font-extrabold text-slate-900">Messages</h1>
          <p className="text-sm text-slate-500">Private chats and community group chats. Only display names are shared.</p>
        </div>
        <button type="button" className="btn-primary" onClick={() => setNewOpen(true)}>
          ✉️ New message
        </button>
      </div>

      <section className="card grid h-[75vh] min-h-[460px] overflow-hidden p-0 md:grid-cols-[320px_1fr]">
        {/* left: chats and groups */}
        <div className={`min-h-0 flex-col border-r border-slate-100 ${chatOpen ? 'hidden md:flex' : 'flex'}`}>
          <div role="tablist" className="flex gap-1 border-b border-slate-100 p-2">
            {[
              { key: 'chats', label: 'Chats', count: overview?.directUnread },
              { key: 'groups', label: 'Groups', count: overview?.roomUnread },
            ].map((t) => (
              <button
                key={t.key}
                type="button"
                role="tab"
                aria-selected={tab === t.key}
                onClick={() => setTab(t.key)}
                className={`flex flex-1 items-center justify-center gap-1.5 rounded-lg px-3 py-1.5 text-sm font-semibold ${
                  tab === t.key ? 'bg-brand-700 text-white' : 'text-slate-600 hover:bg-slate-100'
                }`}
              >
                {t.label}
                {t.count > 0 && (
                  <span
                    className={`min-w-[1.1rem] rounded-full px-1 text-[10px] font-bold leading-[1.1rem] ${
                      tab === t.key ? 'bg-white text-brand-800' : 'bg-red-600 text-white'
                    }`}
                  >
                    {t.count > 99 ? '99+' : t.count}
                  </span>
                )}
              </button>
            ))}
          </div>
          <div className="min-h-0 flex-1 overflow-y-auto">
            {overview === null ? (
              listError ? (
                <div className="p-4 text-sm text-red-700">
                  {listError}{' '}
                  <button type="button" className="font-semibold underline" onClick={load}>
                    Try again
                  </button>
                </div>
              ) : (
                <Spinner />
              )
            ) : tab === 'chats' ? (
              shownConversations.length === 0 ? (
                <div className="flex flex-col items-center gap-2 px-4 py-10 text-center">
                  <span className="text-4xl" aria-hidden>
                    💌
                  </span>
                  <p className="font-semibold text-slate-700">No conversations yet</p>
                  <p className="text-xs text-slate-500">
                    Start one with &quot;New message&quot;, or message a member from any{' '}
                    <Link href="/communities" className="font-semibold text-brand-700 underline">
                      community
                    </Link>
                    .
                  </p>
                </div>
              ) : (
                <ConversationList conversations={shownConversations} activeId={conversationId} onOpen={openConversation} online={online} />
              )
            ) : rooms.length === 0 ? (
              <div className="flex flex-col items-center gap-2 px-4 py-10 text-center">
                <span className="text-4xl" aria-hidden>
                  🏘️
                </span>
                <p className="font-semibold text-slate-700">No group chats yet</p>
                <p className="text-xs text-slate-500">
                  Join a{' '}
                  <Link href="/communities" className="font-semibold text-brand-700 underline">
                    community
                  </Link>{' '}
                  to chat with its members.
                </p>
              </div>
            ) : (
              <RoomList rooms={rooms} activeId={roomId} onOpen={openRoom} />
            )}
          </div>
        </div>

        {/* right: the open chat */}
        <div className={`min-h-0 flex-col ${chatOpen ? 'flex' : 'hidden md:flex'}`}>
          {conversationId ? (
            <ChatPanel
              key={`dm-${conversationId}`}
              kind="dm"
              id={conversationId}
              me={user}
              header={dmHeader}
              blocked={Boolean(active?.blockedByMe)}
              blockedNote={
                active && (
                  <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-slate-100 px-3 py-2 text-sm text-slate-600">
                    <span>You blocked {active.otherUser.displayName}. Unblock them to send messages.</span>
                    <button type="button" className="btn-outline !py-1.5 text-xs" onClick={() => setBlocked(false)}>
                      Unblock
                    </button>
                  </div>
                )
              }
              emptyText={`Say hello to ${active?.otherUser.displayName || 'them'}!`}
              onSent={load}
            />
          ) : roomId ? (
            <ChatPanel
              key={`room-${roomId}`}
              kind="room"
              id={roomId}
              me={user}
              header={roomHeader}
              emptyText="No messages yet. Say hello to the group!"
              onSent={load}
            />
          ) : (
            <div className="flex flex-1 flex-col items-center justify-center gap-3 bg-slate-50/60 p-6 text-center">
              <span className="text-5xl" aria-hidden>
                🐾
              </span>
              <h2 className="text-lg font-bold text-slate-800">Choose a chat</h2>
              <p className="max-w-xs text-sm text-slate-500">
                Pick a conversation or a group on the left, or start a new chat to share pet-care tips with another owner.
              </p>
              <button type="button" className="btn-outline" onClick={() => setNewOpen(true)}>
                New message
              </button>
            </div>
          )}
        </div>
      </section>

      {newOpen && <NewMessageDialog onClose={() => setNewOpen(false)} onPick={startWith} />}
    </div>
  );
}

/** useSearchParams needs a Suspense boundary in the Next.js App Router. */
export default function MessagesPage() {
  return (
    <Suspense fallback={<Spinner />}>
      <MessagesInner />
    </Suspense>
  );
}
