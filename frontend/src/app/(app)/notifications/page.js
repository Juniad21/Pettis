'use client';

import { useCallback, useEffect, useState } from 'react';
import { useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import { timeAgo } from '@/lib/format';
import { EmptyState, ErrorBanner, ModuleHeader, Pager } from '@/components/care/CareUi';
import Spinner from '@/components/Spinner';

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

  async function open(n) {
    try {
      if (!n.read) await api(`/api/notifications/${n.id}/read`, { method: 'PATCH' });
    } catch {
      // still go there
    }
    if (n.link) router.push(n.link);
    else reload();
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
      <ModuleHeader badge="Notifications" title="Notifications" subtitle="Consultation, adoption and community updates.">
        {items.some((n) => !n.read) && (
          <button type="button" className="btn-outline" onClick={markAll}>
            Mark all as read
          </button>
        )}
      </ModuleHeader>

      <ErrorBanner message={error} onRetry={reload} />

      {loading && !data ? (
        <Spinner />
      ) : items.length === 0 && !error ? (
        <EmptyState emoji="🔔" title="No notifications yet" />
      ) : (
        <ul className={`card divide-y divide-slate-100 ${loading ? 'opacity-60' : ''}`}>
          {items.map((n) => (
            <li key={n.id}>
              <button
                type="button"
                onClick={() => open(n)}
                className={`flex w-full items-start gap-3 px-4 py-3 text-left hover:bg-slate-50 ${n.read ? '' : 'bg-brand-50/40'}`}
              >
                {!n.read && <span className="mt-1.5 h-2 w-2 shrink-0 rounded-full bg-brand-600" aria-label="Unread" />}
                <div className="min-w-0 flex-1">
                  <p className={`text-sm ${n.read ? 'text-slate-700' : 'font-semibold text-slate-900'}`}>{n.title}</p>
                  {n.body && <p className="line-clamp-2 text-sm text-slate-500">{n.body}</p>}
                </div>
                <span className="shrink-0 text-xs text-slate-400">{timeAgo(n.createdAt)}</span>
              </button>
            </li>
          ))}
        </ul>
      )}

      <Pager page={page} totalPages={data?.totalPages} onChange={setPage} />
    </div>
  );
}
