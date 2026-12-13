'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams } from 'next/navigation';
import { api } from '@/lib/api';
import {
  COD_NOTE,
  MAX_CART_QTY,
  cartQuantities,
  categoryMeta,
  formatBDT,
  formatDay,
  petTypeMeta,
} from '@/lib/shopFormat';
import { EmptyState, ErrorBanner, FieldError } from '@/components/care/CareUi';
import { CodNote, ProductCard, ProductThumb, QuantityStepper, StockBadge } from '@/components/shop/ShopUi';
import RefillForm from '@/components/shop/RefillForm';
import Spinner from '@/components/Spinner';

export default function ProductPage() {
  const { id } = useParams();
  const [product, setProduct] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [notFound, setNotFound] = useState(false);
  const [reloadKey, setReloadKey] = useState(0);

  const [cartQty, setCartQty] = useState({});
  const [qty, setQty] = useState(1);
  const [adding, setAdding] = useState(false);
  const [addError, setAddError] = useState({});
  const [notice, setNotice] = useState('');

  const [pets, setPets] = useState([]);
  const [refillOpen, setRefillOpen] = useState(false);
  const [refillSaved, setRefillSaved] = useState(null);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setNotFound(false);
    api(`/api/shop/products/${id}`)
      .then((p) => {
        if (cancelled) return;
        setProduct(p);
        setError('');
        setQty(1);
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

  useEffect(() => {
    api('/api/shop/cart')
      .then((c) => setCartQty(cartQuantities(c)))
      .catch(() => {});
    api('/api/pets')
      .then((list) => setPets(list || []))
      .catch(() => setPets([]));
  }, []);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  async function addToCart() {
    const current = cartQty[product.id] || 0;
    setAdding(true);
    setAddError({});
    setNotice('');
    try {
      const cart = await api(`/api/shop/cart/${product.id}`, {
        method: 'PUT',
        body: { quantity: current + qty },
      });
      setCartQty(cartQuantities(cart));
      setNotice(`${qty} × ${product.name} added to your cart.`);
    } catch (e) {
      setAddError(e.fieldErrors?.quantity ? e.fieldErrors : { quantity: e.message });
    } finally {
      setAdding(false);
    }
  }

  async function addRelated(p) {
    const current = cartQty[p.id] || 0;
    try {
      const cart = await api(`/api/shop/cart/${p.id}`, { method: 'PUT', body: { quantity: current + 1 } });
      setCartQty(cartQuantities(cart));
      setNotice(`${p.name} added to your cart.`);
    } catch (e) {
      setNotice('');
      setAddError({ quantity: e.fieldErrors?.quantity || e.message });
    }
  }

  if (loading && !product) return <Spinner />;
  if (notFound) {
    return (
      <EmptyState emoji="🔍" title="Product not found">
        It may have been removed.{' '}
        <Link href="/marketplace" className="font-semibold text-brand-700 hover:underline">
          Back to the marketplace
        </Link>
      </EmptyState>
    );
  }
  if (!product) return <ErrorBanner message={error || 'Could not load this product.'} onRetry={reload} />;

  const p = product;
  const cat = categoryMeta(p.category);
  const pet = petTypeMeta(p.petType);
  const inCart = cartQty[p.id] || 0;
  const maxAdd = Math.max(0, Math.min(MAX_CART_QTY - inCart, p.stock - inCart));

  return (
    <div className="space-y-6">
      <nav className="text-sm text-slate-500">
        <Link href="/marketplace" className="hover:text-brand-700">
          Marketplace
        </Link>{' '}
        / <span>{cat.label}</span>
      </nav>

      <ErrorBanner message={error} onRetry={reload} />

      <div className="card grid gap-6 p-5 md:grid-cols-2">
        <ProductThumb product={p} size="h-72 w-full" text="text-8xl" />
        <div className="space-y-4">
          <div>
            <p className="text-xs font-semibold uppercase tracking-wide text-slate-400">
              {cat.emoji} {cat.label} · {pet.emoji} {pet.label}
              {p.brand ? ` · ${p.brand}` : ''}
            </p>
            <h1 className="mt-1 text-3xl font-extrabold text-slate-900">{p.name}</h1>
            <p className="text-sm text-slate-500">{p.packSizeLabel}</p>
          </div>
          <div className="flex flex-wrap items-center gap-3">
            <span className="text-3xl font-extrabold text-slate-900">{formatBDT(p.price)}</span>
            <StockBadge stock={p.stock} />
            {inCart > 0 && <span className="badge bg-brand-50 text-brand-700">{inCart} in your cart</span>}
          </div>
          {p.description && <p className="text-sm leading-relaxed text-slate-700">{p.description}</p>}

          {p.inStock ? (
            <div className="space-y-2">
              <div className="flex flex-wrap items-center gap-3">
                <QuantityStepper
                  value={Math.min(qty, Math.max(maxAdd, 1))}
                  min={1}
                  max={Math.max(maxAdd, 1)}
                  onChange={setQty}
                  disabled={adding || maxAdd === 0}
                />
                <button type="button" className="btn-primary" onClick={addToCart} disabled={adding || maxAdd === 0}>
                  {adding ? 'Adding…' : maxAdd === 0 ? 'Cart limit reached' : '🛒 Add to cart'}
                </button>
                {inCart > 0 && (
                  <Link href="/cart" className="text-sm font-semibold text-brand-700 hover:underline">
                    Go to cart →
                  </Link>
                )}
              </div>
              <FieldError errors={addError} name="quantity" />
              {notice && <p className="text-sm text-emerald-700">{notice}</p>}
            </div>
          ) : (
            <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">
              This product is out of stock right now. You can still set up a refill plan for later.
            </p>
          )}

          <CodNote>{COD_NOTE}</CodNote>

          <div className="border-t border-slate-100 pt-4">
            {refillSaved ? (
              <p className="rounded-lg bg-emerald-50 px-3 py-2 text-sm text-emerald-800">
                Refill plan saved. Next refill is due {formatDay(refillSaved)}.{' '}
                <Link href="/refills" className="font-semibold underline">
                  See my refills
                </Link>
              </p>
            ) : !refillOpen ? (
              <button type="button" className="btn-outline" onClick={() => setRefillOpen(true)}>
                🔁 Set up auto-refill
              </button>
            ) : null}
          </div>
        </div>
      </div>

      {refillOpen && !refillSaved && (
        <RefillForm
          product={p}
          pets={pets}
          onCancel={() => setRefillOpen(false)}
          onSaved={(plan) => {
            setRefillOpen(false);
            setRefillSaved(plan.nextDueDate);
          }}
        />
      )}

      {p.related?.length > 0 && (
        <section className="space-y-3">
          <h2 className="text-lg font-bold text-slate-900">More in {cat.label}</h2>
          <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {p.related.map((r) => (
              <li key={r.id}>
                <ProductCard product={r} onAdd={addRelated} inCart={cartQty[r.id]} />
              </li>
            ))}
          </ul>
        </section>
      )}
    </div>
  );
}
