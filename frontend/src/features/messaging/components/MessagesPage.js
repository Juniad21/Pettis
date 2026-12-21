// Direct messages.
// Feature: Messages and group chat.
'use client';

import { Suspense, useCallback, useEffect, useMemo, useState } from 'react';
import Link from 'next/link';
import { useRouter, useSearchParams } from 'next/navigation';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import { topicMeta } from '@/features/communities/utils/communityFormat';
import { useMessenger, useMessengerEvents } from '@/features/messaging/hooks/MessengerContext';
import ConversationList from '@/features/messaging/components/ConversationList';
import NewMessageDialog from '@/features/messaging/components/NewMessageDialog';
import UserAvatar from '@/components/ui/UserAvatar';
import ChatPanel from '@/features/messaging/components/ChatPanel';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import { confirmAction } from '@/components/ui/Modal';
import DateTimeBadge from '@/components/ui/DateTimeBadge';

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
                active ? 'bg-mint-100' : 'hover:bg-slate-50'
              }`}
            >
              <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-slate-100 text-xl" aria-hidden>
                <Emoji name={meta?.icon || 'people'} decorative />
              </span>
              <span className="min-w-0 flex-1">
                <span className="flex items-baseline justify-between gap-2">
                  <span className={`truncate text-sm ${unread ? 'font-extrabold text-slate-900' : 'font-semibold text-slate-800'}`}>
                    {r.name}
                  </span>
                  {r.lastMessageAt && <span className="shrink-0 text-sm text-slate-600"><DateTimeBadge value={r.lastMessageAt} variant="text" /></span>}
                </span>
                <span className="flex items-center justify-between gap-2">
                  <span className={`truncate text-sm ${unread ? 'font-semibold text-slate-700' : 'text-slate-600'}`}>
                    {r.lastMessage ? (
                      `${r.lastSender ? `${r.lastSender.displayName}: ` : ''}${r.lastMessage}`
                    ) : (
                      <span className="italic text-slate-600">No messages yet</span>
                    )}
                  </span>
                  {unread && (
                    <span
                      className="min-w-[1.25rem] shrink-0 rounded-full bg-brand-700 px-1.5 text-center text-xs font-bold text-white"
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
    if (block && !(await confirmAction(`Block ${name}? They will not be able to send you messages. They are not told.`))) return;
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
        className="icon-btn md:!hidden"
        onClick={closeChat}
        aria-label="Back to chats"
      >
        ←
      </button>
      {active ? (
        <span className="relative">
          <UserAvatar user={active.otherUser} size="sm" />
          {otherOnline && <span className="absolute bottom-0 right-0 h-2.5 w-2.5 rounded-full bg-brand-600 ring-2 ring-white" />}
        </span>
      ) : null}
      <div className="min-w-0 flex-1">
        <p className="truncate font-bold text-slate-900">{active?.otherUser.displayName || 'Conversation'}</p>
        <p className="text-sm text-slate-600">
          {active?.blockedByMe ? 'You blocked this person' : otherOnline ? 'Online' : active ? 'Offline' : ''}
        </p>
      </div>
      {active && (
        <div className="relative">
          <button
            type="button"
            className="icon-btn text-xl font-bold"
            aria-haspopup="menu"
            aria-expanded={menuOpen}
            aria-label="Chat options"
            onClick={() => setMenuOpen((o) => !o)}
          >
            ⋯
          </button>
          {menuOpen && (
            <div role="menu" className="card absolute bg-white right-0 top-full z-10 mt-1 w-48 p-1">
              <button
                type="button"
                role="menuitem"
                className={`min-h-[44px] w-full rounded-xl px-3 py-2 text-left text-sm font-semibold hover:bg-mint-50 ${
                  active.blockedByMe ? 'text-brand-700' : 'text-danger-700'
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
        <p className="absolute left-3 right-3 top-full z-10 mt-1 rounded-lg bg-danger-50 px-3 py-2 text-xs text-danger-700">{blockError}</p>
      )}
    </header>
  );

  const roomHeader = (
    <header className="flex items-center gap-3 border-b border-slate-100 bg-white px-3 py-2">
      <button
        type="button"
        className="icon-btn md:!hidden"
        onClick={closeChat}
        aria-label="Back to group chats"
      >
        ←
      </button>
      <span className="flex h-8 w-8 items-center justify-center rounded-full bg-slate-100 text-lg" aria-hidden>
        <Emoji name={topicMeta(activeRoom?.topic)?.icon || 'people'} decorative />
      </span>
      <div className="min-w-0 flex-1">
        <p className="truncate font-bold text-slate-900">{activeRoom?.name || 'Group chat'}</p>
        <p className="text-sm text-slate-600">Community group chat</p>
      </div>
      <Link href={`/communities/${roomId}`} className="btn-outline">
        Open community
      </Link>
    </header>
  );

  return (
    <div className="space-y-4">
      <section className="card grid h-[calc(100vh-17rem)] min-h-[460px] overflow-hidden p-0 md:grid-cols-[320px_minmax(0,1fr)] lg:h-[calc(100vh-11rem)] xl:h-[calc(100vh-7.5rem)] 2xl:grid-cols-[400px_minmax(0,1fr)]" data-no-swipe>
        {/* left: chats and groups */}
        <div className={`min-h-0 flex-col border-r border-slate-100 ${chatOpen ? 'hidden md:flex' : 'flex'}`}>
          <div className="flex items-center justify-between gap-2 px-4 pt-3">
            <h1 className="text-2xl font-extrabold text-brand-900">Chats</h1>
            <button type="button" className="btn-accent !px-4 text-sm" onClick={() => setNewOpen(true)}>
              <Emoji name="pencil" size={18} decorative /> New message
            </button>
          </div>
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
                className={`flex min-h-[44px] flex-1 items-center justify-center gap-1.5 rounded-xl px-3 text-sm font-semibold ${
                  tab === t.key ? 'bg-brand-700 text-white' : 'text-slate-600 hover:bg-slate-100'
                }`}
              >
                {t.label}
                {t.count > 0 && (
                  <span
                    className={`min-w-[1.1rem] rounded-full px-1 text-xs font-bold leading-[1.1rem] ${
                      tab === t.key ? 'bg-white text-brand-800' : 'bg-danger-600 text-white'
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
                <div className="p-4 text-sm text-danger-700">
                  {listError}{' '}
                  <button type="button" className="text-btn !text-danger-700 underline" onClick={load}>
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
                    <Emoji name="love-letter" decorative />
                  </span>
                  <p className="font-semibold text-slate-700">No conversations yet</p>
                  <p className="text-sm text-slate-600">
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
                  <Emoji name="neighbourhood" decorative />
                </span>
                <p className="font-semibold text-slate-700">No group chats yet</p>
                <p className="text-sm text-slate-600">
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
                    <button type="button" className="btn-outline" onClick={() => setBlocked(false)}>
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
            <div className="flex flex-1 flex-col items-center justify-center gap-3 bg-mint-50 p-6 text-center">
              <span className="text-5xl" aria-hidden>
                <Emoji name="paw" decorative />
              </span>
              <h2 className="text-lg font-bold text-brand-900">Choose a chat</h2>
              <p className="max-w-xs text-sm text-slate-600">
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
