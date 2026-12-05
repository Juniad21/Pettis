'use client';

import { LANGUAGES } from '@/lib/educationFormat';

/** English / বাংলা / हिन्दी segmented switch used on the Education Hub pages. */
export default function LanguageSwitcher({ value, onChange }) {
  return (
    <div role="radiogroup" aria-label="Language" className="inline-flex rounded-lg border border-slate-200 bg-white p-0.5">
      {LANGUAGES.map((l) => {
        const active = l.code === value;
        return (
          <button
            key={l.code}
            type="button"
            role="radio"
            aria-checked={active}
            lang={l.code}
            onClick={() => onChange(l.code)}
            className={`rounded-md px-3 py-1.5 text-sm font-semibold transition ${
              active ? 'bg-brand-700 text-white shadow-sm' : 'text-slate-600 hover:bg-slate-50'
            }`}
          >
            {l.label}
          </button>
        );
      })}
    </div>
  );
}
