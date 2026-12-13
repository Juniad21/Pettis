'use client';

import { useState } from 'react';
import { api } from '@/lib/api';
import { timeAgo } from '@/lib/format';
import { LIMITS, POSTS_API } from '@/lib/postFormat';
import AuthorAvatar from '@/components/posts/AuthorAvatar';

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
        <p className="self-center text-sm italic text-slate-400">[removed]</p>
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
    if (!window.confirm(question)) return;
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
        <div className="flex flex-wrap items-center gap-x-2 text-xs text-slate-400">
          <span className="font-semibold text-slate-700">{comment.author.displayName}</span>
          {comment.mine && <span>(you)</span>}
          <time dateTime={comment.createdAt} title={new Date(comment.createdAt).toLocaleString()}>
            {timeAgo(comment.createdAt)}
          </time>
          {comment.editedAt && <span title={new Date(comment.editedAt).toLocaleString()}>· edited</span>}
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
              <span className={`mr-auto text-[11px] ${text.length > LIMITS.comment ? 'font-bold text-red-600' : 'text-slate-400'}`}>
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
          <p role="alert" className="mt-1 text-xs text-red-600">
            {error}
          </p>
        )}
        {!editing && (comment.canEdit || comment.canDelete) && (
          <div className="mt-1 flex gap-3 text-xs font-semibold">
            {comment.canEdit && (
              <button type="button" className="text-slate-500 hover:text-brand-700" onClick={() => setEditing(true)} disabled={busy}>
                Edit
              </button>
            )}
            {comment.canDelete && (
              <button type="button" className="text-slate-500 hover:text-red-600" onClick={remove} disabled={busy}>
                Delete
              </button>
            )}
          </div>
        )}
      </div>
    </li>
  );
}
