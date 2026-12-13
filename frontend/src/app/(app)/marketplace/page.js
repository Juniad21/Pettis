'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { CATEGORIES, PET_TYPES, SORTS, cartQuantities, categoryMeta, MAX_CART_QTY } from '@/lib/shopFormat';
import { EmptyState, ErrorBanner, FieldError, ModuleHeader, Pager } from '@/components/care/CareUi';
import { ProductCard } from '@/components/shop/ShopUi';
import Spinner from '@/components/Spinner';

const PAGE_SIZE = 12;

export default function MarketplacePage() {
  // Filters. Text inputs are debounced (300 ms) before they reach the query.
  const [q, setQ] = useState('');
  const [minPrice, setMinPrice] = useState('');
  const [maxPrice, setMaxPrice] = useState('');
  const [debounced, setDebounced] = useState({ q: '', minPrice: '', maxPrice: '' });
  const [category, setCategory] = useState('');
  const [petType, setPetType] = useState('');
  const [inStock, setInStock] = useState(false);
  const [sort, setSort] = useState('newest');
  const [page, setPage] = useState(0);

  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [reloadKey, setReloadKey] = useState(0);

  const [categories, setCategories] = useState([]);
  const [cartQty, setCartQty] = useState({});
  const [addingId, setAddingId] = useState(null);
  const [notice, setNotice] = useState(null);

  useEffect(() => {
    const t = setTimeout(() => {
      setDebounced({ q: q.trim(), minPrice: minPrice.trim(), maxPrice: maxPrice.trim() });
      setPage(0);
    }, 300);
    return () => clearTimeout(t);
  }, [q, minPrice, maxPrice]);

  useEffect(() => {
    api('/api/shop/categories')
      .then(setCategories)
      .catch(() => setCategories([]));
    api('/api/shop/cart')
      .then((c) => setCartQty(cartQuantities(c)))
      .catch(() => {});
  }, []);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    const params = new URLSearchParams({ page: String(page), size: String(PAGE_SIZE), sort });
    if (debounced.q) params.set('q', debounced.q);
    if (category) params.set('category', category);
    if (petType) params.set('petType', petType);
    if (debounced.minPrice) params.set('minPrice', debounced.minPrice);
    if (debounced.maxPrice) params.set('maxPrice', debounced.maxPrice);
    if (inStock) params.set('inStock', 'true');
    api(`/api/shop/products?${params}`)
      .then((res) => {
        if (cancelled) return;
        setData(res);
        setError('');
        setFieldErrors({});
      })
      .catch((e) => {
        if (cancelled) return;
        setError(e.message);
        setFieldErrors(e.fieldErrors || {});
      })
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [debounced, category, petType, inStock, sort, page, reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  async function addToCart(product) {
    const current = cartQty[product.id] || 0;
    if (current >= MAX_CART_QTY) {
      setNotice({ ok: false, text: `You already have the most you can order of ${product.name}.` });
      return;
    }
    setAddingId(product.id);
    setNotice(null);
    try {
      const cart = await api(`/api/shop/cart/${product.id}`, { method: 'PUT', body: { quantity: current + 1 } });
      setCartQty(cartQuantities(cart));
      setNotice({ ok: true, text: `${product.name} added to your cart.` });
    } catch (e) {
      setNotice({ ok: false, text: e.fieldErrors?.quantity || e.message });
    } finally {
      setAddingId(null);
    }
  }

  function resetFilters() {
    setQ('');
    setMinPrice('');
    setMaxPrice('');
    setCategory('');
    setPetType('');
    setInStock(false);
    setSort('newest');
    setPage(0);
  }

  const items = data?.items || [];
  const totalInCart = Object.values(cartQty).reduce((a, b) => a + b, 0);
  const allCount = categories.reduce((a, c) => a + c.count, 0);

  return (
    <div className="space-y-6">
      <ModuleHeader
        badge="Module 3 · Marketplace"
        title="Pettis marketplace"
        subtitle="Food, treats and supplies for your pets. Cash on Delivery only."
      >
        <Link href="/refills" className="btn-outline">
          🔁 My refills
        </Link>
        <Link href="/cart" className="btn-primary">
          🛒 Cart{totalInCart > 0 ? ` (${totalInCart})` : ''}
        </Link>
      </ModuleHeader>

      <RecommendedStrip cartQty={cartQty} onAdd={addToCart} addingId={addingId} />

      <div className="card space-y-4 p-4">
        <div className="grid gap-3 md:grid-cols-[1fr_auto_auto]">
          <div>
            <label className="label" htmlFor="m-q">
              Search
            </label>
            <input
              id="m-q"
              type="search"
              className="input"
              placeholder="Search by name or category, e.g. kitten food"
              value={q}
              maxLength={80}
              onChange={(e) => setQ(e.target.value)}
            />
            <FieldError errors={fieldErrors} name="q" />
          </div>
          <div>
            <label className="label" htmlFor="m-pet">
              Pet
            </label>
            <select
              id="m-pet"
              className="input"
              value={petType}
              onChange={(e) => {
                setPetType(e.target.value);
                setPage(0);
              }}
            >
              <option value="">Any pet</option>
              {PET_TYPES.map((p) => (
                <option key={p.value} value={p.value}>
                  {p.emoji} {p.label}
                </option>
              ))}
            </select>
          </div>
          <div>
            <label className="label" htmlFor="m-sort">
              Sort
            </label>
            <select
              id="m-sort"
              className="input"
              value={sort}
              onChange={(e) => {
                setSort(e.target.value);
                setPage(0);
              }}
            >
              {SORTS.map((s) => (
                <option key={s.value} value={s.value}>
                  {s.label}
                </option>
              ))}
            </select>
          </div>
        </div>

        <div className="flex flex-wrap items-end gap-3">
          <div>
            <label className="label" htmlFor="m-min">
              Min price (৳)
            </label>
            <input
              id="m-min"
              type="number"
              min={0}
              className="input w-32"
              value={minPrice}
              onChange={(e) => setMinPrice(e.target.value)}
            />
            <FieldError errors={fieldErrors} name="minPrice" />
          </div>
          <div>
            <label className="label" htmlFor="m-max">
              Max price (৳)
            </label>
            <input
              id="m-max"
              type="number"
              min={0}
              className="input w-32"
              value={maxPrice}
              onChange={(e) => setMaxPrice(e.target.value)}
            />
            <FieldError errors={fieldErrors} name="maxPrice" />
          </div>
          <label className="flex items-center gap-2 pb-2 text-sm text-slate-700">
            <input
              type="checkbox"
              checked={inStock}
              onChange={(e) => {
                setInStock(e.target.checked);
                setPage(0);
              }}
            />
            In stock only
          </label>
          <button type="button" className="ml-auto pb-2 text-sm font-semibold text-brand-700 hover:underline" onClick={resetFilters}>
            Clear filters
          </button>
        </div>

        <div className="flex flex-wrap gap-2" role="tablist" aria-label="Categories">
          <CategoryChip active={!category} onClick={() => { setCategory(''); setPage(0); }}>
            All {categories.length > 0 && <span className="opacity-70">({allCount})</span>}
          </CategoryChip>
          {(categories.length ? categories : CATEGORIES.map((c) => ({ category: c.value, label: c.label }))).map((c) => (
            <CategoryChip
              key={c.category}
              active={category === c.category}
              onClick={() => {
                setCategory(c.category);
                setPage(0);
              }}
            >
              {categoryMeta(c.category).emoji} {c.label}
              {c.count !== undefined && <span className="opacity-70"> ({c.count})</span>}
            </CategoryChip>
          ))}
        </div>
      </div>

      {notice && (
        <div
          className={`flex flex-wrap items-center justify-between gap-2 rounded-lg px-3 py-2 text-sm ${
            notice.ok ? 'bg-emerald-50 text-emerald-800' : 'bg-red-50 text-red-700'
          }`}
          role="status"
        >
          <span>{notice.text}</span>
          {notice.ok && (
            <Link href="/cart" className="font-semibold underline">
              View cart
            </Link>
          )}
        </div>
      )}

      <ErrorBanner message={error} onRetry={reload} />

      {loading && !data ? (
        <Spinner />
      ) : items.length === 0 && !error ? (
        <EmptyState emoji="🛍️" title="No products found">
          Try another search, a different category, or clear the filters.
        </EmptyState>
      ) : (
        <ul className={`grid gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4 ${loading ? 'opacity-60' : ''}`}>
          {items.map((p) => (
            <li key={p.id}>
              <ProductCard product={p} onAdd={addToCart} adding={addingId === p.id} inCart={cartQty[p.id]} />
            </li>
          ))}
        </ul>
      )}

      {data && data.totalElements > 0 && (
        <p className="text-center text-xs text-slate-500">
          {data.totalElements} product{data.totalElements === 1 ? '' : 's'}
        </p>
      )}
      <Pager page={page} totalPages={data?.totalPages} onChange={setPage} />
    </div>
  );
}

function CategoryChip({ active, onClick, children }) {
  return (
    <button
      type="button"
      role="tab"
      aria-selected={active}
      onClick={onClick}
      className={`rounded-full px-3 py-1.5 text-sm font-semibold transition ${
        active ? 'bg-brand-700 text-white' : 'bg-white text-slate-600 ring-1 ring-slate-200 hover:bg-slate-50'
      }`}
    >
      {children}
    </button>
  );
}

/** "Recommended for {pet}" with a pet dropdown; hidden when the owner has no pets. */
function RecommendedStrip({ cartQty, onAdd, addingId }) {
  const [pets, setPets] = useState([]);
  const [petId, setPetId] = useState('');
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    api('/api/pets')
      .then((list) => {
        setPets(list || []);
        if (list?.length) setPetId(String(list[0].id));
      })
      .catch(() => setPets([]));
  }, []);

  useEffect(() => {
    if (!petId) return undefined;
    let cancelled = false;
    setLoading(true);
    api(`/api/shop/recommended?petId=${petId}`)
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
  }, [petId]);

  if (!pets.length) return null;
  const pet = pets.find((p) => String(p.id) === petId);

  return (
    <section className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="text-lg font-bold text-slate-900">Recommended for {pet?.name || 'your pet'}</h2>
        {pets.length > 1 && (
          <select
            className="input w-auto"
            aria-label="Choose a pet"
            value={petId}
            onChange={(e) => setPetId(e.target.value)}
          >
            {pets.map((p) => (
              <option key={p.id} value={p.id}>
                {p.name}
              </option>
            ))}
          </select>
        )}
      </div>
      {error ? (
        <p className="text-sm text-red-600">{error}</p>
      ) : loading && !data ? (
        <Spinner />
      ) : data?.items?.length ? (
        <ul className={`flex snap-x gap-4 overflow-x-auto pb-2 ${loading ? 'opacity-60' : ''}`}>
          {data.items.map((p) => (
            <li key={p.id} className="w-56 shrink-0 snap-start">
              <ProductCard product={p} onAdd={onAdd} adding={addingId === p.id} inCart={cartQty[p.id]} />
            </li>
          ))}
        </ul>
      ) : (
        <p className="text-sm text-slate-500">No recommendations yet.</p>
      )}
    </section>
  );
}
