// Photos and videos of a post.
// Feature: Pet Posts.
'use client';

import { useEffect, useRef, useState } from 'react';
import SafeImage from '@/components/ui/SafeImage';
import { SlideArrow } from '@/components/ui/SlideDeck';
import { mediaUrl } from '@/lib/media';

/**
 * Photos and videos of a post next to each other. Swipe, use the arrows or the dots, or press the arrow keys.
 * The browser does the swiping (scroll snap), so it is smooth on every phone; we only read where it stopped.
 * A video stops when it slides out of view, and only loads its first frame until it is played.
 */
export default function MediaCarousel({ media, caption }) {
  const track = useRef(null);
  const [index, setIndex] = useState(0);
  const count = media?.length || 0;

  useEffect(() => {
    track.current?.querySelectorAll('video').forEach((video) => {
      if (Number(video.dataset.index) !== index) video.pause();
    });
  }, [index]);

  if (!count) return null;
  const alt = (caption || 'Pet post photo').slice(0, 120);
  const go = (to) => track.current.scrollTo({ left: Math.max(0, Math.min(count - 1, to)) * track.current.clientWidth, behavior: 'smooth' });

  function onKeyDown(e) {
    const step = { ArrowLeft: -1, ArrowRight: 1 }[e.key];
    if (!step || count < 2 || e.target.tagName === 'VIDEO') return; // in a video the arrows move through time
    e.preventDefault();
    go(index + step);
  }

  return (
    <div
      className="group relative touch-manipulation overflow-hidden bg-slate-900"
      role="group"
      aria-roledescription="carousel"
      aria-label={`Post media, ${count} item${count > 1 ? 's' : ''}`}
      onKeyDown={onKeyDown}
      onDragStart={(e) => e.preventDefault()}
    >
      <div
        ref={track}
        onScroll={(e) => setIndex(Math.round(e.currentTarget.scrollLeft / e.currentTarget.clientWidth))}
        className="no-scrollbar flex aspect-[4/3] snap-x snap-mandatory overflow-x-auto"
      >
        {media.map((m, i) => (
          <div key={m.id} className="h-full w-full shrink-0 snap-center snap-always">
            {m.type === 'VIDEO' ? (
              <video
                data-index={i}
                src={mediaUrl(m.url)}
                controls
                preload="metadata"
                playsInline
                className="h-full w-full bg-black object-contain"
                aria-label={`Video: ${alt}`}
              />
            ) : (
              <SafeImage
                src={m.url}
                alt={count > 1 ? `${alt} (photo ${i + 1} of ${count})` : alt}
                className="h-full w-full !bg-slate-900"
                fallbackEmoji="picture"
                fit="contain"
              />
            )}
          </div>
        ))}
      </div>

      {count > 1 && (
        <>
          <SlideArrow
            back
            aria-label="Previous photo or video"
            disabled={index === 0}
            onClick={() => go(index - 1)}
            className="!absolute left-2 top-1/2 -translate-y-1/2"
          />
          <SlideArrow
            aria-label="Next photo or video"
            disabled={index === count - 1}
            onClick={() => go(index + 1)}
            className="!absolute right-2 top-1/2 -translate-y-1/2"
          />
          <span className="absolute right-2 top-2 rounded-full bg-black/60 px-2 py-0.5 text-xs font-semibold text-white" aria-live="polite">
            {index + 1}/{count}
          </span>
          <div className="absolute bottom-0 left-1/2 flex -translate-x-1/2">
            {media.map((m, i) => (
              <button
                key={m.id}
                type="button"
                onClick={() => go(i)}
                aria-label={`Show item ${i + 1}`}
                aria-current={i === index}
                className="flex h-11 w-7 items-center justify-center focus-visible:ring-inset focus-visible:ring-offset-0"
              >
                <span className={`h-2 rounded-full transition-all ${i === index ? 'w-5 bg-accent-500' : 'w-2 bg-slate-300'}`} />
              </button>
            ))}
          </div>
        </>
      )}
    </div>
  );
}
