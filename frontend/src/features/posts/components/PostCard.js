// One post with like, save and comment.
// Feature: Pet Posts.
'use client';

import { useEffect, useRef, useState } from 'react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { api } from '@/lib/api';

import { POSTS_API, postUrl, speciesMeta } from '@/features/posts/utils/postFormat';
import AuthorAvatar from '@/features/posts/components/AuthorAvatar';
import LikeBurst from '@/features/posts/components/LikeBurst';
import MediaCarousel from '@/features/posts/components/MediaCarousel';
import QuickComment from '@/features/posts/components/QuickComment';
import ReportDialog from '@/features/posts/components/ReportDialog';
import Emoji from '@/components/ui/Emoji';
import { confirmAction } from '@/components/ui/Modal';
import DateTimeBadge from '@/components/ui/DateTimeBadge';

const CAPTION_PREVIEW = 220;

function ActionButton({ onClick, pressed, label, children, className = '' }) {
  return (
    <button
      type="button"
      onClick={onClick}
      aria-pressed={pressed}
      aria-label={label}
      title={label}
      className={`inline-flex min-h-[44px] items-center gap-1.5 rounded-xl px-3 py-2 text-sm font-semibold transition focus:outline-none focus-visible:ring-2 focus-visible:ring-brand-600 active:scale-95 ${className}`}
    >
      {children}
    </button>
  );
}

/** The three-dot menu: edit and delete for the author, report for everyone else. */
function PostMenu({ post, onEdit, onDelete, onReport }) {
  const [open, setOpen] = useState(false);
  const ref = useRef(null);

  useEffect(() => {
    if (!open) return undefined;
    const close = (e) => {
      if (e.type === 'keydown' ? e.key === 'Escape' : !ref.current?.contains(e.target)) setOpen(false);
    };
    document.addEventListener('mousedown', close);
    document.addEventListener('keydown', close);
    return () => {
      document.removeEventListener('mousedown', close);
      document.removeEventListener('keydown', close);
    };
  }, [open]);

  const item = 'flex min-h-[44px] w-full items-center gap-2 px-4 py-2 text-left text-sm font-semibold hover:bg-mint-50 disabled:cursor-not-allowed disabled:opacity-60';
  return (
    <div ref={ref} className="relative">
      <button
        type="button"
        aria-haspopup="menu"
        aria-expanded={open}
        aria-label="Post options"
        onClick={() => setOpen((o) => !o)}
        className="flex h-11 w-11 items-center justify-center rounded-xl text-xl font-bold text-slate-600 hover:bg-slate-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-brand-600"
      >
        ⋯
      </button>
      {open && (
        <div role="menu" className="absolute right-0 z-10 mt-1 w-52 animate-pop overflow-hidden rounded-2xl bg-white py-1 shadow-lift ring-1 ring-black/5">
          {post.canEdit ? (
            <>
              <button type="button" role="menuitem" className={`${item} text-slate-700`} onClick={() => { setOpen(false); onEdit(); }}>
                <Emoji name="pencil" decorative /> Edit post
              </button>
              <button type="button" role="menuitem" className={`${item} text-danger-700`} onClick={() => { setOpen(false); onDelete(); }}>
                <Emoji name="trash" decorative /> Delete post
              </button>
            </>
          ) : (
            <button
              type="button"
              role="menuitem"
              className={`${item} text-danger-700`}
              disabled={post.reportedByMe}
              onClick={() => { setOpen(false); onReport(); }}
            >
              {post.reportedByMe ? <><Emoji name="check" decorative /> You reported this</> : <><Emoji name="flag" decorative /> Report post</>}
            </button>
          )}
        </div>
      )}
    </div>
  );
}

/**
 * One post. Like and save change at once (optimistic) and roll back if the server refuses. onChange receives an
 * updater function (post => post). `detail` shows the full caption and hides the comments link (the post page).
 */
export default function PostCard({ post, onChange, onDeleted, onTagClick, detail = false }) {
  const router = useRouter();
  const [expanded, setExpanded] = useState(detail);
  const [reporting, setReporting] = useState(false);
  const [notice, setNotice] = useState('');
  const [busy, setBusy] = useState({ like: false, save: false });
  const meta = speciesMeta(post.species);
  const longCaption = post.caption.length > CAPTION_PREVIEW;
  const caption = expanded || !longCaption ? post.caption : `${post.caption.slice(0, CAPTION_PREVIEW).trim()}…`;

  function flash(message) {
    setNotice(message);
    window.setTimeout(() => setNotice(''), 3500);
  }

  async function toggleLike() {
    if (busy.like) return;
    const before = { likedByMe: post.likedByMe, likeCount: post.likeCount };
    const liked = !post.likedByMe;
    onChange((p) => ({ ...p, likedByMe: liked, likeCount: Math.max(0, p.likeCount + (liked ? 1 : -1)) }));
    setBusy((b) => ({ ...b, like: true }));
    try {
      const res = await api(`${POSTS_API}/${post.id}/like`, { method: 'POST' });
      onChange((p) => ({ ...p, likedByMe: res.liked, likeCount: res.likeCount }));
    } catch (e) {
      onChange((p) => ({ ...p, ...before }));
      flash(e.message);
    } finally {
      setBusy((b) => ({ ...b, like: false }));
    }
  }

  async function toggleSave() {
    if (busy.save) return;
    const before = post.savedByMe;
    onChange((p) => ({ ...p, savedByMe: !before }));
    setBusy((b) => ({ ...b, save: true }));
    try {
      const res = await api(`${POSTS_API}/${post.id}/save`, { method: 'POST' });
      onChange((p) => ({ ...p, savedByMe: res.saved }));
    } catch (e) {
      onChange((p) => ({ ...p, savedByMe: before }));
      flash(e.message);
    } finally {
      setBusy((b) => ({ ...b, save: false }));
    }
  }

  async function share() {
    const url = postUrl(post.id);
    // Phones open their own share menu (WhatsApp, Messenger and so on)
    if (navigator.share) {
      navigator.share({ title: 'Pettis', text: post.caption.slice(0, 100), url }).catch(() => {});
      return;
    }
    try {
      await navigator.clipboard.writeText(url);
      flash('Link copied to the clipboard.');
    } catch {
      window.prompt('Copy this link:', url);
    }
  }

  async function remove() {
    if (!(await confirmAction('Delete this post? Likes and comments will no longer be shown.'))) return;
    try {
      await api(`${POSTS_API}/${post.id}`, { method: 'DELETE' });
      onDeleted?.(post.id);
    } catch (e) {
      flash(e.message);
    }
  }

  return (
    <article className="card overflow-hidden" aria-label={`Post by ${post.author.displayName}`}>
      <header className="flex items-start gap-3 p-4 pb-3">
        <AuthorAvatar author={post.author} />
        <div className="min-w-0 flex-1">
          <p className="truncate text-sm font-bold text-slate-900">{post.author.displayName}</p>
          <p className="text-sm text-slate-600">
            <DateTimeBadge value={post.createdAt} variant="text" />
            {post.updatedAt && <span> · edited</span>}
          </p>
          <div className="mt-1.5 flex flex-wrap items-center gap-1.5">
            {post.petName && (
              <span className="text-sm font-semibold text-slate-700">
                <span aria-hidden><Emoji name="paw" decorative /></span> {post.petName}
              </span>
            )}
            {post.species && (
              <span className={`badge ${meta.className}`}>
                <span aria-hidden className="mr-1">
                  <Emoji name={meta.icon} decorative />
                </span>
                {post.species}
              </span>
            )}
            {post.hiddenUnderReview && (
              <span className="badge bg-sun-100 text-sun-700" title="Several people reported this post. Only you can see it until it is reviewed.">
                Under review
              </span>
            )}
          </div>
        </div>
        <PostMenu
          post={post}
          onEdit={() => router.push(`/posts/${post.id}/edit`)}
          onDelete={remove}
          onReport={() => setReporting(true)}
        />
      </header>

      {post.hiddenUnderReview && (
        <p className="mx-4 mb-3 rounded-lg bg-sun-50 px-3 py-2 text-sm text-sun-700">
          This post was reported by several people and is hidden from the feed. Only you can see it.
        </p>
      )}

      {post.media?.length > 0 && (
        <LikeBurst onLike={() => !post.likedByMe && toggleLike()}>
          <MediaCarousel media={post.media} caption={post.caption} />
        </LikeBurst>
      )}

      <div className="space-y-2 p-4 pt-3">
        <p className="whitespace-pre-line break-words text-sm leading-relaxed text-slate-700">
          {caption}
          {longCaption && !detail && (
            <button
              type="button"
              onClick={() => setExpanded((x) => !x)}
              className="ml-1 font-semibold text-brand-700 hover:underline"
              aria-expanded={expanded}
            >
              {expanded ? 'Show less' : 'Show more'}
            </button>
          )}
        </p>
        {post.tags?.length > 0 && (
          <ul className="flex flex-wrap gap-1.5" aria-label="Tags">
            {post.tags.map((t) => (
              <li key={t}>
                {onTagClick ? (
                  <button
                    type="button"
                    onClick={() => onTagClick(t)}
                    className="min-h-[44px] rounded-full bg-mint-100 px-4 text-sm font-semibold text-brand-700 hover:bg-brand-100"
                  >
                    #{t}
                  </button>
                ) : (
                  <span className="badge bg-mint-100 text-brand-700">#{t}</span>
                )}
              </li>
            ))}
          </ul>
        )}
      </div>

      <footer className="flex flex-wrap items-center gap-1 border-t border-slate-100 px-2 py-1.5">
        <ActionButton
          onClick={toggleLike}
          pressed={post.likedByMe}
          label={post.likedByMe ? 'Unlike' : 'Like'}
          className={post.likedByMe ? 'text-rose-600 hover:bg-rose-50' : 'text-slate-600 hover:bg-slate-100'}
        >
          <Emoji name="heart" decorative className={post.likedByMe ? '' : 'opacity-40 grayscale'} />
          <span>{post.likeCount}</span>
          <span className="sr-only">likes</span>
        </ActionButton>
        {detail ? (
          <span className="inline-flex items-center gap-1.5 px-2.5 py-1.5 text-sm font-semibold text-slate-600">
            <span aria-hidden><Emoji name="chat" decorative /></span> {post.commentCount}
            <span className="sr-only">comments</span>
          </span>
        ) : (
          <Link
            href={`/posts/${post.id}`}
            className="inline-flex min-h-[44px] items-center gap-1.5 rounded-xl px-3 py-2 text-sm font-semibold text-slate-600 transition hover:bg-slate-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-brand-600"
            aria-label={`${post.commentCount} comments. Open the post`}
          >
            <span aria-hidden><Emoji name="chat" decorative /></span> {post.commentCount}
          </Link>
        )}
        <ActionButton
          onClick={toggleSave}
          pressed={post.savedByMe}
          label={post.savedByMe ? 'Remove from saved' : 'Save post'}
          className={post.savedByMe ? 'text-brand-700 hover:bg-mint-100' : 'text-slate-600 hover:bg-slate-100'}
        >
          <span aria-hidden><Emoji name={post.savedByMe ? 'bookmark' : 'bookmark-tabs'} decorative /></span>
          <span className="hidden sm:inline">{post.savedByMe ? 'Saved' : 'Save'}</span>
        </ActionButton>
        <ActionButton onClick={share} label="Share this post" className="ml-auto text-slate-600 hover:bg-slate-100">
          <span aria-hidden><Emoji name="link" decorative /></span>
          <span className="hidden sm:inline">Share</span>
        </ActionButton>
      </footer>

      {!detail && <QuickComment post={post} onCommented={() => onChange((p) => ({ ...p, commentCount: p.commentCount + 1 }))} />}

      {notice && (
        <p role="status" className="border-t border-slate-100 bg-slate-50 px-4 py-2 text-sm text-slate-600">
          {notice}
        </p>
      )}

      {reporting && (
        <ReportDialog
          post={post}
          onClose={() => setReporting(false)}
          onReported={() => onChange((p) => ({ ...p, reportedByMe: true }))}
        />
      )}
    </article>
  );
}
