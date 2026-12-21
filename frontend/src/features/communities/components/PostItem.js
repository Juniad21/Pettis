// One reply in a discussion.
// Feature: Communities.
'use client';

import { useState } from 'react';
import { api } from '@/lib/api';
import { LIMITS } from '@/features/communities/utils/communityFormat';
import UserAvatar from '@/components/ui/UserAvatar';
import { confirmAction } from '@/components/ui/Modal';
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import { formatDayTime } from '@/lib/dateFormat';

/** One reply: inline edit for its author, delete for its author and for moderators, "[removed]" once deleted. */
export default function PostItem({ post, canModerate, onChanged }) {
  const [editing, setEditing] = useState(false);
  const [text, setText] = useState(post.body);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  if (post.deleted) {
    return (
      <article className="flex gap-3 rounded-2xl border border-dashed border-slate-200 px-4 py-3" aria-label="Removed reply">
        <UserAvatar user={null} size="sm" />
        <p className="self-center text-sm italic text-slate-600">[removed]</p>
      </article>
    );
  }

  async function save(e) {
    e.preventDefault();
    if (!text.trim() || text.length > LIMITS.reply) return;
    setBusy(true);
    setError('');
    try {
      onChanged(await api(`/api/posts/${post.id}`, { method: 'PUT', body: { body: text.trim() } }));
      setEditing(false);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  async function remove() {
    const question = post.mine ? 'Delete your reply?' : `Remove this reply by ${post.author.displayName}?`;
    if (!(await confirmAction(question))) return;
    setBusy(true);
    setError('');
    try {
      onChanged(await api(`/api/posts/${post.id}`, { method: 'DELETE' }));
    } catch (err) {
      setError(err.message);
      setBusy(false);
    }
  }

  return (
    <article className="card flex gap-3 p-4" aria-label={`Reply by ${post.author.displayName}`}>
      <UserAvatar user={post.author} size="sm" />
      <div className="min-w-0 flex-1">
        <div className="flex flex-wrap items-center gap-x-2 text-sm text-slate-600">
          <span className="font-semibold text-slate-700">{post.author.displayName}</span>
          {post.mine && <span>(you)</span>}
          <DateTimeBadge value={post.createdAt} variant="text" />
          {post.editedAt && <span title={formatDayTime(post.editedAt)}>· edited</span>}
        </div>
        {editing ? (
          <form onSubmit={save} className="mt-2 space-y-2">
            <label htmlFor={`edit-${post.id}`} className="sr-only">
              Edit your reply
            </label>
            <textarea
              id={`edit-${post.id}`}
              className="input resize-y"
              rows={3}
              value={text}
              onChange={(e) => setText(e.target.value)}
            />
            <div className="flex items-center justify-end gap-2">
              <span className={`mr-auto text-sm ${text.length > LIMITS.reply ? 'font-bold text-danger-700' : 'text-slate-600'}`}>
                {text.length}/{LIMITS.reply}
              </span>
              <button
                type="button"
                className="btn-outline"
                onClick={() => {
                  setEditing(false);
                  setText(post.body);
                }}
                disabled={busy}
              >
                Cancel
              </button>
              <button
                type="submit"
                className="btn-primary"
                disabled={busy || !text.trim() || text.length > LIMITS.reply}
              >
                {busy ? 'Saving…' : 'Save'}
              </button>
            </div>
          </form>
        ) : (
          <p className="mt-1 whitespace-pre-wrap break-words text-sm text-slate-700">{post.body}</p>
        )}
        {error && <p className="mt-2 rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>}
        {!editing && (post.canEdit || post.canDelete) && (
          <div className="-ml-2 mt-1 flex gap-1">
            {post.canEdit && (
              <button type="button" className="text-btn" onClick={() => setEditing(true)}>
                Edit
              </button>
            )}
            {post.canDelete && (
              <button type="button" className="text-btn !text-danger-700" onClick={remove} disabled={busy}>
                {post.mine ? 'Delete' : canModerate ? 'Remove (moderator)' : 'Delete'}
              </button>
            )}
          </div>
        )}
      </div>
    </article>
  );
}
