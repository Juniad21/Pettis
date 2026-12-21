// The bell with its unread count, list and pop-up messages.
// Feature: Notifications.
'use client';

import { useEffect, useRef, useState } from 'react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import CloseButton from '@/components/ui/CloseButton';
import Emoji from '@/components/ui/Emoji';
import { notificationIcon } from '@/features/notifications/utils/notificationIcons';
import { useMessenger } from '@/features/messaging/hooks/MessengerContext';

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
        className="relative flex h-11 w-11 items-center justify-center rounded-xl hover:bg-mint-100"
        aria-label={unread > 0 ? `Notifications, ${unread} unread` : 'Notifications'}
        aria-expanded={open}
        aria-haspopup="dialog"
      >
        <Emoji name="bell" size={24} decorative />
        {unread > 0 && (
          <span className="absolute -right-0.5 -top-0.5 min-w-[1.1rem] rounded-full bg-danger-600 px-1 text-center text-xs font-bold leading-[1.1rem] text-white">
            {unread > 99 ? '99+' : unread}
          </span>
        )}
      </button>
      {open && (
        <div
          role="dialog"
          aria-label="Notifications"
          className="card fixed inset-x-3 bg-white top-20 z-40 animate-pop p-0 sm:absolute sm:inset-x-auto sm:right-0 sm:top-full sm:mt-2 sm:w-96"
        >
          <div className="flex items-center justify-between border-b border-slate-100 px-3 py-2">
            <p className="text-sm font-bold text-slate-800">Notifications</p>
            <button
              type="button"
              className="text-btn"
              onClick={() => markAllNotificationsRead().catch((e) => setError(e.message))}
              disabled={unread === 0}
            >
              Mark all as read
            </button>
          </div>
          {error && <p className="m-2 rounded-lg bg-danger-50 px-3 py-2 text-xs text-danger-700">{error}</p>}
          <ul className="max-h-96 divide-y divide-slate-100 overflow-y-auto">
            {notifications === null ? (
              <li className="px-3 py-6 text-center text-sm text-slate-600">Loading</li>
            ) : notifications.length === 0 ? (
              <li className="px-3 py-8 text-center text-base text-slate-600">
                <Emoji name="paw" size={36} decorative />
                <span className="mt-2 block">You have seen everything.</span>
              </li>
            ) : (
              notifications.map((n) => (
                <li key={n.id} className={`group flex items-start gap-2 px-3 py-2 ${n.read ? '' : 'bg-brand-50/50'}`}>
                  <Emoji name={notificationIcon(n.type)} size={24} decorative className="mt-0.5 shrink-0" />
                  <button type="button" className="min-h-[44px] min-w-0 flex-1 text-left" onClick={() => openItem(n)}>
                    <span className={`block truncate text-sm ${n.read ? 'text-slate-700' : 'font-bold text-slate-900'}`}>{n.title}</span>
                    {n.body && <span className="block truncate text-sm text-slate-600">{n.body}</span>}
                    <DateTimeBadge value={n.createdAt} variant="text" className="text-xs text-slate-600" />
                  </button>
                  {!n.read && <span className="mt-2 h-2 w-2 shrink-0 rounded-full bg-brand-600" aria-label="Unread" />}
                  <CloseButton
                    label="Delete notification"
                    className="hover:!bg-danger-50 hover:!text-danger-700"
                    onClick={() => deleteNotification(n.id).catch((e) => setError(e.message))}
                  />
                </li>
              ))
            )}
          </ul>
          <div className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 px-3 py-2 text-xs">
            <button type="button" className="text-btn !text-slate-700" onClick={toggleMute}>
              <Emoji name={muted ? 'sound-off' : 'sound-on'} size={16} decorative />
              {muted ? 'Sound off' : 'Sound on'}
            </button>
            <Link href="/notifications" className="text-btn" onClick={() => setOpen(false)}>
              See all
            </Link>
            {permission === 'default' && (
              <button type="button" className="text-btn" onClick={requestPermission}>
                Enable desktop notifications
              </button>
            )}
            {permission === 'denied' && <span className="text-slate-600">Desktop notifications blocked</span>}
            {permission === 'granted' && <span className="text-slate-600">Desktop notifications on</span>}
            <Link href="/communities/messages" className="text-btn" onClick={() => setOpen(false)}>
              Open messages
            </Link>
          </div>
          {status !== 'live' && (
            <p className="border-t border-slate-100 px-3 py-1.5 text-xs text-sun-700">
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
    <div className="pointer-events-none fixed bottom-24 right-4 lg:bottom-4 z-50 flex w-80 max-w-[90vw] flex-col gap-2" aria-live="polite">
      {toasts.map((t) => (
        <div key={t.id} className="card pointer-events-auto bg-white flex items-start gap-2 p-3 shadow-lg">
          <button
            type="button"
            className="min-h-[44px] min-w-0 flex-1 text-left"
            onClick={() => {
              dismissToast(t.id);
              if (t.link) router.push(t.link);
            }}
          >
            <span className="block truncate text-sm font-bold text-slate-900">{t.title}</span>
            {t.body && <span className="block truncate text-xs text-slate-600">{t.body}</span>}
          </button>
          <CloseButton label="Dismiss" onClick={() => dismissToast(t.id)} />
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
      <span className="inline-flex items-center gap-1 text-xs font-semibold text-brand-700">
        <span className="h-2 w-2 rounded-full bg-brand-600" aria-hidden /> Live
      </span>
    );
  }
  return (
    <span className="inline-flex items-center gap-1 text-xs font-semibold text-sun-700" role="status">
      <span className="h-2 w-2 animate-pulse rounded-full bg-sun-500" aria-hidden />
      {status === 'connecting' ? 'Connecting…' : 'Reconnecting… (updates every 5 s)'}
    </span>
  );
}
