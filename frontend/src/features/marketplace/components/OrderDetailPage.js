// One order and where it is.
// Feature: Marketplace.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams } from 'next/navigation';
import { api } from '@/lib/api';
import { ORDER_STATUS, ORDER_STEPS, formatBDT } from '@/features/marketplace/utils/shopFormat';
import { EmptyState, ErrorBanner, StatusChip } from '@/components/ui/CareUi';
import { CodNote } from '@/features/marketplace/components/ShopUi';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import { confirmAction } from '@/components/ui/Modal';
import DateTimeBadge from '@/components/ui/DateTimeBadge';

export default function OrderDetailPage() {
  const { id } = useParams();
  const [order, setOrder] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [notFound, setNotFound] = useState(false);
  const [reloadKey, setReloadKey] = useState(0);
  const [busy, setBusy] = useState(false);
  const [actionError, setActionError] = useState('');

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    api(`/api/shop/orders/${id}`)
      .then((o) => {
        if (cancelled) return;
        setOrder(o);
        setError('');
      })
      .catch((e) => {
        if (cancelled) return;
        if (e.status === 404) setNotFound(true);
        else setError(e.message);
      })
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [id, reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  async function act(path, confirmText) {
    if (confirmText && !(await confirmAction(confirmText))) return;
    setBusy(true);
    setActionError('');
    try {
      setOrder(await api(`/api/shop/orders/${id}/${path}`, { method: 'PATCH' }));
    } catch (e) {
      setActionError(e.message);
    } finally {
      setBusy(false);
    }
  }

  if (loading && !order) return <Spinner />;
  if (notFound) {
    return (
      <EmptyState emoji="box" title="Order not found">
        <Link href="/orders" className="btn-outline">
          Back to my orders
        </Link>
      </EmptyState>
    );
  }
  if (!order) return <ErrorBanner message={error || 'Could not load this order.'} onRetry={reload} />;

  const o = order;
  const stepIndex = ORDER_STEPS.indexOf(o.status);

  return (
    <div className="space-y-6">
      <nav className="text-sm text-slate-600">
        <Link href="/orders" className="hover:text-brand-700">
          My orders
        </Link>{' '}
        / <span>#{o.id}</span>
      </nav>

      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <div className="flex flex-wrap items-center gap-2">
            <h1 className="text-3xl font-extrabold text-brand-900">Order #{o.id}</h1>
            <StatusChip meta={ORDER_STATUS} value={o.status} />
          </div>
          <p className="text-sm text-slate-600">Placed <DateTimeBadge value={o.createdAt} variant="text" /></p>
        </div>
        <div className="flex flex-wrap gap-2">
          {o.canCancel && (
            <button
              type="button"
              className="btn-outline"
              disabled={busy}
              onClick={() => act('cancel', `Cancel order #${o.id}?`)}
            >
              Cancel order
            </button>
          )}
          {o.canAdvance && (
            <button
              type="button"
              className="btn-outline border-dashed"
              disabled={busy}
              onClick={() => act('advance')}
              title="Demo only: moves the order to the next status"
            >
              Advance status (demo)
            </button>
          )}
        </div>
      </div>

      {actionError && <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{actionError}</p>}

      {o.status === 'CANCELLED' ? (
        <p className="rounded-lg bg-slate-100 px-3 py-2 text-sm text-slate-600">
          This order was cancelled. Nothing will be delivered and nothing is owed.
        </p>
      ) : (
        <ol className="grid grid-cols-3 gap-2" aria-label="Order progress">
          {ORDER_STEPS.map((s, i) => (
            <li
              key={s}
              className={`rounded-lg px-3 py-2 text-center text-sm font-semibold ${
                i <= stepIndex ? 'bg-brand-700 text-white' : 'bg-slate-100 text-slate-600'
              }`}
              aria-current={i === stepIndex ? 'step' : undefined}
            >
              {ORDER_STATUS[s].label}
            </li>
          ))}
        </ol>
      )}

      <div className="grid gap-6 lg:grid-cols-[1fr_340px]">
        <div className="card overflow-x-auto p-4">
          <table className="w-full text-sm">
            <thead>
              <tr className="border-b border-slate-100 text-left text-xs uppercase tracking-wide text-slate-600">
                <th className="py-2">Product</th>
                <th className="py-2 text-right">Price</th>
                <th className="py-2 text-right">Qty</th>
                <th className="py-2 text-right">Total</th>
              </tr>
            </thead>
            <tbody>
              {o.lines.map((l) => (
                <tr key={l.id} className="border-b border-slate-50">
                  <td className="py-2">
                    <Link href={`/marketplace/${l.productId}`} className="font-semibold text-slate-800 hover:text-brand-700">
                      {l.productName}
                    </Link>
                  </td>
                  <td className="py-2 text-right text-slate-600">{formatBDT(l.unitPrice)}</td>
                  <td className="py-2 text-right text-slate-600">{l.quantity}</td>
                  <td className="py-2 text-right font-semibold text-slate-900">{formatBDT(l.lineTotal)}</td>
                </tr>
              ))}
            </tbody>
            <tfoot>
              <tr>
                <td colSpan={3} className="pt-3 text-right font-bold text-slate-900">
                  Total ({o.itemCount} item{o.itemCount === 1 ? '' : 's'})
                </td>
                <td className="pt-3 text-right text-lg font-extrabold text-slate-900">{formatBDT(o.totalAmount)}</td>
              </tr>
            </tfoot>
          </table>
        </div>

        <div className="space-y-4">
          <div className="card space-y-1 p-4 text-sm">
            <h2 className="mb-1 font-bold text-brand-900">Delivery</h2>
            <p className="font-semibold text-slate-800">{o.deliveryName}</p>
            <p className="text-slate-600"><Emoji name="phone" decorative /> {o.deliveryPhone}</p>
            <p className="text-slate-600">
              {o.deliveryAddress}, {o.city}
            </p>
            {o.note && <p className="text-slate-600">Note: {o.note}</p>}
            {o.deliveredAt && <p className="text-brand-800">Delivered <DateTimeBadge value={o.deliveredAt} variant="text" /></p>}
          </div>
          <CodNote>
            Payment: Cash on Delivery. {o.status === 'DELIVERED' ? 'Paid on delivery.' : `Have ${formatBDT(o.totalAmount)} ready.`}
          </CodNote>
          {o.canAdvance && (
            <p className="text-sm text-slate-600">
              “Advance status” is a demo tool (there is no seller dashboard yet). Delivering an order updates your refill plans.
            </p>
          )}
        </div>
      </div>
    </div>
  );
}
