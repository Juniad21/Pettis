// Search products.
// Feature: Marketplace.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import ModuleTiles from '@/components/ModuleTiles';
import { CATEGORIES, PET_TYPES, SORTS, cartQuantities, categoryMeta, MAX_CART_QTY } from '@/features/marketplace/utils/shopFormat';
import { EmptyState, ErrorBanner, FieldError, ModuleHeader, Pager } from '@/components/ui/CareUi';
import { ProductCard } from '@/features/marketplace/components/ShopUi';
import { flyToCart } from '@/features/marketplace/utils/flyToCart';
import SlideDeck from '@/components/ui/SlideDeck';
import OptionCards from '@/components/ui/OptionCards';
import { Skeleton } from '@/components/ui/Skeleton';
import Spinner from '@/components/ui/Spinner';
import { speciesEmoji } from '@/lib/media';
import Emoji from '@/components/ui/Emoji';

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
      setTimeout(() => flyToCart(product.id), 50); // once the cart button is on the screen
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
        icon="bags"
        tone="amber"
        pets={['dog', 'cat', 'bird']}
        title="Shop for your pet"
        subtitle="Find food, treats and supplies. Add them to the cart and pay when they arrive."
      >
        <Link href="/refills" className="btn-outline">
          <Emoji name="repeat" decorative /> My refills
        </Link>
        <Link href="/cart" className="btn-primary">
          <Emoji name="cart" decorative /> Cart{totalInCart > 0 ? ` (${totalInCart})` : ''}
        </Link>
      </ModuleHeader>

      <ModuleTiles of="shop" />

      <RecommendedStrip cartQty={cartQty} onAdd={addToCart} addingId={addingId} />

      <div className="card space-y-4 p-4">
        <div className="space-y-4">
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

          <OptionCards
            legend="Sort by"
            compact
            columns={4}
            options={SORTS}
            value={sort}
            onChange={(v) => {
              setSort(v);
              setPage(0);
            }}
          />
        </div>

        <OptionCards
          legend="Who is it for?"
          compact
          columns={4}
          options={[
            { value: '', label: 'Any pet', icon: 'world' },
            ...PET_TYPES.map((p) => ({ value: p.value, label: p.value === 'ALL' ? 'For every pet' : p.label, icon: p.icon })),
          ]}
          value={petType}
          onChange={(v) => {
            setPetType(v);
            setPage(0);
          }}
        />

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
          <label className="flex min-h-[44px] items-center gap-2 text-base text-slate-700">
            <input
              type="checkbox"
              className="h-5 w-5 accent-brand-700"
              checked={inStock}
              onChange={(e) => {
                setInStock(e.target.checked);
                setPage(0);
              }}
            />
            In stock only
          </label>
          <button type="button" className="text-btn ml-auto" onClick={resetFilters}>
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
              <Emoji name={categoryMeta(c.category).icon} decorative /> {c.label}
              {c.count !== undefined && <span className="opacity-70"> ({c.count})</span>}
            </CategoryChip>
          ))}
        </div>
      </div>

      {notice && (
        <div
          className={`flex flex-wrap items-center justify-between gap-2 rounded-lg px-3 py-2 text-sm ${
            notice.ok ? 'bg-mint-100 text-brand-800' : 'bg-danger-50 text-danger-700'
          }`}
          role="status"
        >
          <span>{notice.text}</span>
          {notice.ok && (
            <Link href="/cart" className="text-btn underline">
              View cart
            </Link>
          )}
        </div>
      )}

      <ErrorBanner message={error} onRetry={reload} />

      {loading && !data ? (
        <div className="auto-grid">
          <Skeleton className="h-72" />
          <Skeleton className="h-72" />
          <Skeleton className="h-72" />
          <Skeleton className="h-72" />
        </div>
      ) : items.length === 0 && !error ? (
        <EmptyState emoji="bags" title="No products found" action={{ label: 'Clear filters', onClick: resetFilters, icon: 'repeat' }}>
          Try another search, a different category, or clear the filters.
        </EmptyState>
      ) : (
        <ul className={`auto-grid ${loading ? 'opacity-60' : ''}`}>
          {items.map((p) => (
            <li key={p.id}>
              <ProductCard product={p} onAdd={addToCart} adding={addingId === p.id} inCart={cartQty[p.id]} />
            </li>
          ))}
        </ul>
      )}

      {data && data.totalElements > 0 && (
        <p className="text-center text-sm text-slate-600">
          {data.totalElements} product{data.totalElements === 1 ? '' : 's'}
        </p>
      )}
      <Pager page={page} totalPages={data?.totalPages} onChange={setPage} />

      {totalInCart > 0 && (
        <Link
          href="/cart"
          data-cart-target
          aria-label={`Open the cart, ${totalInCart} item${totalInCart === 1 ? '' : 's'}`}
          className="fixed bottom-28 right-5 z-20 flex h-16 w-16 items-center justify-center rounded-full bg-accent-600 shadow-lift transition-colors hover:bg-accent-700 lg:bottom-6"
        >
          <Emoji name="cart" size={32} decorative />
          <span className="absolute -right-1 -top-1 flex h-7 min-w-[1.75rem] items-center justify-center rounded-full bg-brand-700 px-1 text-sm font-extrabold text-white ring-2 ring-white">
            {totalInCart}
          </span>
        </Link>
      )}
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
      className={`min-h-[44px] rounded-full px-4 py-2 text-sm font-semibold transition ${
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
        <h2 className="text-lg font-bold text-brand-900">Recommended for {pet?.name || 'your pet'}</h2>
        {pets.length > 1 && (
          <OptionCards
            legend="Choose a pet"
            hideLegend
            compact
            columns={Math.min(5, Math.max(2, pets.length))}
            options={pets.map((p) => ({ value: String(p.id), label: p.name, icon: speciesEmoji(p.species) }))}
            value={petId}
            onChange={setPetId}
          />
        )}
      </div>
      {error ? (
        <p className="text-sm text-danger-700">{error}</p>
      ) : loading && !data ? (
        <Spinner />
      ) : data?.items?.length ? (
        <SlideDeck label="Recommended products" slideClass="w-64">
          {data.items.map((p) => (
            <ProductCard key={p.id} product={p} onAdd={onAdd} adding={addingId === p.id} inCart={cartQty[p.id]} />
          ))}
        </SlideDeck>
      ) : (
        <p className="text-sm text-slate-600">No recommendations yet.</p>
      )}
    </section>
  );
}
