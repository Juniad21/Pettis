'use client';

import { useEffect, useState } from 'react';
import { mediaUrl } from '@/lib/media';
import Emoji from '@/components/ui/Emoji';

/**
 * Every photo people upload. While it loads: a soft skeleton. If it fails: one more try, then a friendly tile with the
 * animal's emoji, so the browser's broken-image icon never shows. className sizes the box (h-40 w-full, aspect-...).
 * fit: 'cover' fills the box, 'contain' shows the whole picture.
 */
export default function SafeImage({ src, alt = '', fallbackEmoji = 'paw', className = '', fit = 'cover', onClick }) {
  const url = mediaUrl(src);
  const [attempt, setAttempt] = useState(0);
  const [state, setState] = useState(url ? 'loading' : 'failed'); // loading | loaded | failed

  useEffect(() => {
    setAttempt(0);
    setState(url ? 'loading' : 'failed');
  }, [url]);

  function handleError() {
    if (attempt === 0 && !/^(blob:|data:)/.test(url)) {
      setTimeout(() => setAttempt(1), 800);
    } else {
      setState('failed');
    }
  }

  if (state === 'failed') {
    return (
      <span
        role="img"
        aria-label={alt ? `${alt} (photo not available)` : 'Photo not available'}
        onClick={onClick}
        className={`flex min-h-[2.5rem] items-center justify-center overflow-hidden bg-mint-100 ${className}`}
      >
        <Emoji name={fallbackEmoji} size="clamp(1.25rem, 42%, 4.5rem)" decorative className="opacity-80" />
      </span>
    );
  }

  // The retry adds a harmless parameter, so the browser does not answer from its cache of the failed request
  const actual = attempt === 0 ? url : `${url}${url.includes('?') ? '&' : '?'}retry=1`;
  return (
    <span onClick={onClick} className={`relative block overflow-hidden ${state === 'loading' ? 'bg-slate-100' : ''} ${className}`}>
      {state === 'loading' && (
        <span aria-hidden="true" className="absolute inset-0 overflow-hidden">
          <span className="absolute inset-0 -translate-x-full animate-shimmer bg-gradient-to-r from-transparent via-white/70 to-transparent" />
        </span>
      )}
      {/* eslint-disable-next-line @next/next/no-img-element */}
      <img
        key={attempt}
        ref={(node) => {
          // a picture that was already in the cache may finish before React listens for it
          if (node?.complete && node.naturalWidth > 0 && state === 'loading') setState('loaded');
        }}
        src={actual}
        alt={state === 'loaded' ? alt : ''}
        loading="lazy"
        onLoad={() => setState('loaded')}
        onError={handleError}
        className={`h-full w-full transition-opacity duration-300 ${fit === 'contain' ? 'object-contain' : 'object-cover'} ${
          state === 'loaded' ? 'opacity-100' : 'opacity-0'
        }`}
      />
    </span>
  );
}
