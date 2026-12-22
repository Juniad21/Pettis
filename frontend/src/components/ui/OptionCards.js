'use client';

import { useId } from 'react';
import Emoji from '@/components/ui/Emoji';

const COLUMNS = {
  1: 'grid-cols-1',
  2: 'grid-cols-2',
  3: 'grid-cols-2 sm:grid-cols-3',
  4: 'grid-cols-2 sm:grid-cols-4',
  5: 'grid-cols-2 sm:grid-cols-3 lg:grid-cols-5',
};

/**
 * Big cards instead of a dropdown, for choices with up to about eight options. Real radio buttons (checkboxes with
 * `multiple`) sit underneath, so the keyboard and screen readers work as usual.
 * options: [{ value, label, hint, icon }]. onChange gets the new value (or the new list of values with `multiple`).
 */
export default function OptionCards({
  legend, options, value, onChange, columns = 3, multiple = false, required = false, error, hint, disabled = false, compact = false, hideLegend = false,
}) {
  const name = useId();
  const isOn = (v) => (multiple ? (value || []).includes(v) : value === v);

  function pick(v) {
    if (!multiple) return onChange(v);
    const list = value || [];
    return onChange(list.includes(v) ? list.filter((x) => x !== v) : [...list, v]);
  }

  return (
    <fieldset disabled={disabled} aria-invalid={error ? true : undefined}>
      <legend className={hideLegend ? 'sr-only' : 'label'}>
        {legend}
        {required && <span className="text-danger-700"> *</span>}
      </legend>
      <div className={`grid gap-2.5 ${COLUMNS[columns] || COLUMNS[3]}`}>
        {options.map((o) => {
          const on = isOn(o.value);
          return (
            <label
              key={String(o.value)}
              className={`relative flex cursor-pointer items-center gap-3 rounded-2xl border-2 bg-white transition duration-150 focus-within:ring-2 focus-within:ring-brand-600 focus-within:ring-offset-2 ${
                compact ? 'min-h-[48px] px-3 py-2' : 'min-h-[68px] p-3.5'
              } ${on ? 'border-brand-700 bg-mint-50 shadow-card' : 'border-slate-200 hover:border-brand-300 hover:bg-mint-50'} ${
                disabled ? 'cursor-not-allowed opacity-60' : ''
              }`}
            >
              <input
                type={multiple ? 'checkbox' : 'radio'}
                name={name}
                value={String(o.value)}
                checked={on}
                onChange={() => pick(o.value)}
                required={required && !multiple}
                className="sr-only"
              />
              {o.icon && <Emoji name={o.icon} size={compact ? 20 : 28} decorative />}
              <span className="min-w-0 flex-1">
                <span className="block text-sm font-bold text-slate-900">{o.label}</span>
                {o.hint && <span className="block text-xs text-slate-600">{o.hint}</span>}
              </span>
              <span
                aria-hidden="true"
                className={`flex h-6 w-6 shrink-0 items-center justify-center rounded-full border-2 ${
                  on ? 'border-brand-700 bg-brand-700 text-white' : 'border-slate-300'
                }`}
              >
                {on && (
                  <svg viewBox="0 0 12 12" className="h-3 w-3">
                    <path d="M2.5 6.5l2.5 2.5 4.5-5.5" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
                  </svg>
                )}
              </span>
            </label>
          );
        })}
      </div>
      {hint && !error && <p className="hint">{hint}</p>}
      {error && <p className="field-error">{error}</p>}
    </fieldset>
  );
}
