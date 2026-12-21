// The cart and the order form.
// Feature: Marketplace.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import { COD_NOTE, MAX_CART_QTY, formatBDT } from '@/features/marketplace/utils/shopFormat';
import { EmptyState, ErrorBanner, FieldError, ModuleHeader } from '@/components/ui/CareUi';
import { CodNote, ProductThumb, QuantityStepper } from '@/features/marketplace/components/ShopUi';
import Spinner from '@/components/ui/Spinner';
import { confirmAction } from '@/components/ui/Modal';
import Button from '@/components/ui/Button';
import OptionCards from '@/components/ui/OptionCards';
import Emoji from '@/components/ui/Emoji';

export default function CartPage() {
  const { user } = useAuth();
  const [cart, setCart] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);
  const [busyId, setBusyId] = useState(null);
  const [lineErrors, setLineErrors] = useState({});
  const [placed, setPlaced] = useState(null);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    api('/api/shop/cart')
      .then((c) => {
        if (cancelled) return;
        setCart(c);
        setError('');
      })
      .catch((e) => !cancelled && setError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  async function setQuantity(productId, quantity) {
    setBusyId(productId);
    setLineErrors((e) => ({ ...e, [productId]: '' }));
    try {
      setCart(await api(`/api/shop/cart/${productId}`, { method: 'PUT', body: { quantity } }));
    } catch (e) {
      setLineErrors((errs) => ({ ...errs, [productId]: e.fieldErrors?.quantity || e.message }));
    } finally {
      setBusyId(null);
    }
  }

  async function clearCart() {
    if (!(await confirmAction('Remove everything from your cart?'))) return;
    setBusyId('all');
    try {
      setCart(await api('/api/shop/cart', { method: 'DELETE' }));
      setLineErrors({});
    } catch (e) {
      setError(e.message);
    } finally {
      setBusyId(null);
    }
  }

  if (placed) {
    return (
      <div className="mx-auto max-w-xl space-y-4">
        <div className="card flex flex-col items-center px-6 py-10 text-center">
          <div className="text-5xl" aria-hidden="true">
            <Emoji name="party" decorative />
          </div>
          <h1 className="mt-3 text-2xl font-extrabold text-brand-900">Order #{placed.id} placed</h1>
          <p className="mt-1 text-sm text-slate-600">
            Total {formatBDT(placed.totalAmount)} for {placed.itemCount} item{placed.itemCount === 1 ? '' : 's'}.
            Pay cash when it arrives.
          </p>
          <div className="mt-5 flex flex-wrap justify-center gap-2">
            <Link href={`/orders/${placed.id}`} className="btn-primary">
              View order
            </Link>
            <Link href="/marketplace" className="btn-outline">
              Keep shopping
            </Link>
          </div>
        </div>
      </div>
    );
  }

  const items = cart?.items || [];

  return (
    <div className="space-y-6">
      <ModuleHeader icon="cart" tone="amber" title="Your cart" subtitle="Check your items, then place the order. You pay when it arrives.">
        <Link href="/marketplace" className="btn-outline">
          ← Keep shopping
        </Link>
      </ModuleHeader>

      <ErrorBanner message={error} onRetry={reload} />

      {loading && !cart ? (
        <Spinner />
      ) : items.length === 0 && !error ? (
        <EmptyState emoji="cart" title="Your cart is empty" action={{ label: 'Go to the shop', href: '/marketplace', icon: 'bags' }}>
          Find something your pet will love, or reorder from your{' '}
          <Link href="/refills" className="font-semibold text-brand-700 hover:underline">
            refill plans
          </Link>
          .
        </EmptyState>
      ) : (
        cart && (
          <div className="grid gap-6 lg:grid-cols-[1fr_380px]">
            <div className="space-y-3">
              <ul className="space-y-3">
                {items.map((i) => (
                  <li key={i.productId} className="card flex flex-wrap items-center gap-4 p-3">
                    <Link href={`/marketplace/${i.productId}`}>
                      <ProductThumb product={i} size="h-16 w-16" text="text-3xl" />
                    </Link>
                    <div className="min-w-0 flex-1">
                      <Link href={`/marketplace/${i.productId}`} className="font-bold text-slate-900 hover:text-brand-700">
                        {i.name}
                      </Link>
                      <p className="text-sm text-slate-600">
                        {i.packSizeLabel} · {formatBDT(i.unitPrice)} each
                      </p>
                      {!i.available && (
                        <p className="mt-1 text-sm font-semibold text-danger-700">
                          {!i.active
                            ? 'No longer available. Remove it to check out.'
                            : i.stock <= 0
                              ? 'Out of stock. Remove it to check out.'
                              : `Only ${i.stock} left. Lower the quantity to check out.`}
                        </p>
                      )}
                      {lineErrors[i.productId] && (
                        <p className="mt-1 text-sm text-danger-700">{lineErrors[i.productId]}</p>
                      )}
                    </div>
                    <QuantityStepper
                      value={i.quantity}
                      min={1}
                      max={Math.max(1, Math.min(MAX_CART_QTY, Math.max(i.stock, i.quantity)))}
                      onChange={(q) => setQuantity(i.productId, q)}
                      disabled={busyId !== null}
                    />
                    <span className="w-28 text-right font-bold text-slate-900">{formatBDT(i.lineTotal)}</span>
                    <button
                      type="button"
                      className="min-h-[44px] px-2 text-sm font-semibold text-danger-700 hover:underline"
                      onClick={() => setQuantity(i.productId, 0)}
                      disabled={busyId !== null}
                    >
                      <Emoji name="trash" decorative /> Remove
                    </button>
                  </li>
                ))}
              </ul>
              <button
                type="button"
                className="min-h-[44px] px-2 text-sm font-semibold text-slate-600 hover:text-danger-700"
                onClick={clearCart}
                disabled={busyId !== null}
              >
                Clear cart
              </button>
            </div>

            <div className="space-y-4">
              <div className="card space-y-2 p-4">
                <h2 className="font-bold text-brand-900">Order summary</h2>
                <div className="flex justify-between text-sm text-slate-600">
                  <span>
                    Items ({cart.itemCount})
                  </span>
                  <span>{formatBDT(cart.subtotal)}</span>
                </div>
                <div className="flex justify-between border-t border-slate-100 pt-2 text-lg font-extrabold text-slate-900">
                  <span>Total</span>
                  <span>{formatBDT(cart.total)}</span>
                </div>
                <p className="text-sm text-slate-600">Prices are in Bangladeshi Taka and use today&apos;s prices.</p>
              </div>
              <CheckoutForm user={user} cart={cart} onPlaced={setPlaced} onCartChanged={reload} />
            </div>
          </div>
        )
      )}
    </div>
  );
}

function CheckoutForm({ user, cart, onPlaced, onCartChanged }) {
  const [form, setForm] = useState({
    deliveryName: user?.fullName || '',
    deliveryPhone: user?.phone || '',
    deliveryAddress: '',
    city: '',
    note: '',
  });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});

  const set = (key) => (e) => setForm((f) => ({ ...f, [key]: e.target.value }));

  async function submit(e) {
    e.preventDefault();
    setBusy(true);
    setError('');
    setFieldErrors({});
    try {
      onPlaced(await api('/api/shop/orders', { method: 'POST', body: form }));
    } catch (err) {
      setError(err.fieldErrors?.cart || err.message);
      setFieldErrors(err.fieldErrors || {});
      if (err.status === 409) onCartChanged();
    } finally {
      setBusy(false);
    }
  }

  return (
    <form onSubmit={submit} className="card space-y-3 p-4" noValidate>
      <h2 className="font-bold text-brand-900">Delivery details</h2>
      <div>
        <label className="label" htmlFor="c-name">
          Receiver name
        </label>
        <input id="c-name" className="input" maxLength={100} value={form.deliveryName} onChange={set('deliveryName')} />
        <FieldError errors={fieldErrors} name="deliveryName" />
      </div>
      <div>
        <label className="label" htmlFor="c-phone">
          Phone
        </label>
        <input
          id="c-phone"
          className="input"
          type="tel"
          maxLength={20}
          placeholder="01XXX-XXXXXX"
          value={form.deliveryPhone}
          onChange={set('deliveryPhone')}
        />
        <FieldError errors={fieldErrors} name="deliveryPhone" />
      </div>
      <div>
        <label className="label" htmlFor="c-address">
          Address
        </label>
        <textarea
          id="c-address"
          className="input"
          rows={3}
          maxLength={250}
          placeholder="House, road, area"
          value={form.deliveryAddress}
          onChange={set('deliveryAddress')}
        />
        <FieldError errors={fieldErrors} name="deliveryAddress" />
      </div>
      <div>
        <label className="label" htmlFor="c-city">
          City
        </label>
        <input id="c-city" className="input" maxLength={60} placeholder="Dhaka" value={form.city} onChange={set('city')} />
        <FieldError errors={fieldErrors} name="city" />
      </div>
      <div>
        <label className="label" htmlFor="c-note">
          Note for delivery <span className="font-normal text-slate-600">(optional)</span>
        </label>
        <input id="c-note" className="input" maxLength={300} value={form.note} onChange={set('note')} />
        <FieldError errors={fieldErrors} name="note" />
      </div>

      <OptionCards
        legend="How will you pay?"
        columns={2}
        options={[{ value: 'COD', label: 'Cash on delivery', hint: 'Pay when it arrives', icon: 'cash' }]}
        value="COD"
        onChange={() => {}}
      />
      <CodNote>{COD_NOTE}</CodNote>

      {error && <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>}

      <Button type="submit" variant="accent" icon="cart" full loading={busy} disabled={!cart.canCheckout}>
        {`Place order · ${formatBDT(cart.total)}`}
      </Button>
      {!cart.canCheckout && (
        <p className="text-sm text-danger-700">Fix the items marked in red before placing the order.</p>
      )}
    </form>
  );
}
