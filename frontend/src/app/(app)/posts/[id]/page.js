'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams, useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import { COMMENT_PAGE_SIZE, LIMITS, POSTS_API } from '@/lib/postFormat';
import PostCard from '@/components/posts/PostCard';
import CommentItem from '@/components/posts/CommentItem';
import Spinner from '@/components/Spinner';

export default function PostDetailPage() {
  const { id } = useParams();
  const router = useRouter();
  const [post, setPost] = useState(null);
  const [loading, setLoading] = useState(true);
  const [notFound, setNotFound] = useState(false);
  const [error, setError] = useState('');

  const [comments, setComments] = useState([]);
  const [commentPage, setCommentPage] = useState(-1);
  const [commentTotalPages, setCommentTotalPages] = useState(0);
  const [commentsLoading, setCommentsLoading] = useState(false);
  const [commentsError, setCommentsError] = useState('');

  const [draft, setDraft] = useState('');
  const [sending, setSending] = useState(false);
  const [sendError, setSendError] = useState('');

  const loadPost = useCallback(async () => {
    setLoading(true);
    try {
      setPost(await api(`${POSTS_API}/${id}`));
      setError('');
    } catch (e) {
      if (e.status === 404) setNotFound(true);
      else setError(e.message);
    } finally {
      setLoading(false);
    }
  }, [id]);

  const loadComments = useCallback(
    async (page) => {
      setCommentsLoading(true);
      try {
        const res = await api(`${POSTS_API}/${id}/comments?page=${page}&size=${COMMENT_PAGE_SIZE}`);
        setComments((list) => (page === 0 ? res.items : [...list, ...res.items.filter((c) => !list.some((x) => x.id === c.id))]));
        setCommentPage(page);
        setCommentTotalPages(res.totalPages);
        setCommentsError('');
      } catch (e) {
        setCommentsError(e.message);
      } finally {
        setCommentsLoading(false);
      }
    },
    [id]
  );

  useEffect(() => {
    loadPost();
    loadComments(0);
  }, [loadPost, loadComments]);

  async function sendComment(e) {
    e.preventDefault();
    const body = draft.trim();
    if (!body || body.length > LIMITS.comment) return;
    setSending(true);
    setSendError('');
    try {
      const created = await api(`${POSTS_API}/${id}/comments`, { method: 'POST', body: { body } });
      setDraft('');
      setPost((p) => (p ? { ...p, commentCount: p.commentCount + 1 } : p));
      if (commentPage + 1 >= commentTotalPages) {
        setComments((list) => [...list, created]);
      } else {
        await loadComments(commentPage + 1);
      }
    } catch (err) {
      setSendError(err.fieldErrors?.body || err.message);
    } finally {
      setSending(false);
    }
  }

  function commentChanged(updated, removed = false) {
    setComments((list) => list.map((c) => (c.id === updated.id ? updated : c)));
    if (removed) setPost((p) => (p ? { ...p, commentCount: Math.max(0, p.commentCount - 1) } : p));
  }

  if (loading && !post) return <Spinner />;

  if (notFound) {
    return (
      <div className="card mx-auto max-w-lg space-y-3 p-8 text-center">
        <span className="text-5xl" aria-hidden>
          🙈
        </span>
        <h1 className="text-lg font-bold text-slate-800">Post not found</h1>
        <p className="text-sm text-slate-500">It may have been deleted, or it is hidden while it is under review.</p>
        <Link href="/posts" className="btn-primary">
          Back to Pet Posts
        </Link>
      </div>
    );
  }

  if (error && !post) {
    return (
      <div className="mx-auto max-w-2xl space-y-3">
        <p role="alert" className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">
          {error}{' '}
          <button type="button" onClick={loadPost} className="font-semibold underline">
            Try again
          </button>
        </p>
      </div>
    );
  }

  const hasMore = commentPage + 1 < commentTotalPages;

  return (
    <div className="mx-auto max-w-2xl space-y-5">
      <Link href="/posts" className="text-sm font-semibold text-brand-700 hover:underline">
        ← Back to Pet Posts
      </Link>

      <PostCard
        post={post}
        detail
        onChange={(fn) => setPost((p) => fn(p))}
        onDeleted={() => router.push('/posts')}
        onTagClick={(t) => router.push(`/posts?tag=${encodeURIComponent(t)}`)}
      />

      <section aria-labelledby="comments-title" className="space-y-3">
        <h2 id="comments-title" className="text-lg font-bold text-slate-900">
          Comments <span className="text-sm font-semibold text-slate-400">{post.commentCount}</span>
        </h2>

        <form onSubmit={sendComment} className="card space-y-2 p-4">
          <label htmlFor="new-comment" className="label">
            Add a comment
          </label>
          <textarea
            id="new-comment"
            className="input resize-y"
            rows={2}
            value={draft}
            onChange={(e) => setDraft(e.target.value)}
            placeholder={post.petName ? `Say something nice about ${post.petName}` : 'Say something nice'}
            aria-describedby="new-comment-error"
          />
          <div className="flex items-center justify-end gap-2">
            <span className={`mr-auto text-[11px] ${draft.length > LIMITS.comment ? 'font-bold text-red-600' : 'text-slate-400'}`}>
              {draft.length}/{LIMITS.comment}
            </span>
            <button type="submit" className="btn-primary" disabled={sending || !draft.trim() || draft.length > LIMITS.comment}>
              {sending ? 'Posting…' : 'Comment'}
            </button>
          </div>
          {sendError && (
            <p id="new-comment-error" role="alert" className="text-xs font-medium text-red-600">
              {sendError}
            </p>
          )}
        </form>

        {commentsError && (
          <p role="alert" className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">
            {commentsError}{' '}
            <button type="button" onClick={() => loadComments(Math.max(0, commentPage + 1))} className="font-semibold underline">
              Try again
            </button>
          </p>
        )}

        {commentPage === -1 && commentsLoading ? (
          <Spinner />
        ) : comments.length === 0 && !commentsError ? (
          <p className="rounded-xl border-2 border-dashed border-slate-200 px-4 py-8 text-center text-sm text-slate-500">
            No comments yet. Be the first to say hello!
          </p>
        ) : (
          <ul className="space-y-2" aria-busy={commentsLoading}>
            {comments.map((c) => (
              <CommentItem key={c.id} comment={c} onChanged={commentChanged} />
            ))}
          </ul>
        )}

        {hasMore && (
          <div className="flex justify-center">
            <button type="button" className="btn-outline" onClick={() => loadComments(commentPage + 1)} disabled={commentsLoading}>
              {commentsLoading ? 'Loading…' : 'Load more comments'}
            </button>
          </div>
        )}
      </section>
    </div>
  );
}
