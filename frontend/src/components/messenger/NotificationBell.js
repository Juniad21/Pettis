'use client';

import { useEffect, useRef, useState } from 'react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { chatTime } from '@/lib/communityFormat';
import { useMessenger } from '@/lib/messenger/MessengerContext';

const ICONS = {
  MESSAGE: '💬',
  COMMUNITY_MESSAGE: '👥',
  MENTION: '📣',
  NEW_REPLY: '↩️',
  MEMBER_JOINED: '👋',
  SYSTEM: '🔔',
};

/** Bell with the unread count and a dropdown of the latest notifications, plus sound and desktop settings. */
export default function NotificationBell() {
  const router = useRouter();
  const {
    counts,
    notifications,
    loadNotifications,
    markNotificationRead,
    markAllNotificationsRead,
    deleteNotification,
    muted,
    toggleMute,
    permission,
    requestPermission,
    status,
  } = useMessenger();
  const [open, setOpen] = useState(false);
  const [error, setError] = useState('');
  const ref = useRef(null);
  const unread = counts.notificationsUnread;

  useEffect(() => {
    if (!open) return undefined;
    setError('');
    loadNotifications().catch((e) => setError(e.message));
    const onKey = (e) => e.key === 'Escape' && setOpen(false);
    const onDown = (e) => ref.current && !ref.current.contains(e.target) && setOpen(false);
    document.addEventListener('keydown', onKey);
    document.addEventListener('mousedown', onDown);
    return () => {
      document.removeEventListener('keydown', onKey);
      document.removeEventListener('mousedown', onDown);
    };
  }, [open, loadNotifications]);

  async function openItem(n) {
    setOpen(false);
    try {
      if (!n.read) await markNotificationRead(n.id);
    } catch {
      // still go there
    }
    if (n.link) router.push(n.link);
  }

  return (
    <div ref={ref} className="relative">
      <button
        type="button"
        onClick={() => setOpen((o) => !o)}
        className="relative rounded-lg p-1.5 text-xl text-slate-600 hover:bg-slate-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-brand-500/40"
        aria-label={unread > 0 ? `Notifications, ${unread} unread` : 'Notifications'}
        aria-expanded={open}
        aria-haspopup="dialog"
      >
        <span aria-hidden>🔔</span>
        {unread > 0 && (
          <span className="absolute -right-0.5 -top-0.5 min-w-[1.1rem] rounded-full bg-red-600 px-1 text-center text-[10px] font-bold leading-[1.1rem] text-white">
            {unread > 99 ? '99+' : unread}
          </span>
        )}
      </button>
      {open && (
        <div role="dialog" aria-label="Notifications" className="card absolute right-0 top-full z-30 mt-2 w-80 max-w-[90vw] p-0 sm:w-96">
          <div className="flex items-center justify-between border-b border-slate-100 px-3 py-2">
            <p className="text-sm font-bold text-slate-800">Notifications</p>
            <button
              type="button"
              className="text-xs font-semibold text-brand-700 hover:underline disabled:opacity-40"
              onClick={() => markAllNotificationsRead().catch((e) => setError(e.message))}
              disabled={unread === 0}
            >
              Mark all as read
            </button>
          </div>
          {error && <p className="m-2 rounded-lg bg-red-50 px-3 py-2 text-xs text-red-700">{error}</p>}
          <ul className="max-h-96 divide-y divide-slate-100 overflow-y-auto">
            {notifications === null ? (
              <li className="px-3 py-6 text-center text-sm text-slate-400">Loading…</li>
            ) : notifications.length === 0 ? (
              <li className="px-3 py-8 text-center text-sm text-slate-500">
                <span className="mb-1 block text-3xl" aria-hidden>
                  🐾
                </span>
                You are all caught up.
              </li>
            ) : (
              notifications.map((n) => (
                <li key={n.id} className={`group flex items-start gap-2 px-3 py-2 ${n.read ? '' : 'bg-brand-50/50'}`}>
                  <span className="mt-0.5 text-lg" aria-hidden>
                    {ICONS[n.type] || '🔔'}
                  </span>
                  <button type="button" className="min-w-0 flex-1 text-left" onClick={() => openItem(n)}>
                    <span className={`block truncate text-sm ${n.read ? 'text-slate-700' : 'font-bold text-slate-900'}`}>{n.title}</span>
                    {n.body && <span className="block truncate text-xs text-slate-500">{n.body}</span>}
                    <span className="text-[11px] text-slate-400">{chatTime(n.createdAt)}</span>
                  </button>
                  {!n.read && <span className="mt-2 h-2 w-2 shrink-0 rounded-full bg-brand-600" aria-label="Unread" />}
                  <button
                    type="button"
                    className="rounded px-1 text-slate-300 opacity-0 hover:text-red-600 focus:opacity-100 group-hover:opacity-100"
                    onClick={() => deleteNotification(n.id).catch((e) => setError(e.message))}
                    aria-label="Delete notification"
                  >
                    ×
                  </button>
                </li>
              ))
            )}
          </ul>
          <div className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 px-3 py-2 text-xs">
            <button type="button" className="font-semibold text-slate-600 hover:underline" onClick={toggleMute}>
              {muted ? '🔇 Sound off' : '🔊 Sound on'}
            </button>
            {permission === 'default' && (
              <button type="button" className="font-semibold text-brand-700 hover:underline" onClick={requestPermission}>
                Enable desktop notifications
              </button>
            )}
            {permission === 'denied' && <span className="text-slate-400">Desktop notifications blocked</span>}
            {permission === 'granted' && <span className="text-slate-400">Desktop notifications on</span>}
            <Link href="/communities/messages" className="font-semibold text-brand-700 hover:underline" onClick={() => setOpen(false)}>
              Open messages
            </Link>
          </div>
          {status !== 'live' && (
            <p className="border-t border-slate-100 px-3 py-1.5 text-[11px] text-amber-700">
              Live updates are reconnecting; checking every 5 seconds.
            </p>
          )}
        </div>
      )}
    </div>
  );
}

/** Small pop-ups for new notifications (bottom right). */
export function Toasts() {
  const router = useRouter();
  const { toasts, dismissToast } = useMessenger();
  if (toasts.length === 0) return null;
  return (
    <div className="pointer-events-none fixed bottom-4 right-4 z-50 flex w-80 max-w-[90vw] flex-col gap-2" aria-live="polite">
      {toasts.map((t) => (
        <div key={t.id} className="card pointer-events-auto flex items-start gap-2 p-3 shadow-lg">
          <button
            type="button"
            className="min-w-0 flex-1 text-left"
            onClick={() => {
              dismissToast(t.id);
              if (t.link) router.push(t.link);
            }}
          >
            <span className="block truncate text-sm font-bold text-slate-900">{t.title}</span>
            {t.body && <span className="block truncate text-xs text-slate-500">{t.body}</span>}
          </button>
          <button type="button" className="text-slate-400 hover:text-slate-700" onClick={() => dismissToast(t.id)} aria-label="Dismiss">
            ×
          </button>
        </div>
      ))}
    </div>
  );
}

/** "Reconnecting…" while the live connection is down (polling every 5 s meanwhile). */
export function ConnectionBadge() {
  const { status } = useMessenger();
  if (status === 'live') {
    return (
      <span className="inline-flex items-center gap-1 text-[11px] font-semibold text-emerald-700">
        <span className="h-2 w-2 rounded-full bg-emerald-500" aria-hidden /> Live
      </span>
    );
  }
  return (
    <span className="inline-flex items-center gap-1 text-[11px] font-semibold text-amber-700" role="status">
      <span className="h-2 w-2 animate-pulse rounded-full bg-amber-500" aria-hidden />
      {status === 'connecting' ? 'Connecting…' : 'Reconnecting… (updates every 5 s)'}
    </span>
  );
}
