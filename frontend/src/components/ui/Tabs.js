'use client';

import { useRef } from 'react';
import Emoji from '@/components/ui/Emoji';

/** Tabs you can also move through with the arrow keys. tabs: [{ value, label, icon, count }] */
export default function Tabs({ tabs, value, onChange, label = 'Sections', className = '' }) {
  const refs = useRef([]);

  function onKeyDown(e, index) {
    const step = { ArrowRight: 1, ArrowLeft: -1 }[e.key];
    if (!step) return;
    e.preventDefault();
    const next = (index + step + tabs.length) % tabs.length;
    onChange(tabs[next].value);
    refs.current[next]?.focus();
  }

  return (
    <div role="tablist" aria-label={label} className={`flex flex-wrap gap-2 ${className}`}>
      {tabs.map((tab, index) => {
        const active = tab.value === value;
        return (
          <button
            key={tab.value}
            ref={(node) => {
              refs.current[index] = node;
            }}
            type="button"
            role="tab"
            aria-selected={active}
            tabIndex={active ? 0 : -1}
            onClick={() => onChange(tab.value)}
            onKeyDown={(e) => onKeyDown(e, index)}
            className={`inline-flex min-h-[44px] items-center gap-2 rounded-full px-4 text-sm font-bold transition ${
              active ? 'bg-brand-700 text-white shadow-sm' : 'bg-white text-slate-700 ring-1 ring-slate-200 hover:bg-mint-50'
            }`}
          >
            {tab.icon && <Emoji name={tab.icon} size={18} decorative />}
            {tab.label}
            {tab.count > 0 && (
              <span className={`rounded-full px-2 py-0.5 text-xs ${active ? 'bg-white/20' : 'bg-slate-100'}`}>{tab.count}</span>
            )}
          </button>
        );
      })}
    </div>
  );
}
