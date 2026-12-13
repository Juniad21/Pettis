'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { formatDateTime } from '@/lib/format';
import { ORDER_STATUS, formatBDT } from '@/lib/shopFormat';
import { EmptyState, ErrorBanner, ModuleHeader, Pager, StatusChip } from '@/components/care/CareUi';
import Spinner from '@/components/Spinner';

const PAGE_SIZE = 10;

export default function OrdersPage() {
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    api(`/api/shop/orders?page=${page}&size=${PAGE_SIZE}`)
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

  function replace(updated) {
    setData((d) => (d ? { ...d, items: d.items.map((o) => (o.id === updated.id ? updated : o)) } : d));
  }

  const items = data?.items || [];

  return (
    <div className="space-y-6">
      <ModuleHeader badge="Module 3 · Marketplace" title="My orders" subtitle="Your marketplace orders. All are Cash on Delivery.">
        <Link href="/marketplace" className="btn-primary">
          🛍️ Shop
        </Link>
      </ModuleHeader>

      <ErrorBanner message={error} onRetry={reload} />

      {loading && !data ? (
        <Spinner />
      ) : items.length === 0 && !error ? (
        <EmptyState emoji="📦" title="No orders yet">
          Add products to your cart and place your first Cash on Delivery order.
        </EmptyState>
      ) : (
        <ul className={`space-y-3 ${loading ? 'opacity-60' : ''}`}>
          {items.map((o) => (
            <li key={o.id}>
              <OrderCard order={o} onChange={replace} />
            </li>
          ))}
        </ul>
      )}

      <Pager page={page} totalPages={data?.totalPages} onChange={setPage} />
    </div>
  );
}

function OrderCard({ order: o, onChange }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const names = o.lines.map((l) => `${l.quantity} × ${l.productName}`);

  async function cancel() {
    if (!window.confirm(`Cancel order #${o.id}?`)) return;
    setBusy(true);
    setError('');
    try {
      onChange(await api(`/api/shop/orders/${o.id}/cancel`, { method: 'PATCH' }));
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="card space-y-2 p-4">
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div>
          <div className="flex flex-wrap items-center gap-2">
            <Link href={`/orders/${o.id}`} className="font-bold text-slate-900 hover:text-brand-700">
              Order #{o.id}
            </Link>
            <StatusChip meta={ORDER_STATUS} value={o.status} />
          </div>
          <p className="text-xs text-slate-500">
            {formatDateTime(o.createdAt)} · {o.itemCount} item{o.itemCount === 1 ? '' : 's'} · Cash on Delivery
          </p>
        </div>
        <span className="text-lg font-extrabold text-slate-900">{formatBDT(o.totalAmount)}</span>
      </div>
      <p className="truncate text-sm text-slate-600">
        {names.slice(0, 3).join(', ')}
        {names.length > 3 ? ` and ${names.length - 3} more` : ''}
      </p>
      {error && <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}
      <div className="flex flex-wrap gap-2">
        <Link href={`/orders/${o.id}`} className="btn-outline">
          Details
        </Link>
        {o.canCancel && (
          <button type="button" className="btn-outline" onClick={cancel} disabled={busy}>
            {busy ? 'Cancelling…' : 'Cancel order'}
          </button>
        )}
      </div>
    </div>
  );
}
