'use client';

import { useEffect, useState } from 'react';
import { TOAST_EVENT } from '@/lib/toast';
import CloseButton from '@/components/ui/CloseButton';
import Emoji from '@/components/ui/Emoji';

const TONES = {
  success: { icon: 'check', style: 'border-brand-600' },
  error: { icon: 'warning', style: 'border-danger-600' },
  info: { icon: 'idea', style: 'border-info-600' },
};

/** Shows toast.success / toast.error messages (lib/toast). Placed once, in the root layout. */
export default function ToastHost() {
  const [items, setItems] = useState([]);

  useEffect(() => {
    let nextId = 0;
    const timers = new Set();
    const onToast = (e) => {
      nextId += 1;
      const id = nextId;
      setItems((list) => [...list.slice(-2), { id, ...e.detail }]);
      const timer = setTimeout(() => {
        timers.delete(timer);
        setItems((list) => list.filter((t) => t.id !== id));
      }, 4500);
      timers.add(timer);
    };
    window.addEventListener(TOAST_EVENT, onToast);
    return () => {
      window.removeEventListener(TOAST_EVENT, onToast);
      timers.forEach(clearTimeout);
    };
  }, []);

  return (
    <div
      aria-live="polite"
      role="status"
      className="pointer-events-none fixed inset-x-0 bottom-24 z-[70] flex flex-col items-center gap-2 px-4 lg:bottom-4"
    >
      {items.map((item) => (
        <div
          key={item.id}
          className={`pointer-events-auto flex w-full max-w-sm animate-rise items-center gap-3 rounded-2xl border-l-4 bg-white p-4 shadow-lift ${
            (TONES[item.tone] || TONES.info).style
          }`}
        >
          <Emoji name={(TONES[item.tone] || TONES.info).icon} size={22} decorative />
          <p className="flex-1 text-sm font-semibold text-slate-800">{item.message}</p>
          <CloseButton label="Close message" onClick={() => setItems((list) => list.filter((t) => t.id !== item.id))} />
        </div>
      ))}
    </div>
  );
}
