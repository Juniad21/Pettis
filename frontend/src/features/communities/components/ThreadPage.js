// One discussion with its replies.
// Feature: Communities.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams } from 'next/navigation';
import { api } from '@/lib/api';
import { LIMITS } from '@/features/communities/utils/communityFormat';
import PostItem from '@/features/communities/components/PostItem';
import RoleBadge from '@/features/communities/components/RoleBadge';
import TopicBadge from '@/features/communities/components/TopicBadge';
import UserAvatar from '@/components/ui/UserAvatar';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import DateTimeBadge from '@/components/ui/DateTimeBadge';

const PAGE_SIZE = 30;

export default function ThreadPage() {
  const { threadId } = useParams();
  const [thread, setThread] = useState(null);
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [notFound, setNotFound] = useState(false);
  const [error, setError] = useState('');
  const [reply, setReply] = useState('');
  const [sending, setSending] = useState(false);
  const [replyError, setReplyError] = useState('');
  const [modBusy, setModBusy] = useState(false);
  const [joining, setJoining] = useState(false);

  const load = useCallback(
    async (p = page) => {
      try {
        const t = await api(`/api/threads/${threadId}?page=${p}&size=${PAGE_SIZE}`);
        setThread(t);
        setError('');
        return t;
      } catch (e) {
        if (e.status === 404) setNotFound(true);
        else setError(e.message);
        return null;
      } finally {
        setLoading(false);
      }
    },
    [threadId, page]
  );

  useEffect(() => {
    load(page);
  }, [load, page]);

  async function sendReply(e) {
    e.preventDefault();
    const body = reply.trim();
    if (!body || reply.length > LIMITS.reply) return;
    setSending(true);
    setReplyError('');
    try {
      await api(`/api/threads/${threadId}/posts`, { method: 'POST', body: { body } });
      setReply('');
      // Jump to the last page, where the new reply is
      const lastPage = Math.max(0, Math.ceil((thread.replies.totalElements + 1) / PAGE_SIZE) - 1);
      if (lastPage === page) await load(page);
      else setPage(lastPage);
    } catch (err) {
      setReplyError(err.message);
      if (err.status === 409) load(page); // locked meanwhile: refresh the controls
    } finally {
      setSending(false);
    }
  }

  async function moderate(kind, value) {
    setModBusy(true);
    setError('');
    try {
      await api(`/api/threads/${threadId}/${kind}`, { method: 'PATCH', body: { [kind === 'pin' ? 'pinned' : 'locked']: value } });
      await load(page);
    } catch (e) {
      setError(e.message);
    } finally {
      setModBusy(false);
    }
  }

  async function join() {
    setJoining(true);
    try {
      await api(`/api/communities/${thread.community.id}/join`, { method: 'POST' });
      await load(page);
    } catch (e) {
      setReplyError(e.message);
    } finally {
      setJoining(false);
    }
  }

  function replaceReply(updated) {
    setThread((t) => ({
      ...t,
      replyCount: updated.deleted && !t.replies.items.find((p) => p.id === updated.id)?.deleted ? t.replyCount - 1 : t.replyCount,
      replies: { ...t.replies, items: t.replies.items.map((p) => (p.id === updated.id ? updated : p)) },
    }));
  }

  if (loading && !thread) return <Spinner />;

  if (notFound) {
    return (
      <div className="card flex flex-col items-center gap-3 px-4 py-12 text-center">
        <span className="text-5xl" aria-hidden>
          <Emoji name="compass" decorative />
        </span>
        <h1 className="text-lg font-bold text-brand-900">Discussion not found</h1>
        <p className="text-sm text-slate-600">It may have been deleted together with its community.</p>
        <Link href="/communities" className="btn-primary">
          Back to communities
        </Link>
      </div>
    );
  }

  if (!thread) {
    return (
      <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">
        <span>{error || 'The discussion could not be loaded.'}</span>
        <button type="button" onClick={() => load(page)} className="text-btn !text-danger-700 underline">
          Try again
        </button>
      </div>
    );
  }

  const replies = thread.replies;

  return (
    <div className="space-y-5">
      <nav aria-label="Breadcrumb" className="flex flex-wrap items-center gap-1 text-sm">
        <Link href="/communities" className="text-btn">
          Communities
        </Link>
        <span className="text-slate-600">/</span>
        <Link href={`/communities/${thread.community.id}`} className="text-btn">
          {thread.community.name}
        </Link>
      </nav>

      <article className="card p-5">
        <div className="flex flex-wrap items-center gap-1.5">
          <TopicBadge topic={thread.community.topic} />
          {thread.pinned && <span className="badge bg-mint-100 text-brand-700"><Emoji name="push-pin" decorative /> Pinned</span>}
          {thread.locked && <span className="badge bg-slate-100 text-slate-600"><Emoji name="lock" decorative /> Locked</span>}
        </div>
        <h1 className="mt-2 text-2xl font-extrabold text-brand-900">{thread.title}</h1>
        <div className="mt-2 flex items-center gap-2 text-sm text-slate-600">
          <UserAvatar user={thread.author} size="sm" />
          <span className="font-semibold text-slate-700">{thread.author?.displayName || 'Former member'}</span>
          <span>· <DateTimeBadge value={thread.createdAt} variant="text" /></span>
        </div>
        <p className="mt-4 whitespace-pre-wrap break-words text-sm leading-relaxed text-slate-700">{thread.body}</p>

        {thread.canModerate && (
          <div className="mt-4 flex flex-wrap items-center gap-2 border-t border-slate-100 pt-3">
            <span className="mr-1 flex items-center gap-1 text-sm font-semibold text-slate-600">
              Moderator tools <RoleBadge role={thread.myRole} />
            </span>
            <button
              type="button"
              className="btn-outline"
              onClick={() => moderate('pin', !thread.pinned)}
              disabled={modBusy}
            >
              {thread.pinned ? 'Unpin' : <><Emoji name="push-pin" decorative /> Pin</>}
            </button>
            <button
              type="button"
              className="btn-outline"
              onClick={() => moderate('lock', !thread.locked)}
              disabled={modBusy}
            >
              {thread.locked ? <><Emoji name="unlock" decorative /> Unlock</> : <><Emoji name="lock" decorative /> Lock</>}
            </button>
          </div>
        )}
      </article>

      {error && <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>}

      <section aria-label="Replies" className="space-y-3">
        <h2 className="text-sm font-bold uppercase tracking-wide text-slate-600">
          {thread.replyCount} {thread.replyCount === 1 ? 'reply' : 'replies'}
        </h2>
        {replies.items.length === 0 ? (
          <p className="rounded-xl border-2 border-dashed border-slate-200 px-4 py-8 text-center text-sm text-slate-600">
            No replies yet. {thread.canReply ? 'Be the first to answer.' : ''}
          </p>
        ) : (
          <ul className="space-y-3">
            {replies.items.map((p) => (
              <li key={p.id}>
                <PostItem post={p} canModerate={thread.canModerate} onChanged={replaceReply} />
              </li>
            ))}
          </ul>
        )}
        {replies.totalPages > 1 && (
          <nav aria-label="Reply pages" className="flex items-center justify-center gap-3">
            <button type="button" className="btn-outline" disabled={page === 0} onClick={() => setPage((x) => x - 1)}>
              ← Earlier
            </button>
            <span className="text-sm text-slate-600">
              Page {page + 1} of {replies.totalPages}
            </span>
            <button
              type="button"
              className="btn-outline"
              disabled={page + 1 >= replies.totalPages}
              onClick={() => setPage((x) => x + 1)}
            >
              Later →
            </button>
          </nav>
        )}
      </section>

      {thread.locked ? (
        <div role="status" className="flex items-center gap-3 rounded-2xl bg-slate-100 px-4 py-3 text-sm text-slate-600">
          <span aria-hidden className="text-xl">
            <Emoji name="lock" decorative />
          </span>
          <span>This discussion is locked. New replies are turned off.</span>
          {replyError && <span className="ml-auto text-danger-700">{replyError}</span>}
        </div>
      ) : thread.canReply ? (
        <form onSubmit={sendReply} className="card space-y-2 p-4">
          <label htmlFor="reply" className="label">
            Your reply
          </label>
          <textarea
            id="reply"
            className="input resize-y"
            rows={4}
            value={reply}
            onChange={(e) => setReply(e.target.value)}
            placeholder="Share your experience or answer the question"
          />
          {replyError && <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{replyError}</p>}
          <div className="flex items-center justify-between gap-2">
            <span className={`text-sm ${reply.length > LIMITS.reply ? 'font-bold text-danger-700' : 'text-slate-600'}`}>
              {reply.length}/{LIMITS.reply}
            </span>
            <button type="submit" className="btn-primary" disabled={sending || !reply.trim() || reply.length > LIMITS.reply}>
              {sending ? 'Posting…' : 'Post reply'}
            </button>
          </div>
        </form>
      ) : (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl bg-sun-50 px-4 py-3 text-sm text-sun-600">
          <span>Join {thread.community.name} to reply.</span>
          <button type="button" className="btn-primary" onClick={join} disabled={joining}>
            {joining ? 'Joining…' : 'Join community'}
          </button>
          {replyError && <span className="w-full text-danger-700">{replyError}</span>}
        </div>
      )}
    </div>
  );
}
