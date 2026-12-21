// Choose the language of the guides.
// Feature: Education Hub.
'use client';

import { LANGUAGES } from '@/features/education/utils/educationFormat';

/** English / বাংলা / हिन्दी segmented switch used on the Education Hub pages. */
export default function LanguageSwitcher({ value, onChange }) {
  return (
    <div role="radiogroup" aria-label="Language" className="inline-flex rounded-xl border border-slate-200 bg-white p-1">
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
            className={`min-h-[44px] rounded-lg px-4 py-2 text-base font-semibold transition ${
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
