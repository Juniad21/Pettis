'use client';

import { useEffect, useRef, useState } from 'react';
import { EMOJI } from '@/lib/messenger/chatFormat';
import Sticker, { STICKER_PACKS } from '@/components/messenger/Sticker';

/** Closes a popover on Escape or a click outside it. */
function useDismiss(onClose) {
  const ref = useRef(null);
  useEffect(() => {
    const onKey = (e) => e.key === 'Escape' && onClose();
    const onDown = (e) => ref.current && !ref.current.contains(e.target) && onClose();
    document.addEventListener('keydown', onKey);
    document.addEventListener('mousedown', onDown);
    return () => {
      document.removeEventListener('keydown', onKey);
      document.removeEventListener('mousedown', onDown);
    };
  }, [onClose]);
  return ref;
}

export function EmojiPicker({ onPick, onClose }) {
  const ref = useDismiss(onClose);
  return (
    <div ref={ref} role="dialog" aria-label="Emoji" className="card absolute bottom-full left-0 z-20 mb-2 w-72 p-2">
      <div className="grid grid-cols-8 gap-1">
        {EMOJI.map((e) => (
          <button
            key={e}
            type="button"
            className="rounded-lg p-1 text-xl hover:bg-slate-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-brand-500/40"
            onClick={() => onPick(e)}
            aria-label={`Insert ${e}`}
          >
            {e}
          </button>
        ))}
      </div>
    </div>
  );
}

export function StickerPicker({ onPick, onClose }) {
  const ref = useDismiss(onClose);
  const [pack, setPack] = useState(STICKER_PACKS[0].key);
  const current = STICKER_PACKS.find((p) => p.key === pack);
  return (
    <div ref={ref} role="dialog" aria-label="Stickers" className="card absolute bottom-full left-0 z-20 mb-2 w-80 p-2">
      <div role="tablist" className="mb-2 flex gap-1 overflow-x-auto">
        {STICKER_PACKS.map((p) => (
          <button
            key={p.key}
            type="button"
            role="tab"
            aria-selected={p.key === pack}
            onClick={() => setPack(p.key)}
            className={`whitespace-nowrap rounded-lg px-2 py-1 text-xs font-semibold ${
              p.key === pack ? 'bg-brand-700 text-white' : 'text-slate-600 hover:bg-slate-100'
            }`}
          >
            {p.label}
          </button>
        ))}
      </div>
      <div className="grid max-h-64 grid-cols-4 gap-1 overflow-y-auto">
        {current.stickers.map((key) => (
          <button
            key={key}
            type="button"
            className="rounded-xl p-0.5 hover:bg-slate-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-brand-500/40"
            onClick={() => onPick(key)}
          >
            <Sticker stickerKey={key} size={64} />
          </button>
        ))}
      </div>
    </div>
  );
}

/** Full-screen photo viewer; Escape or a click closes it. */
export function Lightbox({ src, alt, onClose }) {
  useEffect(() => {
    const onKey = (e) => e.key === 'Escape' && onClose();
    document.addEventListener('keydown', onKey);
    return () => document.removeEventListener('keydown', onKey);
  }, [onClose]);
  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label="Photo"
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/85 p-4"
      onClick={onClose}
    >
      {/* eslint-disable-next-line @next/next/no-img-element */}
      <img src={src} alt={alt} className="max-h-full max-w-full rounded-lg object-contain shadow-2xl" />
      <button
        type="button"
        onClick={onClose}
        className="absolute right-4 top-4 rounded-full bg-white/10 px-3 py-1 text-2xl text-white hover:bg-white/20"
        aria-label="Close photo"
      >
        ×
      </button>
    </div>
  );
}
