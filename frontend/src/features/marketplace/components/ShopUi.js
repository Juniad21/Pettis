// Parts shared by the shop pages.
// Feature: Marketplace.
'use client';

// Small building blocks for the marketplace and Smart Refill pages.

import Link from 'next/link';
import { categoryMeta, formatBDT, petTypeMeta } from '@/features/marketplace/utils/shopFormat';
import Button from '@/components/ui/Button';
import Emoji from '@/components/ui/Emoji';
import SafeImage from '@/components/ui/SafeImage';
import { Notice } from '@/components/ui/CareUi';

/** Product picture, or the category icon when there is none or it cannot be loaded. */
export function ProductThumb({ product, size = 'h-44 w-full' }) {
  const meta = categoryMeta(product?.category);
  return <SafeImage src={product?.imageUrl} alt={product?.name || ''} fallbackEmoji={meta.icon} className={`${size} rounded-2xl`} />;
}

export function StockBadge({ stock }) {
  if (stock <= 0) return <span className="badge bg-danger-50 text-danger-700">Out of stock</span>;
  if (stock <= 5) return <span className="badge bg-sun-50 text-sun-700">Only {stock} left</span>;
  return <span className="badge bg-mint-100 text-brand-800">In stock</span>;
}

export function ProductCard({ product: p, onAdd, adding, inCart }) {
  const pet = petTypeMeta(p.petType);
  return (
    <div data-product={p.id} className="card card-link flex h-full flex-col p-4">
      <Link href={`/marketplace/${p.id}`} className="block" tabIndex={-1} aria-hidden="true">
        <ProductThumb product={p} />
      </Link>
      <div className="mt-4 flex flex-1 flex-col">
        <p className="flex items-center gap-1.5 text-sm font-semibold text-slate-600">
          <Emoji name={pet.icon} size={16} decorative />
          {categoryMeta(p.category).label} for {pet.label.toLowerCase()}
        </p>
        <Link href={`/marketplace/${p.id}`} className="mt-1 text-lg font-extrabold text-brand-900 hover:underline">
          {p.name}
        </Link>
        <p className="text-sm text-slate-600">{p.packSizeLabel}</p>
        <div className="mt-auto flex items-center justify-between gap-2 pt-3">
          <span className="text-2xl font-extrabold text-brand-900">{formatBDT(p.price)}</span>
          <StockBadge stock={p.stock} />
        </div>
        {onAdd && (
          <Button
            size="md"
            variant="accent"
            icon="cart"
            full
            className="mt-3"
            disabled={!p.inStock}
            loading={adding}
            onClick={() => onAdd(p)}
          >
            {!p.inStock ? 'Out of stock' : inCart ? `Add another (${inCart} in cart)` : 'Add to cart'}
          </Button>
        )}
      </div>
    </div>
  );
}

export function QuantityStepper({ value, min = 1, max = 20, onChange, disabled, label = 'Quantity' }) {
  const v = Number(value) || 0;
  const button = 'flex h-12 w-12 items-center justify-center text-2xl font-bold text-brand-800 hover:bg-mint-100 disabled:opacity-40';
  return (
    <div className="inline-flex items-center overflow-hidden rounded-2xl border-2 border-brand-200 bg-white" role="group" aria-label={label}>
      <button type="button" className={button} onClick={() => onChange(Math.max(min, v - 1))} disabled={disabled || v <= min} aria-label="One less">
        -
      </button>
      <span className="min-w-[3rem] text-center text-lg font-extrabold text-brand-900" aria-live="polite">
        {v}
      </span>
      <button type="button" className={button} onClick={() => onChange(Math.min(max, v + 1))} disabled={disabled || v >= max} aria-label="One more">
        +
      </button>
    </div>
  );
}

export function CodNote({ children }) {
  return (
    <Notice icon="cash" tone="green">
      {children}
    </Notice>
  );
}
