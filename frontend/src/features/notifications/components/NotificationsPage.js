// The full list of notifications.
// Feature: Notifications.
'use client';

import { useCallback, useEffect, useState } from 'react';
import { useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import { notificationIcon } from '@/features/notifications/utils/notificationIcons';
import { ErrorBanner, Pager } from '@/components/ui/CareUi';
import Spinner from '@/components/ui/Spinner';
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import Emoji from '@/components/ui/Emoji';
import EmptyState from '@/components/ui/EmptyState';
import PageHeader from '@/components/ui/PageHeader';
import MessageButton from '@/features/bookings/components/MessageButton';
import { findBookingContact, isBookingNotification } from '@/features/bookings/utils/bookingContact';

const PAGE_SIZE = 20;

/** Full-page list of the in-app notifications (the bell shows only the latest). Uses /api/notifications. */
export default function NotificationsPage() {
  const router = useRouter();
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    api(`/api/notifications?page=${page}&size=${PAGE_SIZE}`)
      .then((res) => {
        if (cancelled) return;
        setData(res);
        setError('');
      })
      .catch((e) => !cancelled && setError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [page, reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  async function markRead(n) {
    try {
      if (!n.read) await api(`/api/notifications/${n.id}/read`, { method: 'PATCH' });
    } catch {
      // still go there
    }
  }

  async function open(n) {
    await markRead(n);
    if (n.link) router.push(n.link);
    else reload();
  }

  /** Who the Message button of a booking notification chats with. Pressing it also marks the notification read. */
  async function contactOf(n) {
    const userId = await findBookingContact(n);
    if (userId) await markRead(n);
    return userId;
  }

  async function markAll() {
    try {
      await api('/api/notifications/read-all', { method: 'PATCH' });
      reload();
    } catch (e) {
      setError(e.message);
    }
  }

  const items = data?.items || [];

  return (
    <div className="space-y-6">
      <PageHeader
        icon="bell"
        title="Notifications"
        subtitle="Everything that happened, newest first. Tap one to open it."
        action={items.some((n) => !n.read) ? { label: 'Mark all as read', onClick: markAll, icon: 'check' } : undefined}
        secondary={{ label: 'Notification settings', href: '/settings', icon: 'gear' }}
      />

      <ErrorBanner message={error} onRetry={reload} />

      {loading && !data ? (
        <Spinner />
      ) : items.length === 0 && !error ? (
        <EmptyState icon="bell" title="No notifications yet">
          Scans, messages, bookings and orders will show up here.
        </EmptyState>
      ) : (
        <ul className={`card divide-y divide-slate-100 ${loading ? 'opacity-60' : ''}`}>
          {items.map((n) => (
            <li key={n.id} className={`flex flex-wrap items-center hover:bg-mint-50 sm:flex-nowrap ${n.read ? '' : 'bg-mint-100'}`}>
              <button
                type="button"
                onClick={() => open(n)}
                className="flex w-full min-w-0 flex-wrap items-start gap-3 px-4 py-4 text-left sm:flex-nowrap"
              >
                <Emoji name={notificationIcon(n.type)} size={28} decorative className="shrink-0" />
                <div className="min-w-0 flex-1 basis-3/4 sm:basis-0">
                  <p className={`text-base ${n.read ? 'text-slate-700' : 'font-bold text-slate-900'}`}>
                    {n.title}
                    {!n.read && <span className="badge ml-2 bg-accent-600 text-white">New</span>}
                  </p>
                  {n.body && <p className="line-clamp-2 text-sm text-slate-600">{n.body}</p>}
                </div>
                <DateTimeBadge value={n.createdAt} column />
              </button>
              {isBookingNotification(n) && (
                <MessageButton getUserId={() => contactOf(n)} name={`about: ${n.body}`} className="px-4 pb-4 sm:max-w-[14rem] sm:shrink-0 sm:pb-0" />
              )}
            </li>
          ))}
        </ul>
      )}

      <Pager page={page} totalPages={data?.totalPages} onChange={setPage} />
    </div>
  );
}
