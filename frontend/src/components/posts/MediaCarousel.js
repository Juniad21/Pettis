'use client';

import { useState } from 'react';

/**
 * Photos and the video of a post, one at a time with previous/next buttons, dots and arrow-key support.
 * Images are lazy loaded; the video only loads its metadata until it is played.
 */
export default function MediaCarousel({ media, caption }) {
  const [index, setIndex] = useState(0);
  if (!media?.length) return null;
  const count = media.length;
  const current = media[Math.min(index, count - 1)];
  const alt = (caption || 'Pet post photo').slice(0, 120);
  const go = (delta) => setIndex((i) => (i + delta + count) % count);

  return (
    <div
      className="relative overflow-hidden bg-slate-900"
      role="group"
      aria-roledescription="carousel"
      aria-label={`Post media, ${count} item${count > 1 ? 's' : ''}`}
      onKeyDown={(e) => {
        if (count < 2) return;
        if (e.key === 'ArrowLeft') go(-1);
        if (e.key === 'ArrowRight') go(1);
      }}
    >
      <div className="flex aspect-[4/3] items-center justify-center" aria-live="polite">
        {current.type === 'VIDEO' ? (
          <video
            key={current.id}
            src={current.url}
            controls
            preload="metadata"
            playsInline
            className="h-full w-full bg-black object-contain"
            aria-label={`Video: ${alt}`}
          />
        ) : (
          // eslint-disable-next-line @next/next/no-img-element
          <img
            key={current.id}
            src={current.url}
            alt={count > 1 ? `${alt} (photo ${index + 1} of ${count})` : alt}
            loading="lazy"
            decoding="async"
            className="h-full w-full object-contain"
          />
        )}
      </div>

      {count > 1 && (
        <>
          <button
            type="button"
            onClick={() => go(-1)}
            aria-label="Previous photo or video"
            className="absolute left-2 top-1/2 flex h-9 w-9 -translate-y-1/2 items-center justify-center rounded-full bg-white/85 text-lg font-bold text-slate-700 shadow transition hover:bg-white focus:outline-none focus-visible:ring-2 focus-visible:ring-brand-500"
          >
            ‹
          </button>
          <button
            type="button"
            onClick={() => go(1)}
            aria-label="Next photo or video"
            className="absolute right-2 top-1/2 flex h-9 w-9 -translate-y-1/2 items-center justify-center rounded-full bg-white/85 text-lg font-bold text-slate-700 shadow transition hover:bg-white focus:outline-none focus-visible:ring-2 focus-visible:ring-brand-500"
          >
            ›
          </button>
          <span className="absolute right-2 top-2 rounded-full bg-black/60 px-2 py-0.5 text-[11px] font-semibold text-white">
            {index + 1}/{count}
          </span>
          <div className="absolute bottom-2 left-0 right-0 flex justify-center gap-1.5">
            {media.map((m, i) => (
              <button
                key={m.id}
                type="button"
                onClick={() => setIndex(i)}
                aria-label={`Show item ${i + 1}`}
                aria-current={i === index}
                className={`h-2 rounded-full transition-all ${i === index ? 'w-5 bg-white' : 'w-2 bg-white/60 hover:bg-white/80'}`}
              />
            ))}
          </div>
        </>
      )}
    </div>
  );
}
