// Choose an emoji or a sticker.
// Feature: Messages and group chat.
'use client';

import { useEffect, useRef, useState } from 'react';
import { EMOJI } from '@/features/messaging/utils/chatFormat';
import Sticker, { STICKER_PACKS } from '@/features/messaging/components/Sticker';
import CloseButton from '@/components/ui/CloseButton';
import Emoji from '@/components/ui/Emoji';
import SafeImage from '@/components/ui/SafeImage';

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
    <div ref={ref} role="dialog" aria-label="Emoji" className="card absolute bg-white bottom-full left-0 z-20 mb-2 w-72 animate-pop p-2">
      <div className="grid max-h-64 grid-cols-6 gap-0.5 overflow-y-auto">
        {EMOJI.map((e) => (
          <button
            key={e}
            type="button"
            className="icon-btn hover:!bg-mint-100"
            onClick={() => onPick(e)}
            aria-label={`Insert ${e}`}
          >
            <Emoji name={e} size={22} decorative />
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
    <div ref={ref} role="dialog" aria-label="Stickers" className="card absolute bg-white bottom-full left-0 z-20 mb-2 w-80 p-2">
      <div role="tablist" className="mb-2 flex gap-1 overflow-x-auto">
        {STICKER_PACKS.map((p) => (
          <button
            key={p.key}
            type="button"
            role="tab"
            aria-selected={p.key === pack}
            onClick={() => setPack(p.key)}
            className={`min-h-[44px] whitespace-nowrap rounded-xl px-3 text-sm font-semibold ${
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
      <SafeImage src={src} alt={alt} className="h-[80vh] w-[90vw] rounded-2xl" fallbackEmoji="picture" fit="contain" />
      <CloseButton dark label="Close photo" onClick={onClose} className="absolute right-4 top-4" />
    </div>
  );
}
