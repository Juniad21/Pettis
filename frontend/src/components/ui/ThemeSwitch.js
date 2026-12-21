'use client';

import Emoji from '@/components/ui/Emoji';
import { useTheme } from '@/lib/theme';

/** Light and dark mode. The knob shows the sun or the moon. */
export default function ThemeSwitch({ className = '' }) {
  const { dark, toggle } = useTheme();
  return (
    <button
      type="button"
      role="switch"
      aria-checked={dark}
      aria-label="Dark mode"
      title={dark ? 'Switch to light mode' : 'Switch to dark mode'}
      onClick={toggle}
      className={`inline-flex h-11 shrink-0 items-center rounded-full ${className}`}
    >
      <span className="flex h-8 w-14 items-center rounded-full bg-slate-200 p-1 ring-1 ring-black/10">
        <span
          className={`flex h-6 w-6 items-center justify-center rounded-full bg-white shadow transition-transform duration-300 ${
            dark ? 'translate-x-6' : ''
          }`}
        >
          <Emoji name={dark ? 'moon' : 'sun'} size={16} decorative />
        </span>
      </span>
    </button>
  );
}
