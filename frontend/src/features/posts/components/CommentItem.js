// One comment.
// Feature: Pet Posts.
'use client';

import { useState } from 'react';
import { api } from '@/lib/api';
import { } from '@/lib/format';
import { LIMITS, POSTS_API } from '@/features/posts/utils/postFormat';
import AuthorAvatar from '@/features/posts/components/AuthorAvatar';
import { confirmAction } from '@/components/ui/Modal';
import { formatDayTime } from '@/lib/dateFormat';
import DateTimeBadge from '@/components/ui/DateTimeBadge';

/** One comment: inline edit for its author, delete for its author and the post's author, "[removed]" once deleted. */
export default function CommentItem({ comment, onChanged }) {
  const [editing, setEditing] = useState(false);
  const [text, setText] = useState(comment.body);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  if (comment.deleted) {
    return (
      <li className="flex gap-3 rounded-2xl border border-dashed border-slate-200 px-4 py-3" aria-label="Removed comment">
        <AuthorAvatar author={null} size="sm" />
        <p className="self-center text-sm italic text-slate-600">[removed]</p>
      </li>
    );
  }

  async function save(e) {
    e.preventDefault();
    const body = text.trim();
    if (!body || body.length > LIMITS.comment) return;
    setBusy(true);
    setError('');
    try {
      onChanged(await api(`${POSTS_API}/comments/${comment.id}`, { method: 'PUT', body: { body } }));
      setEditing(false);
    } catch (err) {
      setError(err.fieldErrors?.body || err.message);
    } finally {
      setBusy(false);
    }
  }

  async function remove() {
    const question = comment.mine ? 'Delete your comment?' : `Remove this comment by ${comment.author.displayName}?`;
    if (!(await confirmAction(question))) return;
    setBusy(true);
    setError('');
    try {
      onChanged(await api(`${POSTS_API}/comments/${comment.id}`, { method: 'DELETE' }), true);
    } catch (err) {
      setError(err.message);
      setBusy(false);
    }
  }

  return (
    <li className="flex gap-3 rounded-2xl bg-white px-4 py-3 ring-1 ring-black/5" aria-label={`Comment by ${comment.author.displayName}`}>
      <AuthorAvatar author={comment.author} size="sm" />
      <div className="min-w-0 flex-1">
        <div className="flex flex-wrap items-center gap-x-2 text-sm text-slate-600">
          <span className="font-semibold text-slate-700">{comment.author.displayName}</span>
          {comment.mine && <span>(you)</span>}
          <DateTimeBadge value={comment.createdAt} variant="text" />
          {comment.editedAt && <span title={formatDayTime(comment.editedAt)}>· edited</span>}
        </div>
        {editing ? (
          <form onSubmit={save} className="mt-2 space-y-2">
            <label htmlFor={`edit-comment-${comment.id}`} className="sr-only">
              Edit your comment
            </label>
            <textarea
              id={`edit-comment-${comment.id}`}
              className="input resize-y"
              rows={2}
              value={text}
              onChange={(e) => setText(e.target.value)}
            />
            <div className="flex items-center justify-end gap-2">
              <span className={`mr-auto text-sm ${text.length > LIMITS.comment ? 'font-bold text-danger-700' : 'text-slate-600'}`}>
                {text.length}/{LIMITS.comment}
              </span>
              <button
                type="button"
                className="btn-outline"
                onClick={() => {
                  setEditing(false);
                  setText(comment.body);
                  setError('');
                }}
              >
                Cancel
              </button>
              <button type="submit" className="btn-primary" disabled={busy || !text.trim() || text.length > LIMITS.comment}>
                Save
              </button>
            </div>
          </form>
        ) : (
          <p className="mt-1 whitespace-pre-line break-words text-sm text-slate-700">{comment.body}</p>
        )}
        {error && (
          <p role="alert" className="mt-1 text-sm text-danger-700">
            {error}
          </p>
        )}
        {!editing && (comment.canEdit || comment.canDelete) && (
          <div className="-ml-2 mt-1 flex gap-1">
            {comment.canEdit && (
              <button type="button" className="text-btn" onClick={() => setEditing(true)} disabled={busy}>
                Edit
              </button>
            )}
            {comment.canDelete && (
              <button type="button" className="text-btn !text-danger-700" onClick={remove} disabled={busy}>
                Delete
              </button>
            )}
          </div>
        )}
      </div>
    </li>
  );
}
