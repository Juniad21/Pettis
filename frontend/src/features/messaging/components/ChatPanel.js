// A live chat with messages, reactions and replies.
// Feature: Messages and group chat.
'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import { api } from '@/lib/api';
import { notifyMessagesChanged } from '@/features/communities/utils/communityFormat';
import { useMessenger, useMessengerEvents } from '@/features/messaging/hooks/MessengerContext';
import {
  REACTIONS,
  dayKey,
  dayLabel,
  mergeMessages,
  sameGroup,
  timeOnly,
} from '@/features/messaging/utils/chatFormat';
import Composer from '@/features/messaging/components/Composer';
import { Lightbox } from '@/features/messaging/components/Pickers';
import Sticker from '@/features/messaging/components/Sticker';
import UserAvatar from '@/components/ui/UserAvatar';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import { confirmAction } from '@/components/ui/Modal';
import SafeImage from '@/components/ui/SafeImage';
import { mediaUrl } from '@/lib/media';

/** Where each action goes for a direct chat ("dm") or a community group chat ("room"). */
function endpoints(kind, id) {
  if (kind === 'dm') {
    const base = `/api/messages/conversations/${id}`;
    return {
      list: `${base}/messages`,
      send: `${base}/messages`,
      read: `${base}/read`,
      unsend: (mid) => `/api/messages/messages/${mid}`,
      react: (mid) => `/api/messages/messages/${mid}/reaction`,
    };
  }
  const base = `/api/communities/${id}/chat`;
  return {
    list: `${base}/messages`,
    send: `${base}/messages`,
    read: `${base}/read`,
    unsend: (mid) => `${base}/messages/${mid}`,
    react: (mid) => `${base}/messages/${mid}/reaction`,
  };
}

/**
 * One open chat: live messages (STOMP events, or polling while the socket is down), read receipts, typing,
 * reactions, replies, unsend, photos, videos and stickers. Used by the messenger page and the community Chat tab.
 */
export default function ChatPanel({ kind, id, me, header, blocked, blockedNote, emptyText, onSent, className = '' }) {
  const { setViewing, sendTyping, watchRoom } = useMessenger();
  const urls = endpoints(kind, id);
  const [messages, setMessages] = useState([]);
  const [hasOlder, setHasOlder] = useState(false);
  const [loading, setLoading] = useState(true);
  const [loadingOlder, setLoadingOlder] = useState(false);
  const [error, setError] = useState('');
  const [actionError, setActionError] = useState('');
  const [replyTo, setReplyTo] = useState(null);
  const [typers, setTypers] = useState({}); // userId -> {name, until}
  const [newBelow, setNewBelow] = useState(0);
  const [lightbox, setLightbox] = useState(null);
  const [dragging, setDragging] = useState(false);
  const [scrolledUp, setScrolledUp] = useState(false);
  const scrollRef = useRef(null);
  const composerRef = useRef(null);
  const atBottom = useRef(true);
  const messagesRef = useRef(messages);
  messagesRef.current = messages;

  /** Room broadcasts are not personalised: work out "mine" here. */
  const normalise = useCallback(
    (m) =>
      kind === 'room'
        ? {
            ...m,
            mine: m.sender?.id === me.id,
            reactions: (m.reactions || []).map((r) => ({ ...r, mine: (r.userIds || []).includes(me.id) })),
          }
        : m,
    [kind, me.id]
  );

  const markRead = useCallback(async () => {
    if (document.visibilityState !== 'visible') return;
    try {
      const r = await api(urls.read, { method: 'PATCH' });
      if (r?.markedRead > 0 || kind === 'room') notifyMessagesChanged();
    } catch {
      // not important enough to show
    }
  }, [urls.read, kind]);

  // ---------- load, viewing, room topic ----------

  useEffect(() => {
    let cancelled = false;
    setMessages([]);
    setHasOlder(false);
    setError('');
    setActionError('');
    setReplyTo(null);
    setTypers({});
    setNewBelow(0);
    setLoading(true);
    atBottom.current = true;
    api(urls.list)
      .then((page) => {
        if (cancelled) return;
        setMessages(page.items.map(normalise));
        setHasOlder(page.hasOlder);
        markRead();
      })
      .catch((e) => !cancelled && setError(e.status === 404 ? 'This chat was not found.' : e.message))
      .finally(() => !cancelled && setLoading(false));
    setViewing(kind, id);
    const unwatch = kind === 'room' ? watchRoom(id) : null;
    return () => {
      cancelled = true;
      setViewing(null, null);
      unwatch?.();
    };
  }, [kind, id, urls.list, normalise, markRead, setViewing, watchRoom]);

  const catchUp = useCallback(async () => {
    const list = messagesRef.current.filter((m) => !m.pending);
    const after = list.length ? list[list.length - 1].id : null;
    try {
      const page = await api(after ? `${urls.list}?afterId=${after}` : urls.list);
      if (page.items.length) {
        incoming(page.items.map(normalise));
      }
    } catch {
      // the next poll tries again
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [urls.list, normalise]);

  function incoming(items) {
    setMessages((list) => mergeMessages(list, items));
    const fromOthers = items.some((m) => !m.mine);
    if (!atBottom.current && fromOthers) setNewBelow((n) => n + items.filter((m) => !m.mine).length);
    if (fromOthers) markRead();
  }

  // ---------- live events ----------

  useMessengerEvents((e) => {
    const d = e.data;
    switch (e.type) {
      case 'poll':
      case 'reconnected':
        catchUp();
        break;
      case 'dm.message':
        if (kind === 'dm' && d.conversationId === id) incoming([d]);
        break;
      case 'room.message':
        if (kind === 'room' && d.communityId === id) incoming([normalise(d)]);
        break;
      case 'dm.update':
        if (kind === 'dm' && d.conversationId === id) setMessages((list) => mergeMessages(list, [d]));
        break;
      case 'room.update':
        if (kind === 'room' && d.communityId === id) setMessages((list) => mergeMessages(list, [normalise(d)]));
        break;
      case 'dm.read':
        if (kind === 'dm' && d.conversationId === id && d.readerId !== me.id) {
          setMessages((list) => list.map((m) => (m.mine && !m.readAt && !m.pending ? { ...m, readAt: d.readAt } : m)));
        }
        break;
      case 'dm.typing':
      case 'room.typing':
        if (d.kind === kind && d.id === id && d.user?.id !== me.id) {
          setTypers((t) => {
            const next = { ...t };
            if (d.typing) next[d.user.id] = { name: d.user.displayName, until: Date.now() + 6000 };
            else delete next[d.user.id];
            return next;
          });
        }
        break;
      default:
    }
  });

  // Typing indicators fade out on their own
  useEffect(() => {
    if (Object.keys(typers).length === 0) return undefined;
    const t = setInterval(() => {
      setTypers((cur) => Object.fromEntries(Object.entries(cur).filter(([, v]) => v.until > Date.now())));
    }, 1000);
    return () => clearInterval(t);
  }, [typers]);

  // Read on return to the tab
  useEffect(() => {
    const onVisible = () => document.visibilityState === 'visible' && (catchUp(), markRead());
    document.addEventListener('visibilitychange', onVisible);
    return () => document.removeEventListener('visibilitychange', onVisible);
  }, [catchUp, markRead]);

  // ---------- scrolling ----------

  useEffect(() => {
    const box = scrollRef.current;
    if (box && atBottom.current) box.scrollTop = box.scrollHeight;
  }, [messages, typers]);

  function onScroll() {
    const box = scrollRef.current;
    if (!box) return;
    atBottom.current = box.scrollHeight - box.scrollTop - box.clientHeight < 80;
    setScrolledUp(!atBottom.current);
    if (atBottom.current) setNewBelow(0);
  }

  function jumpToLatest() {
    const box = scrollRef.current;
    if (box) box.scrollTo({ top: box.scrollHeight, behavior: 'smooth' });
    atBottom.current = true;
    setScrolledUp(false);
    setNewBelow(0);
  }

  function scrollToMessage(mid) {
    const el = document.getElementById(`msg-${kind}-${mid}`);
    if (el) {
      el.scrollIntoView({ behavior: 'smooth', block: 'center' });
      el.classList.add('ring-2', 'ring-brand-400');
      setTimeout(() => el.classList.remove('ring-2', 'ring-brand-400'), 1500);
    }
  }

  async function loadOlder() {
    const first = messages.find((m) => !m.pending);
    if (!first) return;
    setLoadingOlder(true);
    const box = scrollRef.current;
    const before = box ? box.scrollHeight : 0;
    try {
      const page = await api(`${urls.list}?beforeId=${first.id}`);
      atBottom.current = false;
      setMessages((list) => mergeMessages(list, page.items.map(normalise)));
      setHasOlder(page.hasOlder);
      requestAnimationFrame(() => {
        if (box) box.scrollTop = box.scrollHeight - before;
      });
    } catch (e) {
      setActionError(e.message);
    } finally {
      setLoadingOlder(false);
    }
  }

  // ---------- actions ----------

  async function send(body) {
    const pendingId = `pending-${Date.now()}`;
    const pending = {
      id: pendingId,
      mine: true,
      pending: true,
      body: body.body || '',
      messageType: body.messageType,
      stickerKey: body.stickerKey,
      mediaUrl: body.mediaUrl,
      createdAt: new Date().toISOString(),
      sender: { id: me.id, displayName: me.fullName },
      reactions: [],
    };
    atBottom.current = true;
    setMessages((list) => [...list, pending]);
    setReplyTo(null);
    try {
      const saved = normalise(await api(urls.send, { method: 'POST', body }));
      setMessages((list) => mergeMessages(list.filter((m) => m.id !== pendingId), [saved]));
      onSent?.(saved);
    } catch (e) {
      setMessages((list) => list.filter((m) => m.id !== pendingId));
      throw e;
    }
  }

  async function react(m, emoji) {
    setActionError('');
    try {
      const updated = normalise(await api(urls.react(m.id), { method: 'PUT', body: { emoji } }));
      setMessages((list) => mergeMessages(list, [updated]));
    } catch (e) {
      setActionError(e.message);
    }
  }

  async function unsend(m) {
    if (!(await confirmAction('Remove this message for everyone?'))) return;
    setActionError('');
    try {
      const updated = normalise(await api(urls.unsend(m.id), { method: 'DELETE' }));
      setMessages((list) => mergeMessages(list, [updated]));
    } catch (e) {
      setActionError(e.message);
    }
  }

  // ---------- render ----------

  const lastMine = [...messages].reverse().find((m) => m.mine && !m.pending);
  const typing = Object.values(typers).map((t) => t.name);

  return (
    <div
      className={`relative flex min-h-0 flex-1 flex-col ${className}`}
      onDragOver={(e) => {
        if (blocked) return;
        e.preventDefault();
        setDragging(true);
      }}
      onDragLeave={(e) => e.currentTarget === e.target && setDragging(false)}
      onDrop={(e) => {
        e.preventDefault();
        setDragging(false);
        const file = e.dataTransfer.files?.[0];
        if (file && !blocked) composerRef.current?.attach(file);
      }}
    >
      {header}
      <div
        ref={scrollRef}
        onScroll={onScroll}
        className="min-h-0 flex-1 overflow-y-auto bg-mint-50 px-3 py-3 sm:px-5"
        aria-live="polite"
        aria-label="Messages"
      >
        {loading ? (
          <Spinner />
        ) : error ? (
          <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>
        ) : messages.length === 0 ? (
          <div className="flex h-full flex-col items-center justify-center gap-2 text-center">
            <span className="text-4xl" aria-hidden>
              <Emoji name="wave" decorative />
            </span>
            <p className="text-sm text-slate-600">{emptyText || 'Say hello!'}</p>
          </div>
        ) : (
          <>
            {hasOlder && (
              <div className="mb-3 text-center">
                <button type="button" className="btn-outline" onClick={loadOlder} disabled={loadingOlder}>
                  {loadingOlder ? 'Loading…' : 'Load older messages'}
                </button>
              </div>
            )}
            {messages.map((m, i) => {
              const prev = messages[i - 1];
              const next = messages[i + 1];
              const newDay = !prev || dayKey(prev.createdAt) !== dayKey(m.createdAt);
              const groupStart = newDay || !sameGroup(prev, m);
              const groupEnd = !next || !sameGroup(m, next);
              return (
                <div key={m.id}>
                  {newDay && (
                    <div className="my-3 flex items-center gap-3 text-xs font-semibold uppercase tracking-wide text-slate-600">
                      <span className="h-px flex-1 bg-slate-200" />
                      {dayLabel(m.createdAt)}
                      <span className="h-px flex-1 bg-slate-200" />
                    </div>
                  )}
                  <MessageRow
                    kind={kind}
                    message={m}
                    showSender={kind === 'room' && !m.mine && groupStart}
                    showAvatar={!m.mine && groupEnd}
                    compact={!groupStart}
                    status={lastMine && m.id === lastMine.id && kind === 'dm' ? statusOf(m) : null}
                    blocked={blocked}
                    onReply={() => {
                      setReplyTo(m);
                      composerRef.current?.focus();
                    }}
                    onReact={(emoji) => react(m, emoji)}
                    onUnsend={() => unsend(m)}
                    onOpenImage={() => setLightbox({ src: m.mediaUrl, alt: m.body || 'Photo' })}
                    onQuote={() => m.replyTo && scrollToMessage(m.replyTo.id)}
                  />
                </div>
              );
            })}
          </>
        )}
        {typing.length > 0 && (
          <p className="mt-2 flex items-center gap-2 text-sm italic text-slate-600" aria-live="polite">
            <span className="inline-flex gap-0.5" aria-hidden>
              <span className="h-1.5 w-1.5 animate-bounce rounded-full bg-slate-400" />
              <span className="h-1.5 w-1.5 animate-bounce rounded-full bg-slate-400 [animation-delay:120ms]" />
              <span className="h-1.5 w-1.5 animate-bounce rounded-full bg-slate-400 [animation-delay:240ms]" />
            </span>
            {typing.length === 1 ? `${typing[0]} is typing…` : `${typing.length} people are typing…`}
          </p>
        )}
      </div>

      {newBelow > 0 && (
        <button
          type="button"
          onClick={jumpToLatest}
          className="absolute bottom-24 left-1/2 z-10 -translate-x-1/2 min-h-[44px] rounded-full bg-brand-700 px-5 text-sm font-bold text-white shadow-lift hover:bg-brand-800"
        >
          ↓ {newBelow} new {newBelow === 1 ? 'message' : 'messages'}
        </button>
      )}
      {newBelow === 0 && scrolledUp && (
        <button
          type="button"
          onClick={jumpToLatest}
          className="absolute bottom-24 right-4 z-10 min-h-[44px] rounded-full bg-white px-4 text-sm font-semibold text-slate-700 shadow-card ring-1 ring-black/5"
        >
          Jump to latest ↓
        </button>
      )}

      {dragging && (
        <div className="pointer-events-none absolute inset-0 z-20 flex items-center justify-center rounded-xl border-2 border-dashed border-brand-500 bg-mint-100 text-sm font-bold text-brand-800">
          Drop a photo or video to attach it
        </div>
      )}

      {actionError && <p className="mx-3 mb-2 rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{actionError}</p>}
      {blocked ? (
        <div className="border-t border-slate-100 bg-white p-3">{blockedNote}</div>
      ) : (
        <Composer
          ref={composerRef}
          disabled={loading || Boolean(error)}
          replyTo={replyTo}
          onCancelReply={() => setReplyTo(null)}
          onSend={send}
          onTyping={(t) => sendTyping(kind, id, t)}
        />
      )}
      {lightbox && <Lightbox src={lightbox.src} alt={lightbox.alt} onClose={() => setLightbox(null)} />}
    </div>
  );
}

function statusOf(m) {
  if (m.readAt) return `Seen ${timeOnly(m.readAt)}`;
  if (m.deliveredAt) return 'Delivered';
  return 'Sent';
}

function MessageRow({ kind, message: m, showSender, showAvatar, compact, status, blocked, onReply, onReact, onUnsend,
  onOpenImage, onQuote }) {
  const [reacting, setReacting] = useState(false);
  const mine = m.mine;
  const type = m.messageType || 'TEXT';
  const bare = !m.deleted && type === 'STICKER';
  const bubble = m.deleted
    ? 'bg-white italic text-slate-600 ring-1 ring-slate-200'
    : bare
      ? ''
      : mine
        ? 'bg-brand-700 text-white'
        : 'bg-white text-slate-800 ring-1 ring-black/5';

  return (
    <div className={`group flex items-end gap-2 ${mine ? 'justify-end' : 'justify-start'} ${compact ? 'mt-0.5' : 'mt-3'}`}>
      {!mine && <span className="w-8 shrink-0">{showAvatar && m.sender ? <UserAvatar user={m.sender} size="sm" /> : null}</span>}
      <div className={`flex max-w-[80%] flex-col ${mine ? 'items-end' : 'items-start'}`}>
        {showSender && <span className="mb-0.5 ml-1 text-sm font-semibold text-slate-600">{m.sender?.displayName}</span>}
        <div className={`flex flex-col gap-1 sm:items-center ${mine ? 'items-end sm:flex-row-reverse' : 'items-start sm:flex-row'}`}>
          <div
            id={`msg-${kind}-${m.id}`}
            className={`rounded-2xl transition ${bare ? '' : 'px-3 py-2'} ${bubble} ${m.pending ? 'opacity-60' : ''}`}
          >
            {m.replyTo && !m.deleted && (
              <button
                type="button"
                onClick={onQuote}
                className={`mb-1 block min-h-[44px] w-full rounded-lg border-l-4 px-3 py-1 text-left text-sm ${
                  mine && !bare ? 'border-white/60 bg-white/15 text-white/90' : 'border-brand-400 bg-slate-100 text-slate-600'
                }`}
              >
                <span className="font-semibold">{m.replyTo.sender?.displayName}</span>
                <span className="block truncate">{m.replyTo.deleted ? 'This message was removed' : m.replyTo.preview}</span>
              </button>
            )}
            {m.deleted ? (
              <span className="text-sm">This message was removed</span>
            ) : type === 'STICKER' ? (
              <Sticker stickerKey={m.stickerKey} size={112} />
            ) : type === 'IMAGE' ? (
              <>
                <button type="button" onClick={onOpenImage} className="block" aria-label="Open photo">
                  <SafeImage src={m.mediaUrl} alt={m.body || 'Photo'} className="h-56 w-64 max-w-full rounded-2xl" fallbackEmoji="picture" />
                </button>
                {m.body && <p className="mt-1 whitespace-pre-wrap break-words text-sm">{m.body}</p>}
              </>
            ) : type === 'VIDEO' ? (
              <>
                <video src={mediaUrl(m.mediaUrl)} controls preload="metadata" className="max-h-72 max-w-full rounded-xl bg-black" />
                {m.body && <p className="mt-1 whitespace-pre-wrap break-words text-sm">{m.body}</p>}
              </>
            ) : (
              <p className="whitespace-pre-wrap break-words text-sm">{m.body}</p>
            )}
          </div>
          {!m.pending && !m.deleted && !blocked && (
            <div className="relative flex shrink-0 transition sm:opacity-0 sm:focus-within:opacity-100 sm:group-hover:opacity-100">
              <button type="button" className="icon-btn"
                onClick={onReply} aria-label="Reply" title="Reply">
                <Emoji name="reply" decorative />
              </button>
              <button type="button" className="icon-btn"
                onClick={() => setReacting((r) => !r)} aria-label="React" title="React" aria-expanded={reacting}>
                <Emoji name="smile" decorative />
              </button>
              {mine && (
                <button type="button" className="icon-btn hover:!bg-danger-50"
                  onClick={onUnsend} aria-label="Unsend" title="Unsend">
                  <Emoji name="trash" decorative />
                </button>
              )}
              {reacting && (
                <div className={`card absolute bg-white bottom-full z-10 mb-1 flex gap-0.5 p-1 ${mine ? 'right-0' : 'left-0'}`}>
                  {REACTIONS.map((e) => (
                    <button key={e} type="button" className="icon-btn"
                      onClick={() => {
                        setReacting(false);
                        onReact(e);
                      }} aria-label={`React ${e}`}>
                      <Emoji name={e} size={24} decorative />
                    </button>
                  ))}
                </div>
              )}
            </div>
          )}
        </div>
        {!m.deleted && m.reactions?.length > 0 && (
          <div className={`mt-1 flex flex-wrap gap-1 ${mine ? 'justify-end' : ''}`}>
            {m.reactions.map((r) => (
              <button
                key={r.emoji}
                type="button"
                onClick={() => !blocked && onReact(r.emoji)}
                className={`inline-flex min-h-[44px] min-w-[44px] items-center justify-center gap-1 rounded-full px-2 text-sm font-semibold shadow-sm ring-1 ${
                  r.mine ? 'bg-mint-100 ring-brand-300' : 'bg-white ring-slate-200'
                }`}
                aria-label={`${r.emoji} ${r.count}${r.mine ? ', including you' : ''}`}
              >
                <Emoji name={r.emoji} decorative /> {r.count > 1 ? r.count : ''}
              </button>
            ))}
          </div>
        )}
        {(status || m.pending || !compact) && (
          <span className="mx-1 mt-0.5 text-sm text-slate-600">
            {m.pending ? 'Sending…' : timeOnly(m.createdAt)}
            {status ? ` · ${status}` : ''}
          </span>
        )}
      </div>
    </div>
  );
}

