// Prices in taka, labels and helpers for the shop.
// Feature: Marketplace.
// Module 3 (Anik): Pettis marketplace and Smart Refill. Labels, colours and small helpers shared by the pages.

import { formatDay as formatDayName } from '@/lib/dateFormat';

export const COD_NOTE = 'Cash on Delivery only. Pay the delivery person when your order arrives. No online payment.';

export const SMART_NOTE = 'Smart mode learns from your last deliveries and adjusts the interval.';

export const MAX_CART_QTY = 20;
export const MIN_INTERVAL = 7;
export const MAX_INTERVAL = 365;

/** "৳1,250.00" */
export function formatBDT(value) {
  const n = Number(value ?? 0);
  return `৳${n.toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
}

export const CATEGORIES = [
  { value: 'FOOD', label: 'Food', icon: 'food', tint: 'bg-orange-50' },
  { value: 'TREATS', label: 'Treats', icon: 'bone', tint: 'bg-sun-50' },
  { value: 'TOYS', label: 'Toys', icon: 'teddy', tint: 'bg-pink-50' },
  { value: 'ACCESSORIES', label: 'Accessories', icon: 'guide-dog', tint: 'bg-info-50' },
  { value: 'GROOMING', label: 'Grooming', icon: 'bath', tint: 'bg-cyan-50' },
  { value: 'HEALTH_CARE', label: 'Health care', icon: 'pill', tint: 'bg-mint-100' },
  { value: 'LITTER', label: 'Litter', icon: 'bucket', tint: 'bg-stone-100' },
  { value: 'BEDDING', label: 'Bedding', icon: 'bed', tint: 'bg-violet-50' },
];

export const PET_TYPES = [
  { value: 'DOG', label: 'Dogs', icon: 'dog' },
  { value: 'CAT', label: 'Cats', icon: 'cat' },
  { value: 'BIRD', label: 'Birds', icon: 'bird' },
  { value: 'RABBIT', label: 'Rabbits', icon: 'rabbit' },
  { value: 'FISH', label: 'Fish', icon: 'fish' },
  { value: 'ALL', label: 'All pets', icon: 'paw' },
];

export const SORTS = [
  { value: 'newest', label: 'Newest', icon: 'sparkles' },
  { value: 'priceAsc', label: 'Price: low to high', icon: 'cash' },
  { value: 'priceDesc', label: 'Price: high to low', icon: 'cash' },
  { value: 'name', label: 'Name A to Z', icon: 'book' },
];

export const ORDER_STATUS = {
  PLACED: { label: 'Placed', chip: 'bg-sun-50 text-sun-700' },
  CONFIRMED: { label: 'Confirmed', chip: 'bg-info-50 text-info-700' },
  DELIVERED: { label: 'Delivered', chip: 'bg-mint-100 text-brand-800' },
  CANCELLED: { label: 'Cancelled', chip: 'bg-slate-100 text-slate-600' },
};

export const ORDER_STEPS = ['PLACED', 'CONFIRMED', 'DELIVERED'];

export const DUE_STATE = {
  OVERDUE: { label: 'Overdue', chip: 'bg-danger-50 text-danger-700', title: 'Overdue', icon: 'alarm' },
  DUE_SOON: { label: 'Due soon', chip: 'bg-sun-50 text-sun-700', title: 'Due soon', icon: 'bell' },
  ON_TRACK: { label: 'On track', chip: 'bg-mint-100 text-brand-800', title: 'On track', icon: 'check' },
  PAUSED: { label: 'Paused', chip: 'bg-slate-100 text-slate-600', title: 'Paused', icon: 'pause' },
};

export const REFILL_GROUPS = ['OVERDUE', 'DUE_SOON', 'ON_TRACK', 'PAUSED'];

export function categoryMeta(value) {
  return CATEGORIES.find((c) => c.value === value) || { value, label: value, icon: 'box', tint: 'bg-slate-50' };
}

export function petTypeMeta(value) {
  return PET_TYPES.find((p) => p.value === value) || PET_TYPES[PET_TYPES.length - 1];
}

/** productId -> quantity already in the cart. */
export function cartQuantities(cart) {
  const map = {};
  (cart?.items || []).forEach((i) => {
    map[i.productId] = i.quantity;
  });
  return map;
}

export function clampInterval(days) {
  return Math.max(MIN_INTERVAL, Math.min(MAX_INTERVAL, days));
}

/**
 * Same formula as the backend (RefillMath): floor(packUnits * quantity / dailyUsage), clamped to 7..365.
 * Returns null without a positive daily usage.
 */
export function smartInterval(packUnits, quantity, dailyUsage) {
  const usage = Number(dailyUsage);
  if (!Number.isFinite(usage) || usage <= 0) return null;
  const units = Math.max(Number(packUnits) || 1, 1) * Math.max(Number(quantity) || 1, 1);
  const raw = Math.floor(units / usage + 1e-9);
  return { raw, days: clampInterval(raw) };
}

/** "Mon, 14 Dec" from a plain date "2026-12-14". */
export const formatDay = formatDayName;

export function dueText(plan) {
  const n = Number(plan.daysUntilDue);
  if (plan.status === 'PAUSED') return 'Paused';
  if (n < 0) return `Overdue by ${-n} day${n === -1 ? '' : 's'}`;
  if (n === 0) return 'Due today';
  return `Due in ${n} day${n === 1 ? '' : 's'}`;
}

export function everyText(days) {
  return Number(days) === 1 ? 'every day' : `every ${days} days`;
}
