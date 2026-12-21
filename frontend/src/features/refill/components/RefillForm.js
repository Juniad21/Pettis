// Form to set up a refill plan.
// Feature: Smart Refill.
'use client';

import { useEffect, useState } from 'react';
import { api } from '@/lib/api';
import { FieldError } from '@/components/ui/CareUi';
import { ProductThumb } from '@/features/marketplace/components/ShopUi';
import { MAX_INTERVAL, MIN_INTERVAL, SMART_NOTE, everyText, formatBDT, smartInterval } from '@/features/marketplace/utils/shopFormat';
import Emoji from '@/components/ui/Emoji';
import Button from '@/components/ui/Button';
import OptionCards from '@/components/ui/OptionCards';
import { speciesEmoji } from '@/lib/media';

const MODE_OPTIONS = [
  { value: 'FIXED', label: 'Fixed days', hint: 'Remind me every few weeks', icon: 'calendar' },
  { value: 'SMART', label: 'Smart', hint: 'Worked out from how much your pet uses', icon: 'brain' },
];

/**
 * Create or edit a Smart Refill plan (Module 3, Anik).
 * - product: a fixed product (from the product page); without it the form shows a product picker
 * - plan: an existing plan to edit (its product is fixed)
 * - pets: the owner's pets for the optional pet dropdown
 */
export default function RefillForm({ product: fixedProduct, plan, pets = [], onSaved, onCancel }) {
  const editing = Boolean(plan);
  const [product, setProduct] = useState(plan?.product || fixedProduct || null);
  const [form, setForm] = useState(() => ({
    petId: plan?.pet?.id ? String(plan.pet.id) : '',
    quantity: plan?.quantity ?? 1,
    mode: plan?.mode || 'FIXED',
    intervalDays: plan?.intervalDays ? String(plan.intervalDays) : '30',
    dailyUsage: plan?.dailyUsage != null ? String(plan.dailyUsage) : '',
    remindDaysBefore: plan?.remindDaysBefore ?? 3,
  }));
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});

  const set = (key) => (e) => setForm((f) => ({ ...f, [key]: e.target.value }));
  const preview = product ? smartInterval(product.packUnits, form.quantity, form.dailyUsage) : null;
  const learned = editing && plan.mode === 'SMART' && plan.deliveriesTracked >= 3;

  async function submit(e) {
    e.preventDefault();
    setError('');
    setFieldErrors({});
    if (!product) {
      setFieldErrors({ productId: 'Choose a product' });
      return;
    }
    const smart = form.mode === 'SMART';
    const body = {
      productId: product.id,
      petId: form.petId ? Number(form.petId) : null,
      quantity: Number(form.quantity),
      mode: form.mode,
      intervalDays: smart ? null : form.intervalDays === '' ? null : Number(form.intervalDays),
      dailyUsage: smart && form.dailyUsage !== '' ? Number(form.dailyUsage) : null,
      remindDaysBefore: Number(form.remindDaysBefore),
    };
    setBusy(true);
    try {
      const saved = editing
        ? await api(`/api/shop/refills/${plan.id}`, { method: 'PUT', body })
        : await api('/api/shop/refills', { method: 'POST', body });
      onSaved?.(saved);
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
    } finally {
      setBusy(false);
    }
  }

  return (
    <form onSubmit={submit} className="card space-y-4 p-4" noValidate>
      <h3 className="text-lg font-bold text-brand-900">{editing ? 'Edit refill plan' : 'Set up auto-refill'}</h3>

      {fixedProduct || editing ? (
        product && <SelectedProduct product={product} />
      ) : (
        <ProductPicker selected={product} onSelect={setProduct} error={fieldErrors.productId} />
      )}

      <div className="space-y-4">
        <OptionCards
          legend="Which pet is it for?"
          options={[
            ...pets.map((p) => ({ value: String(p.id), label: p.name, hint: p.species, icon: speciesEmoji(p.species) })),
            { value: '', label: 'No specific pet', hint: 'Or for all of them', icon: 'paw' },
          ]}
          value={form.petId}
          onChange={(v) => setForm((f) => ({ ...f, petId: v }))}
          error={fieldErrors.petId}
        />
        <div>
          <label className="label" htmlFor="rf-qty">
            Packs per refill
          </label>
          <input
            id="rf-qty"
            type="number"
            min={1}
            max={10}
            className="input"
            value={form.quantity}
            onChange={set('quantity')}
          />
          <FieldError errors={fieldErrors} name="quantity" />
        </div>
      </div>

      <OptionCards
        legend="How should we time it?"
        columns={2}
        options={MODE_OPTIONS}
        value={form.mode}
        onChange={(v) => setForm((f) => ({ ...f, mode: v }))}
        error={fieldErrors.mode}
      />

      {form.mode === 'FIXED' ? (
        <div>
          <label className="label" htmlFor="rf-interval">
            Refill every (days)
          </label>
          <input
            id="rf-interval"
            type="number"
            min={MIN_INTERVAL}
            max={MAX_INTERVAL}
            className="input"
            value={form.intervalDays}
            onChange={set('intervalDays')}
          />
          <p className="mt-1 text-sm text-slate-600">
            Between {MIN_INTERVAL} and {MAX_INTERVAL} days.
          </p>
          <FieldError errors={fieldErrors} name="intervalDays" />
        </div>
      ) : (
        <div>
          <label className="label" htmlFor="rf-usage">
            Units your pet uses per day
          </label>
          <input
            id="rf-usage"
            type="number"
            min={0.01}
            step="0.01"
            className="input"
            value={form.dailyUsage}
            onChange={set('dailyUsage')}
            placeholder="e.g. 1"
          />
          {product && (
            <p className="mt-1 text-sm text-slate-600">
              One pack ({product.packSizeLabel}) holds {product.packUnits} unit{product.packUnits === 1 ? '' : 's'}.
            </p>
          )}
          <FieldError errors={fieldErrors} name="dailyUsage" />
          <FieldError errors={fieldErrors} name="intervalDays" />
          <div className="mt-2 rounded-lg bg-slate-50 px-3 py-2 text-sm text-slate-700" aria-live="polite">
            {learned ? (
              <>
                Learned from your deliveries: <span className="font-semibold">{everyText(plan.intervalDays)}</span>.
              </>
            ) : preview ? (
              <>
                {Number(form.quantity) || 1} pack{Number(form.quantity) > 1 ? 's' : ''} last about{' '}
                <span className="font-semibold">{preview.raw} days</span>, so we will remind you{' '}
                <span className="font-semibold">{everyText(preview.days)}</span>
                {preview.raw !== preview.days && (
                  <span className="text-sm text-slate-600"> (kept between {MIN_INTERVAL} and {MAX_INTERVAL} days)</span>
                )}
                .
              </>
            ) : (
              'Enter the daily usage to see how often you will need a refill.'
            )}
          </div>
        </div>
      )}

      <div>
        <label className="label" htmlFor="rf-remind">
          Remind me how many days before?
        </label>
        <select id="rf-remind" className="input" value={form.remindDaysBefore} onChange={set('remindDaysBefore')}>
          {Array.from({ length: 15 }, (_, i) => (
            <option key={i} value={i}>
              {i === 0 ? 'On the due day' : `${i} day${i === 1 ? '' : 's'} before`}
            </option>
          ))}
        </select>
        <FieldError errors={fieldErrors} name="remindDaysBefore" />
      </div>

      <p className="text-sm text-slate-600"><Emoji name="idea" decorative /> {SMART_NOTE}</p>

      {error && <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>}

      <div className="flex flex-wrap gap-2">
        <Button type="submit" variant="accent" icon="repeat" loading={busy}>
          {editing ? 'Save changes' : 'Create refill plan'}
        </Button>
        {onCancel && (
          <button type="button" className="btn-outline" onClick={onCancel} disabled={busy}>
            Cancel
          </button>
        )}
      </div>
    </form>
  );
}

function SelectedProduct({ product, onChange }) {
  return (
    <div className="flex items-center gap-3 rounded-lg bg-slate-50 p-2">
      <ProductThumb product={product} size="h-12 w-12" text="text-2xl" />
      <div className="min-w-0 flex-1">
        <p className="truncate font-semibold text-slate-800">{product.name}</p>
        <p className="text-sm text-slate-600">
          {product.packSizeLabel} · {formatBDT(product.price)}
        </p>
      </div>
      {onChange && (
        <button type="button" className="text-btn" onClick={onChange}>
          Change
        </button>
      )}
    </div>
  );
}

function ProductPicker({ selected, onSelect, error }) {
  const [q, setQ] = useState('');
  const [debounced, setDebounced] = useState('');
  const [results, setResults] = useState([]);
  const [loading, setLoading] = useState(false);
  const [loadError, setLoadError] = useState('');

  useEffect(() => {
    const t = setTimeout(() => setDebounced(q.trim()), 300);
    return () => clearTimeout(t);
  }, [q]);

  useEffect(() => {
    if (selected) return undefined;
    let cancelled = false;
    setLoading(true);
    const params = new URLSearchParams({ size: '8', sort: 'name' });
    if (debounced) params.set('q', debounced);
    api(`/api/shop/products?${params}`)
      .then((res) => {
        if (cancelled) return;
        setResults(res.items || []);
        setLoadError('');
      })
      .catch((e) => !cancelled && setLoadError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [debounced, selected]);

  if (selected) {
    return (
      <div>
        <span className="label">Product</span>
        <SelectedProduct product={selected} onChange={() => onSelect(null)} />
      </div>
    );
  }

  return (
    <div>
      <label className="label" htmlFor="rf-search">
        Product
      </label>
      <input
        id="rf-search"
        className="input"
        placeholder="Search products, e.g. dry food or litter"
        value={q}
        maxLength={80}
        onChange={(e) => setQ(e.target.value)}
      />
      <FieldError errors={{ productId: error }} name="productId" />
      {loadError && <p className="mt-1 text-sm text-danger-700">{loadError}</p>}
      <ul className={`mt-2 max-h-60 space-y-1 overflow-y-auto ${loading ? 'opacity-60' : ''}`}>
        {results.map((p) => (
          <li key={p.id}>
            <button
              type="button"
              onClick={() => onSelect(p)}
              className="flex min-h-[52px] w-full items-center gap-3 rounded-xl px-2 py-1.5 text-left hover:bg-slate-50"
            >
              <ProductThumb product={p} size="h-9 w-9" text="text-lg" />
              <span className="min-w-0 flex-1">
                <span className="block truncate text-sm font-semibold text-slate-800">{p.name}</span>
                <span className="block text-sm text-slate-600">
                  {p.packSizeLabel} · {formatBDT(p.price)}
                </span>
              </span>
            </button>
          </li>
        ))}
        {!loading && results.length === 0 && !loadError && (
          <li className="px-2 py-1.5 text-sm text-slate-600">No products match “{debounced}”.</li>
        )}
      </ul>
    </div>
  );
}
