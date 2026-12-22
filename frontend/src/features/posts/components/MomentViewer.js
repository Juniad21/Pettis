// Full-screen player for stories.
// Feature: Pet Posts.
'use client';

import Link from 'next/link';
import { useCallback, useEffect, useReducer, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import CloseButton from '@/components/ui/CloseButton';
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import SafeImage from '@/components/ui/SafeImage';
import { SlideArrow } from '@/components/ui/SlideDeck';
import { mediaUrl } from '@/lib/media';
import AuthorAvatar from '@/features/posts/components/AuthorAvatar';

const TAP_MS = 250; // shorter is a tap, longer means "hold it still, I am reading"
const SWIPE_PX = 60;

/**
 * Where we are: person (index in groups) and moment (index in that person's posts).
 * 'step' goes one moment on or back and moves to the next person at the end; 'person' jumps to another person.
 */
function reducer(at, { type, way, groups }) {
  const person = at.person + way;
  if (type === 'step') {
    const moment = at.moment + way;
    if (moment >= 0 && moment < groups[at.person].posts.length) return { ...at, moment };
    if (way < 0 && person >= 0) return { person, moment: groups[person].posts.length - 1 };
  }
  if (person < 0) return { person: 0, moment: 0 };
  if (person >= groups.length) return { ...at, done: true };
  return { person, moment: 0 };
}

export default function MomentViewer({ groups, startAt, onSeen, onClose }) {
  const [at, dispatch] = useReducer(reducer, { person: startAt, moment: 0 });
  const [held, setHeld] = useState(false);
  const [still] = useState(() => window.matchMedia('(prefers-reduced-motion: reduce)').matches);
  const root = useRef(null);
  const press = useRef(null);
  const videoBar = useRef(null);
  const close = useRef(onClose);
  close.current = onClose;

  const group = groups[at.person];
  const post = group.posts[at.moment];
  const media = post.media[0];
  const isVideo = media.type === 'VIDEO';

  const step = useCallback((way) => dispatch({ type: 'step', way, groups }), [groups]);
  const jump = useCallback((way) => dispatch({ type: 'person', way, groups }), [groups]);

  useEffect(() => {
    onSeen(post.id);
  }, [post.id, onSeen]);
  useEffect(() => {
    if (at.done) close.current();
  }, [at.done]);

  // Keyboard, focus and the page behind it
  useEffect(() => {
    const opener = document.activeElement;
    const overflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    root.current.focus();
    const onKey = (e) => {
      if (e.key === 'Escape') close.current();
      else if (e.key === 'ArrowRight') step(1);
      else if (e.key === 'ArrowLeft') step(-1);
      else if (e.key === 'Tab') {
        // keep the focus inside the player
        const stops = Array.from(root.current.querySelectorAll('a, button'));
        const edge = e.shiftKey ? stops[0] : stops[stops.length - 1];
        if (document.activeElement === edge || document.activeElement === root.current) {
          e.preventDefault();
          (e.shiftKey ? stops[stops.length - 1] : stops[0]).focus();
        }
      }
    };
    document.addEventListener('keydown', onKey);
    return () => {
      document.removeEventListener('keydown', onKey);
      document.body.style.overflow = overflow;
      opener?.focus?.();
    };
  }, [step]);

  // One finger does everything: tap left or right, hold to pause, swipe sideways for another person, down to close
  function onPointerDown(e) {
    press.current = { x: e.clientX, y: e.clientY, time: Date.now() };
    setHeld(true);
  }
  function onPointerUp(e) {
    const start = press.current;
    press.current = null;
    setHeld(false);
    if (!start) return;
    const dx = e.clientX - start.x;
    const dy = e.clientY - start.y;
    if (dy > SWIPE_PX * 2 && dy > Math.abs(dx)) onClose();
    else if (Math.abs(dx) > SWIPE_PX) jump(dx < 0 ? 1 : -1);
    else if (Date.now() - start.time < TAP_MS) {
      const box = e.currentTarget.getBoundingClientRect();
      step(e.clientX - box.left < box.width / 3 ? -1 : 1);
    }
  }

  /** The bar of the moment being shown: an animation for photos, the real playing time for videos. */
  function bar(index) {
    if (index !== at.moment) return <span className={`block h-full bg-white ${index < at.moment ? '' : 'opacity-0'}`} />;
    if (isVideo) return <span ref={videoBar} className="block h-full origin-left scale-x-0 bg-white" />;
    if (still) return <span className="block h-full bg-white" />;
    return (
      <span
        key={post.id}
        className="block h-full origin-left animate-moment bg-white"
        style={{ animationPlayState: held ? 'paused' : 'running' }}
        onAnimationEnd={() => step(1)}
      />
    );
  }

  return createPortal(
    <div
      ref={root}
      role="dialog"
      aria-modal="true"
      aria-label={`Moments of ${group.author.displayName}`}
      tabIndex={-1}
      className="fixed inset-0 z-[65] flex items-center justify-center gap-4 bg-slate-900/95 focus-visible:ring-0"
    >
      <SlideArrow back aria-label="Previous moment" onClick={() => step(-1)} className="hidden sm:flex" />
      <div className="relative h-full w-full overflow-hidden bg-black sm:h-[92vh] sm:w-auto sm:rounded-3xl sm:[aspect-ratio:9/16]">
        <div
          key={post.id}
          onPointerDown={onPointerDown}
          onPointerUp={onPointerUp}
          onPointerCancel={() => {
            press.current = null;
            setHeld(false);
          }}
          onDragStart={(e) => e.preventDefault()}
          className="absolute inset-0 animate-fade touch-none select-none"
        >
          {isVideo ? (
            <video
              ref={(node) => {
                if (!node) return;
                if (held) node.pause();
                else node.play().catch(() => {}); // the browser may refuse: the arrows still work
              }}
              src={mediaUrl(media.url)}
              muted
              playsInline
              onTimeUpdate={(e) => {
                const { currentTime, duration } = e.currentTarget;
                if (videoBar.current && duration) videoBar.current.style.transform = `scaleX(${currentTime / duration})`;
              }}
              onEnded={() => step(1)}
              className="h-full w-full object-contain"
            />
          ) : (
            <SafeImage src={media.url} alt={post.caption.slice(0, 120)} fallbackEmoji="picture" fit="contain" className="h-full w-full !bg-black" />
          )}
        </div>

        <div className="pointer-events-none absolute inset-x-0 top-0 bg-gradient-to-b from-black/80 to-transparent p-3 pb-10 text-white">
          <div className="flex gap-1" aria-hidden="true">
            {group.posts.map((p, index) => (
              <span key={p.id} className="h-1 flex-1 overflow-hidden rounded-full bg-slate-400/60">
                {bar(index)}
              </span>
            ))}
          </div>
          <div className="mt-3 flex items-center gap-3">
            <AuthorAvatar author={group.author} />
            <div className="min-w-0 flex-1">
              <p className="truncate font-bold">{group.author.displayName}</p>
              <p className="text-sm">
                <DateTimeBadge value={post.createdAt} variant="text" className="!text-white" />
              </p>
            </div>
            <CloseButton dark label="Close moments" onClick={onClose} className="pointer-events-auto" />
          </div>
        </div>

        <div className="pointer-events-none absolute inset-x-0 bottom-0 bg-gradient-to-t from-black/85 to-transparent p-5 pt-16 text-white">
          <p className="line-clamp-3 text-base" aria-live="polite">
            {post.caption}
          </p>
          <Link href={`/posts/${post.id}`} className="btn-accent pointer-events-auto mt-3">
            Like or comment
          </Link>
        </div>
      </div>
      <SlideArrow aria-label="Next moment" onClick={() => step(1)} className="hidden sm:flex" />
    </div>,
    document.body
  );
}
