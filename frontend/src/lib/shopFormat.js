// Module 3 (Anik): Pettis marketplace and Smart Refill. Labels, colours and small helpers shared by the pages.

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
  { value: 'FOOD', label: 'Food', emoji: '🍖', tint: 'bg-orange-50' },
  { value: 'TREATS', label: 'Treats', emoji: '🦴', tint: 'bg-amber-50' },
  { value: 'TOYS', label: 'Toys', emoji: '🧸', tint: 'bg-pink-50' },
  { value: 'ACCESSORIES', label: 'Accessories', emoji: '🦮', tint: 'bg-sky-50' },
  { value: 'GROOMING', label: 'Grooming', emoji: '🛁', tint: 'bg-cyan-50' },
  { value: 'HEALTH_CARE', label: 'Health care', emoji: '💊', tint: 'bg-emerald-50' },
  { value: 'LITTER', label: 'Litter', emoji: '🪣', tint: 'bg-stone-100' },
  { value: 'BEDDING', label: 'Bedding', emoji: '🛏️', tint: 'bg-violet-50' },
];

export const PET_TYPES = [
  { value: 'DOG', label: 'Dogs', emoji: '🐶' },
  { value: 'CAT', label: 'Cats', emoji: '🐱' },
  { value: 'BIRD', label: 'Birds', emoji: '🐦' },
  { value: 'RABBIT', label: 'Rabbits', emoji: '🐰' },
  { value: 'FISH', label: 'Fish', emoji: '🐟' },
  { value: 'ALL', label: 'All pets', emoji: '🐾' },
];

export const SORTS = [
  { value: 'newest', label: 'Newest' },
  { value: 'priceAsc', label: 'Price: low to high' },
  { value: 'priceDesc', label: 'Price: high to low' },
  { value: 'name', label: 'Name A to Z' },
];

export const ORDER_STATUS = {
  PLACED: { label: 'Placed', chip: 'bg-amber-50 text-amber-700' },
  CONFIRMED: { label: 'Confirmed', chip: 'bg-sky-50 text-sky-700' },
  DELIVERED: { label: 'Delivered', chip: 'bg-emerald-50 text-emerald-700' },
  CANCELLED: { label: 'Cancelled', chip: 'bg-slate-100 text-slate-600' },
};

export const ORDER_STEPS = ['PLACED', 'CONFIRMED', 'DELIVERED'];

export const DUE_STATE = {
  OVERDUE: { label: 'Overdue', chip: 'bg-red-50 text-red-700', title: 'Overdue', emoji: '⏰' },
  DUE_SOON: { label: 'Due soon', chip: 'bg-amber-50 text-amber-700', title: 'Due soon', emoji: '🔔' },
  ON_TRACK: { label: 'On track', chip: 'bg-emerald-50 text-emerald-700', title: 'On track', emoji: '✅' },
  PAUSED: { label: 'Paused', chip: 'bg-slate-100 text-slate-600', title: 'Paused', emoji: '⏸️' },
};

export const REFILL_GROUPS = ['OVERDUE', 'DUE_SOON', 'ON_TRACK', 'PAUSED'];

export function categoryMeta(value) {
  return CATEGORIES.find((c) => c.value === value) || { value, label: value, emoji: '📦', tint: 'bg-slate-50' };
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

/** "14 Dec 2026" from a LocalDate string "2026-12-14". */
export function formatDay(isoDate) {
  if (!isoDate) return '';
  const [y, m, d] = String(isoDate).slice(0, 10).split('-').map(Number);
  return new Date(y, m - 1, d).toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' });
}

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
