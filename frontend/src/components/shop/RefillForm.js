'use client';

import { useEffect, useState } from 'react';
import { api } from '@/lib/api';
import { FieldError } from '@/components/care/CareUi';
import { ProductThumb } from '@/components/shop/ShopUi';
import { MAX_INTERVAL, MIN_INTERVAL, SMART_NOTE, everyText, formatBDT, smartInterval } from '@/lib/shopFormat';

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
      <h3 className="text-lg font-bold text-slate-900">{editing ? 'Edit refill plan' : 'Set up auto-refill'}</h3>

      {fixedProduct || editing ? (
        product && <SelectedProduct product={product} />
      ) : (
        <ProductPicker selected={product} onSelect={setProduct} error={fieldErrors.productId} />
      )}

      <div className="grid gap-4 sm:grid-cols-2">
        <div>
          <label className="label" htmlFor="rf-pet">
            For which pet? <span className="font-normal text-slate-400">(optional)</span>
          </label>
          <select id="rf-pet" className="input" value={form.petId} onChange={set('petId')}>
            <option value="">No specific pet</option>
            {pets.map((p) => (
              <option key={p.id} value={p.id}>
                {p.name} ({p.species})
              </option>
            ))}
          </select>
          <FieldError errors={fieldErrors} name="petId" />
        </div>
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

      <fieldset>
        <legend className="label">How should we time it?</legend>
        <div className="mt-1 grid gap-2 sm:grid-cols-2" role="radiogroup">
          {[
            { value: 'FIXED', title: 'Fixed', text: 'Every N days' },
            { value: 'SMART', title: 'Smart', text: 'From daily usage' },
          ].map((m) => (
            <label
              key={m.value}
              className={`flex cursor-pointer items-start gap-2 rounded-lg px-3 py-2 ring-1 transition ${
                form.mode === m.value ? 'bg-brand-50 ring-brand-300' : 'bg-white ring-slate-200 hover:bg-slate-50'
              }`}
            >
              <input
                type="radio"
                name="rf-mode"
                value={m.value}
                checked={form.mode === m.value}
                onChange={set('mode')}
                className="mt-1"
              />
              <span>
                <span className="block text-sm font-semibold text-slate-800">{m.title}</span>
                <span className="block text-xs text-slate-500">{m.text}</span>
              </span>
            </label>
          ))}
        </div>
        <FieldError errors={fieldErrors} name="mode" />
      </fieldset>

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
          <p className="mt-1 text-xs text-slate-500">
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
            <p className="mt-1 text-xs text-slate-500">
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
                  <span className="text-xs text-slate-500"> (kept between {MIN_INTERVAL} and {MAX_INTERVAL} days)</span>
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

      <p className="text-xs text-slate-500">💡 {SMART_NOTE}</p>

      {error && <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}

      <div className="flex flex-wrap gap-2">
        <button type="submit" className="btn-primary" disabled={busy}>
          {busy ? 'Saving…' : editing ? 'Save changes' : 'Create refill plan'}
        </button>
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
        <p className="text-xs text-slate-500">
          {product.packSizeLabel} · {formatBDT(product.price)}
        </p>
      </div>
      {onChange && (
        <button type="button" className="text-sm font-semibold text-brand-700 hover:underline" onClick={onChange}>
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
      {loadError && <p className="mt-1 text-xs text-red-600">{loadError}</p>}
      <ul className={`mt-2 max-h-60 space-y-1 overflow-y-auto ${loading ? 'opacity-60' : ''}`}>
        {results.map((p) => (
          <li key={p.id}>
            <button
              type="button"
              onClick={() => onSelect(p)}
              className="flex w-full items-center gap-3 rounded-lg px-2 py-1.5 text-left hover:bg-slate-50"
            >
              <ProductThumb product={p} size="h-9 w-9" text="text-lg" />
              <span className="min-w-0 flex-1">
                <span className="block truncate text-sm font-semibold text-slate-800">{p.name}</span>
                <span className="block text-xs text-slate-500">
                  {p.packSizeLabel} · {formatBDT(p.price)}
                </span>
              </span>
            </button>
          </li>
        ))}
        {!loading && results.length === 0 && !loadError && (
          <li className="px-2 py-1.5 text-sm text-slate-500">No products match “{debounced}”.</li>
        )}
      </ul>
    </div>
  );
}
