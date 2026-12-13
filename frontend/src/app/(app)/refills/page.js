'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import { formatDateTime } from '@/lib/format';
import { DUE_STATE, REFILL_GROUPS, SMART_NOTE, dueText, everyText, formatBDT, formatDay } from '@/lib/shopFormat';
import { EmptyState, ErrorBanner, ModuleHeader, StatusChip } from '@/components/care/CareUi';
import { ProductThumb } from '@/components/shop/ShopUi';
import RefillForm from '@/components/shop/RefillForm';
import Spinner from '@/components/Spinner';

export default function RefillsPage() {
  const router = useRouter();
  const [plans, setPlans] = useState(null);
  const [pets, setPets] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);
  const [creating, setCreating] = useState(false);
  const [bulkBusy, setBulkBusy] = useState(false);
  const [bulkResult, setBulkResult] = useState(null);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    api('/api/shop/refills')
      .then((list) => {
        if (cancelled) return;
        setPlans(list || []);
        setError('');
      })
      .catch((e) => !cancelled && setError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [reloadKey]);

  useEffect(() => {
    api('/api/pets')
      .then((list) => setPets(list || []))
      .catch(() => setPets([]));
  }, []);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  function replace(updated) {
    setPlans((list) => (list || []).map((p) => (p.id === updated.id ? updated : p)));
  }

  function remove(id) {
    setPlans((list) => (list || []).filter((p) => p.id !== id));
  }

  const list = plans || [];
  const due = list.filter((p) => p.dueState === 'OVERDUE' || p.dueState === 'DUE_SOON');

  async function reorderAllDue() {
    if (!due.length) return;
    setBulkBusy(true);
    setBulkResult(null);
    try {
      const res = await api('/api/shop/refills/bulk-reorder', {
        method: 'POST',
        body: { planIds: due.map((p) => p.id) },
      });
      if (res.skipped.length === 0) {
        router.push('/cart');
        return;
      }
      setBulkResult(res);
    } catch (e) {
      setBulkResult({ error: e.fieldErrors?.planIds || e.message });
    } finally {
      setBulkBusy(false);
    }
  }

  return (
    <div className="space-y-6">
      <ModuleHeader
        badge="Module 3 · Smart Refill"
        title="My refills"
        subtitle="Supplies you buy again and again. We remind you before they run out; you reorder in one tap."
      >
        {due.length > 0 && (
          <button type="button" className="btn-primary" onClick={reorderAllDue} disabled={bulkBusy}>
            {bulkBusy ? 'Adding…' : `🛒 Reorder all due (${due.length})`}
          </button>
        )}
        {!creating && (
          <button type="button" className="btn-outline" onClick={() => setCreating(true)}>
            + New refill plan
          </button>
        )}
      </ModuleHeader>

      <p className="text-sm text-slate-500">
        💡 {SMART_NOTE} Reordering only fills your cart; you still check out yourself (Cash on Delivery).
      </p>

      {bulkResult && (
        <div
          className={`space-y-1 rounded-lg px-3 py-2 text-sm ${
            bulkResult.error ? 'bg-red-50 text-red-700' : 'bg-amber-50 text-amber-800'
          }`}
          role="status"
        >
          {bulkResult.error ? (
            <p>{bulkResult.error}</p>
          ) : (
            <>
              <p className="font-semibold">
                Added {bulkResult.added} plan{bulkResult.added === 1 ? '' : 's'} to your cart.{' '}
                <Link href="/cart" className="underline">
                  Go to cart
                </Link>
              </p>
              <ul className="list-disc pl-5">
                {bulkResult.skipped.map((s) => (
                  <li key={s.planId}>
                    {s.productName}: {s.reason}
                  </li>
                ))}
              </ul>
            </>
          )}
        </div>
      )}

      {creating && (
        <RefillForm
          pets={pets}
          onCancel={() => setCreating(false)}
          onSaved={(plan) => {
            setCreating(false);
            setPlans((l) => [...(l || []), plan]);
          }}
        />
      )}

      <ErrorBanner message={error} onRetry={reload} />

      {loading && !plans ? (
        <Spinner />
      ) : list.length === 0 && !error ? (
        !creating && (
          <EmptyState emoji="🔁" title="No refill plans yet">
            Open a product in the{' '}
            <Link href="/marketplace" className="font-semibold text-brand-700 hover:underline">
              marketplace
            </Link>{' '}
            and choose “Set up auto-refill”, or create a plan here.
          </EmptyState>
        )
      ) : (
        REFILL_GROUPS.map((g) => {
          const group = list
            .filter((p) => p.dueState === g)
            .sort((a, b) => String(a.nextDueDate).localeCompare(String(b.nextDueDate)));
          if (!group.length) return null;
          return (
            <section key={g} className="space-y-3">
              <h2 className="text-lg font-bold text-slate-900">
                {DUE_STATE[g].emoji} {DUE_STATE[g].title}{' '}
                <span className="text-sm font-semibold text-slate-400">({group.length})</span>
              </h2>
              <ul className="grid gap-3 md:grid-cols-2">
                {group.map((p) => (
                  <li key={p.id}>
                    <RefillCard plan={p} pets={pets} onChange={replace} onDeleted={remove} />
                  </li>
                ))}
              </ul>
            </section>
          );
        })
      )}
    </div>
  );
}

function RefillCard({ plan: p, pets, onChange, onDeleted }) {
  const router = useRouter();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [editing, setEditing] = useState(false);

  async function run(fn) {
    setBusy(true);
    setError('');
    try {
      await fn();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  const reorder = () =>
    run(async () => {
      await api(`/api/shop/refills/${p.id}/reorder`, { method: 'POST' });
      router.push('/cart');
    });

  const togglePause = () =>
    run(async () => {
      onChange(await api(`/api/shop/refills/${p.id}/${p.status === 'PAUSED' ? 'resume' : 'pause'}`, { method: 'PATCH' }));
    });

  const remove = () => {
    if (!window.confirm(`Delete the refill plan for ${p.product.name}?`)) return;
    run(async () => {
      await api(`/api/shop/refills/${p.id}`, { method: 'DELETE' });
      onDeleted(p.id);
    });
  };

  if (editing) {
    return (
      <RefillForm
        plan={p}
        pets={pets}
        onCancel={() => setEditing(false)}
        onSaved={(saved) => {
          setEditing(false);
          onChange(saved);
        }}
      />
    );
  }

  return (
    <div className="card flex h-full flex-col gap-3 p-4">
      <div className="flex items-start gap-3">
        <Link href={`/marketplace/${p.product.id}`}>
          <ProductThumb product={p.product} size="h-14 w-14" text="text-2xl" />
        </Link>
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-2">
            <Link href={`/marketplace/${p.product.id}`} className="font-bold text-slate-900 hover:text-brand-700">
              {p.product.name}
            </Link>
            <StatusChip meta={DUE_STATE} value={p.dueState} />
          </div>
          <p className="text-xs text-slate-500">
            {p.quantity} × {p.product.packSizeLabel} · {formatBDT(p.product.price)} each
            {p.pet ? ` · for ${p.pet.name}` : ''}
          </p>
        </div>
      </div>

      <dl className="grid grid-cols-2 gap-x-3 gap-y-1 text-sm">
        <dt className="text-slate-500">Schedule</dt>
        <dd className="text-slate-800">
          {everyText(p.intervalDays)} <span className="text-xs text-slate-400">({p.mode === 'SMART' ? 'smart' : 'fixed'})</span>
        </dd>
        <dt className="text-slate-500">Next due</dt>
        <dd className="text-slate-800">
          {formatDay(p.nextDueDate)}
          {p.status !== 'PAUSED' && <span className="block text-xs text-slate-500">{dueText(p)}</span>}
        </dd>
        <dt className="text-slate-500">Last ordered</dt>
        <dd className="text-slate-800">{p.lastOrderedAt ? formatDateTime(p.lastOrderedAt) : 'Not yet'}</dd>
        <dt className="text-slate-500">Stock</dt>
        <dd className={p.product.inStock ? 'text-slate-800' : 'font-semibold text-red-600'}>
          {p.product.inStock ? `${p.product.stock} available` : 'Out of stock'}
        </dd>
      </dl>
      {p.mode === 'SMART' && (
        <p className="text-xs text-slate-500">
          {p.deliveriesTracked >= 3
            ? `Learned from your last ${p.deliveriesTracked} deliveries.`
            : p.dailyUsage != null
              ? `Estimated from ${Number(p.dailyUsage)} unit${Number(p.dailyUsage) === 1 ? '' : 's'} a day.`
              : 'Will learn from your deliveries.'}
        </p>
      )}

      {error && <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}

      <div className="mt-auto flex flex-wrap gap-2">
        <button type="button" className="btn-primary" onClick={reorder} disabled={busy || !p.product.inStock}>
          🛒 Reorder
        </button>
        <button type="button" className="btn-outline" onClick={togglePause} disabled={busy}>
          {p.status === 'PAUSED' ? 'Resume' : 'Pause'}
        </button>
        <button type="button" className="btn-outline" onClick={() => setEditing(true)} disabled={busy}>
          Edit
        </button>
        <button
          type="button"
          className="text-sm font-semibold text-red-600 hover:underline"
          onClick={remove}
          disabled={busy}
        >
          Delete
        </button>
      </div>
    </div>
  );
}
