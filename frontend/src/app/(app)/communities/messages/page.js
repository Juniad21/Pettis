'use client';

import { Suspense, useCallback, useEffect, useRef, useState } from 'react';
import Link from 'next/link';
import { useRouter, useSearchParams } from 'next/navigation';
import { api } from '@/lib/api';
import { CHAT_POLL_MS, LIMITS, LIST_POLL_MS, notifyMessagesChanged } from '@/lib/communityFormat';
import ConversationList from '@/components/communities/ConversationList';
import MessageBubble from '@/components/communities/MessageBubble';
import NewMessageDialog from '@/components/communities/NewMessageDialog';
import UserAvatar from '@/components/communities/UserAvatar';
import Spinner from '@/components/Spinner';

const visible = () => typeof document === 'undefined' || document.visibilityState === 'visible';

/** Adds messages that are not on screen yet (by id), keeping pending ones last and everything in id order. */
function merge(list, incoming) {
  const known = new Set(list.map((m) => m.id));
  const fresh = incoming.filter((m) => !known.has(m.id));
  if (fresh.length === 0) return list;
  const real = [...list.filter((m) => !m.pending), ...fresh].sort((a, b) => a.id - b.id);
  return [...real, ...list.filter((m) => m.pending)];
}

function lastRealId(list) {
  for (let i = list.length - 1; i >= 0; i--) if (!list[i].pending) return list[i].id;
  return null;
}

function MessagesInner() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const activeId = Number(searchParams.get('c')) || null;

  const [conversations, setConversations] = useState(null);
  const [listError, setListError] = useState('');
  const [messages, setMessages] = useState([]);
  const [hasOlder, setHasOlder] = useState(false);
  const [loadingChat, setLoadingChat] = useState(false);
  const [loadingOlder, setLoadingOlder] = useState(false);
  const [chatError, setChatError] = useState('');
  const [sendError, setSendError] = useState('');
  const [input, setInput] = useState('');
  const [sending, setSending] = useState(false);
  const [menuOpen, setMenuOpen] = useState(false);
  const [newOpen, setNewOpen] = useState(false);
  const scrollRef = useRef(null);
  const inputRef = useRef(null);
  const activeRef = useRef(activeId);
  const messagesRef = useRef(messages);
  const stickToBottom = useRef(true);

  activeRef.current = activeId;
  messagesRef.current = messages;
  const active = conversations?.find((c) => c.id === activeId) || null;

  // ---------- conversation list (every 20 s while visible) ----------

  const loadList = useCallback(async () => {
    try {
      const list = await api('/api/messages/conversations');
      // the open chat is read on screen, so it shows no unread badge
      setConversations(list.map((c) => (c.id === activeRef.current ? { ...c, unreadCount: 0 } : c)));
      setListError('');
    } catch (e) {
      setListError(e.message);
    }
  }, []);

  useEffect(() => {
    loadList();
    const timer = setInterval(() => visible() && loadList(), LIST_POLL_MS);
    return () => clearInterval(timer);
  }, [loadList]);

  // ---------- the open chat ----------

  const markRead = useCallback(async (id) => {
    try {
      const r = await api(`/api/messages/conversations/${id}/read`, { method: 'PATCH' });
      if (r?.markedRead > 0) notifyMessagesChanged();
    } catch {
      // not important enough to show
    }
  }, []);

  useEffect(() => {
    setMessages([]);
    setHasOlder(false);
    setChatError('');
    setSendError('');
    setMenuOpen(false);
    if (!activeId) return undefined;
    let cancelled = false;
    setLoadingChat(true);
    stickToBottom.current = true;
    api(`/api/messages/conversations/${activeId}/messages`)
      .then((page) => {
        if (cancelled) return;
        setMessages(page.items);
        setHasOlder(page.hasOlder);
        setConversations((list) => list?.map((c) => (c.id === activeId ? { ...c, unreadCount: 0 } : c)));
        markRead(activeId);
      })
      .catch((e) => !cancelled && setChatError(e.status === 404 ? 'This conversation was not found.' : e.message))
      .finally(() => !cancelled && setLoadingChat(false));
    return () => {
      cancelled = true;
    };
  }, [activeId, markRead]);

  /** Only messages newer than the last one on screen (afterId), every 5 s while the tab is visible. */
  const pollChat = useCallback(async () => {
    const id = activeRef.current;
    const after = lastRealId(messagesRef.current);
    if (!id || after === null) return;
    try {
      const page = await api(`/api/messages/conversations/${id}/messages?afterId=${after}`);
      if (id !== activeRef.current || page.items.length === 0) return;
      setMessages((list) => merge(list, page.items));
      if (page.items.some((m) => !m.mine)) markRead(id);
    } catch {
      // the next poll will try again
    }
  }, [markRead]);

  useEffect(() => {
    if (!activeId) return undefined;
    const timer = setInterval(() => visible() && pollChat(), CHAT_POLL_MS);
    return () => clearInterval(timer);
  }, [activeId, pollChat]);

  // Catch up at once when the tab becomes visible again
  useEffect(() => {
    const onVisible = () => {
      if (!visible()) return;
      loadList();
      pollChat();
    };
    document.addEventListener('visibilitychange', onVisible);
    return () => document.removeEventListener('visibilitychange', onVisible);
  }, [loadList, pollChat]);

  // Keep the newest message in view unless the user scrolled up to read older ones
  useEffect(() => {
    const box = scrollRef.current;
    if (box && stickToBottom.current) box.scrollTop = box.scrollHeight;
  }, [messages]);

  function onScroll() {
    const box = scrollRef.current;
    if (box) stickToBottom.current = box.scrollHeight - box.scrollTop - box.clientHeight < 80;
  }

  async function loadOlder() {
    const first = messages.find((m) => !m.pending);
    if (!first) return;
    setLoadingOlder(true);
    const box = scrollRef.current;
    const before = box ? box.scrollHeight : 0;
    try {
      const page = await api(`/api/messages/conversations/${activeId}/messages?beforeId=${first.id}`);
      stickToBottom.current = false;
      setMessages((list) => merge(list, page.items));
      setHasOlder(page.hasOlder);
      requestAnimationFrame(() => {
        if (box) box.scrollTop = box.scrollHeight - before;
      });
    } catch (e) {
      setChatError(e.message);
    } finally {
      setLoadingOlder(false);
    }
  }

  function open(id) {
    router.replace(`/communities/messages?c=${id}`, { scroll: false });
  }

  // ---------- sending ----------

  const trimmed = input.trim();
  const tooLong = input.length > LIMITS.message;
  const canSend = Boolean(active) && !active.blockedByMe && !sending && trimmed.length > 0 && !tooLong;

  async function send() {
    if (!canSend) return;
    const pending = { id: `pending-${Date.now()}`, mine: true, body: trimmed, createdAt: new Date().toISOString(), pending: true };
    stickToBottom.current = true;
    setMessages((list) => [...list, pending]);
    setInput('');
    setSendError('');
    setSending(true);
    try {
      const saved = await api(`/api/messages/conversations/${activeId}/messages`, { method: 'POST', body: { body: trimmed } });
      setMessages((list) => merge(list.filter((m) => m.id !== pending.id), [saved]));
      setConversations((list) => {
        const updated = list.map((c) =>
          c.id === activeId ? { ...c, lastMessage: saved.body, lastMessageMine: true, lastMessageAt: saved.createdAt } : c
        );
        return [...updated.filter((c) => c.id === activeId), ...updated.filter((c) => c.id !== activeId)];
      });
    } catch (e) {
      setMessages((list) => list.filter((m) => m.id !== pending.id));
      setInput(trimmed);
      setSendError(e.message);
    } finally {
      setSending(false);
      inputRef.current?.focus();
    }
  }

  function onKeyDown(e) {
    if (e.key === 'Enter' && !e.shiftKey && !e.nativeEvent.isComposing) {
      e.preventDefault();
      send();
    }
  }

  // ---------- blocking ----------

  async function setBlocked(block) {
    if (!active) return;
    const name = active.otherUser.displayName;
    if (block && !window.confirm(`Block ${name}? They will not be able to send you messages. They are not told.`)) return;
    setMenuOpen(false);
    try {
      await api(`/api/messages/block/${active.otherUser.id}`, { method: block ? 'POST' : 'DELETE' });
      setConversations((list) => list.map((c) => (c.id === active.id ? { ...c, blockedByMe: block } : c)));
      setSendError('');
    } catch (e) {
      setSendError(e.message);
    }
  }

  // ---------- new conversation ----------

  async function startWith(person) {
    const c = await api('/api/messages/conversations', { method: 'POST', body: { userId: person.id } });
    setConversations((list) => (list?.some((x) => x.id === c.id) ? list : [c, ...(list || [])]));
    setNewOpen(false);
    open(c.id);
  }

  const lastMine = [...messages].reverse().find((m) => m.mine && !m.pending);

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <span className="badge bg-brand-50 text-brand-700">Module 2 · Community</span>
          <h1 className="mt-2 text-3xl font-extrabold text-slate-900">Messages</h1>
          <p className="text-sm text-slate-500">Private chats with other pet owners. Only display names are shared.</p>
        </div>
        <button type="button" className="btn-primary" onClick={() => setNewOpen(true)}>
          ✉️ New message
        </button>
      </div>

      <section className="card grid h-[70vh] min-h-[420px] overflow-hidden md:grid-cols-[300px_1fr]">
        {/* conversation list */}
        <div className={`flex min-h-0 flex-col border-r border-slate-100 ${activeId ? 'hidden md:flex' : 'flex'}`}>
          <div className="border-b border-slate-100 px-3 py-2 text-xs font-bold uppercase tracking-wide text-slate-400">
            Conversations
          </div>
          <div className="min-h-0 flex-1 overflow-y-auto">
            {conversations === null ? (
              listError ? (
                <div className="p-4 text-sm text-red-700">
                  {listError}{' '}
                  <button type="button" className="font-semibold underline" onClick={loadList}>
                    Try again
                  </button>
                </div>
              ) : (
                <Spinner />
              )
            ) : conversations.length === 0 ? (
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
              <ConversationList conversations={conversations} activeId={activeId} onOpen={open} />
            )}
          </div>
        </div>

        {/* open chat */}
        <div className={`min-h-0 flex-col ${activeId ? 'flex' : 'hidden md:flex'}`}>
          {!activeId ? (
            <div className="flex flex-1 flex-col items-center justify-center gap-3 bg-slate-50/60 p-6 text-center">
              <span className="text-5xl" aria-hidden>
                🐾
              </span>
              <h2 className="text-lg font-bold text-slate-800">Choose a conversation</h2>
              <p className="max-w-xs text-sm text-slate-500">
                Pick a chat on the left or start a new one to share pet-care tips with another owner.
              </p>
              <button type="button" className="btn-outline" onClick={() => setNewOpen(true)}>
                New message
              </button>
            </div>
          ) : (
            <>
              <header className="relative flex items-center gap-3 border-b border-slate-100 px-3 py-2">
                <button
                  type="button"
                  className="rounded-lg px-2 py-1 text-lg text-slate-500 hover:bg-slate-100 md:hidden"
                  onClick={() => router.replace('/communities/messages', { scroll: false })}
                  aria-label="Back to conversations"
                >
                  ←
                </button>
                {active ? <UserAvatar user={active.otherUser} size="sm" /> : null}
                <div className="min-w-0 flex-1">
                  <p className="truncate font-bold text-slate-900">{active?.otherUser.displayName || 'Conversation'}</p>
                  {active?.blockedByMe && <p className="text-[11px] text-slate-400">You blocked this person</p>}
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
              </header>

              <div
                ref={scrollRef}
                onScroll={onScroll}
                className="min-h-0 flex-1 space-y-3 overflow-y-auto bg-slate-50/60 p-3 sm:p-5"
                aria-live="polite"
                aria-label="Messages"
              >
                {loadingChat ? (
                  <Spinner />
                ) : chatError ? (
                  <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{chatError}</p>
                ) : messages.length === 0 ? (
                  <div className="flex h-full flex-col items-center justify-center gap-2 text-center">
                    <span className="text-4xl" aria-hidden>
                      👋
                    </span>
                    <p className="text-sm text-slate-500">Say hello to {active?.otherUser.displayName || 'them'}!</p>
                  </div>
                ) : (
                  <>
                    {hasOlder && (
                      <div className="text-center">
                        <button type="button" className="btn-outline !py-1 text-xs" onClick={loadOlder} disabled={loadingOlder}>
                          {loadingOlder ? 'Loading…' : 'Load older messages'}
                        </button>
                      </div>
                    )}
                    {messages.map((m) => (
                      <MessageBubble key={m.id} message={m} showSeen={lastMine && m.id === lastMine.id} />
                    ))}
                  </>
                )}
              </div>

              <div className="border-t border-slate-100 bg-white p-3">
                {sendError && <p className="mb-2 rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{sendError}</p>}
                {active?.blockedByMe ? (
                  <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-slate-100 px-3 py-2 text-sm text-slate-600">
                    <span>You blocked {active.otherUser.displayName}. Unblock them to send messages.</span>
                    <button type="button" className="btn-outline !py-1.5 text-xs" onClick={() => setBlocked(false)}>
                      Unblock
                    </button>
                  </div>
                ) : (
                  <form
                    className="flex items-end gap-2"
                    onSubmit={(e) => {
                      e.preventDefault();
                      send();
                    }}
                  >
                    <div className="min-w-0 flex-1">
                      <label htmlFor="message" className="sr-only">
                        Message
                      </label>
                      <textarea
                        id="message"
                        ref={inputRef}
                        rows={1}
                        className="input max-h-32 resize-none"
                        placeholder="Write a message… (Enter to send)"
                        value={input}
                        onChange={(e) => setInput(e.target.value)}
                        onKeyDown={onKeyDown}
                        disabled={!active || loadingChat || Boolean(chatError)}
                      />
                      {input.length > LIMITS.message * 0.8 && (
                        <p className={`mt-1 text-right text-[11px] ${tooLong ? 'font-bold text-red-600' : 'text-slate-400'}`}>
                          {input.length}/{LIMITS.message}
                        </p>
                      )}
                    </div>
                    <button type="submit" className="btn-primary" disabled={!canSend} aria-label="Send message">
                      {sending ? 'Sending…' : 'Send'}
                    </button>
                  </form>
                )}
              </div>
            </>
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
