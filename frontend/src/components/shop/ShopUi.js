'use client';

// Small building blocks for the Module 3 marketplace and Smart Refill pages (Anik).

import Link from 'next/link';
import { categoryMeta, formatBDT, petTypeMeta } from '@/lib/shopFormat';

/** Product image, or a category icon placeholder when there is none. */
export function ProductThumb({ product, size = 'h-36 w-full', text = 'text-5xl' }) {
  const meta = categoryMeta(product?.category);
  if (product?.imageUrl) {
    // eslint-disable-next-line @next/next/no-img-element
    return <img src={product.imageUrl} alt="" className={`${size} rounded-xl object-cover`} />;
  }
  return (
    <div className={`${size} ${meta.tint} flex items-center justify-center rounded-xl`} aria-hidden="true">
      <span className={text}>{meta.emoji}</span>
    </div>
  );
}

export function StockBadge({ stock }) {
  if (stock <= 0) return <span className="badge bg-red-50 text-red-700">Out of stock</span>;
  if (stock <= 5) return <span className="badge bg-amber-50 text-amber-700">Only {stock} left</span>;
  return <span className="badge bg-emerald-50 text-emerald-700">In stock</span>;
}

export function ProductCard({ product: p, onAdd, adding, inCart }) {
  const pet = petTypeMeta(p.petType);
  return (
    <div className="card flex h-full flex-col p-3">
      <Link href={`/marketplace/${p.id}`} className="block">
        <ProductThumb product={p} />
      </Link>
      <div className="mt-3 flex flex-1 flex-col">
        <p className="text-[11px] font-semibold uppercase tracking-wide text-slate-400">
          {categoryMeta(p.category).label} · {pet.emoji} {pet.label}
        </p>
        <Link href={`/marketplace/${p.id}`} className="mt-0.5 font-bold text-slate-900 hover:text-brand-700">
          {p.name}
        </Link>
        <p className="text-xs text-slate-500">{p.packSizeLabel}</p>
        <div className="mt-auto flex items-center justify-between gap-2 pt-3">
          <span className="text-lg font-extrabold text-slate-900">{formatBDT(p.price)}</span>
          <StockBadge stock={p.stock} />
        </div>
        {onAdd && (
          <button
            type="button"
            className="btn-primary mt-3 w-full"
            disabled={!p.inStock || adding}
            onClick={() => onAdd(p)}
          >
            {!p.inStock ? 'Out of stock' : adding ? 'Adding…' : inCart ? `Add another (${inCart} in cart)` : 'Add to cart'}
          </button>
        )}
      </div>
    </div>
  );
}

export function QuantityStepper({ value, min = 1, max = 20, onChange, disabled, label = 'Quantity' }) {
  const v = Number(value) || 0;
  return (
    <div className="inline-flex items-center rounded-lg ring-1 ring-slate-200" role="group" aria-label={label}>
      <button
        type="button"
        className="px-3 py-1.5 text-lg font-bold text-slate-600 disabled:opacity-40"
        onClick={() => onChange(Math.max(min, v - 1))}
        disabled={disabled || v <= min}
        aria-label="Decrease"
      >
        −
      </button>
      <span className="min-w-[2.5rem] text-center text-sm font-semibold text-slate-800" aria-live="polite">
        {v}
      </span>
      <button
        type="button"
        className="px-3 py-1.5 text-lg font-bold text-slate-600 disabled:opacity-40"
        onClick={() => onChange(Math.min(max, v + 1))}
        disabled={disabled || v >= max}
        aria-label="Increase"
      >
        +
      </button>
    </div>
  );
}

export function CodNote({ children }) {
  return (
    <div className="flex items-start gap-2 rounded-lg border border-emerald-200 bg-emerald-50 px-3 py-2 text-sm text-emerald-800">
      <span aria-hidden="true">💵</span>
      <span>{children}</span>
    </div>
  );
}
