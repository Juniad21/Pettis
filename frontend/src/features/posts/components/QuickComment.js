// Write a comment without opening the post.
// Feature: Pet Posts.
'use client';

import { useId, useState } from 'react';
import { api } from '@/lib/api';
import { LIMITS, POSTS_API } from '@/features/posts/utils/postFormat';

/** Shows your own new comments under the post at once. Everybody's comments are on the post page. */
export default function QuickComment({ post, onCommented }) {
  const id = useId();
  const [text, setText] = useState('');
  const [mine, setMine] = useState([]);
  const [sending, setSending] = useState(false);
  const [error, setError] = useState('');

  async function send(e) {
    e.preventDefault();
    const body = text.trim();
    if (!body || sending) return;
    setSending(true);
    setError('');
    try {
      const comment = await api(`${POSTS_API}/${post.id}/comments`, { method: 'POST', body: { body } });
      setMine((list) => [...list, comment]);
      setText('');
      onCommented();
    } catch (err) {
      setError(err.fieldErrors?.body || err.message);
    } finally {
      setSending(false);
    }
  }

  return (
    <div className="border-t border-slate-100 px-4 py-2">
      {mine.map((c) => (
        <p key={c.id} className="animate-rise py-1 text-sm text-slate-700">
          <strong className="text-slate-900">You</strong> {c.body}
        </p>
      ))}
      <form onSubmit={send} className="flex items-center gap-2">
        <label htmlFor={id} className="sr-only">
          Add a comment
        </label>
        <input
          id={id}
          value={text}
          maxLength={LIMITS.comment}
          onChange={(e) => setText(e.target.value)}
          placeholder={post.petName ? `Say something nice about ${post.petName}` : 'Add a comment'}
          className="min-h-[44px] min-w-0 flex-1 bg-transparent text-base text-slate-800 placeholder:text-slate-500"
        />
        <button type="submit" disabled={!text.trim() || sending} className="text-btn">
          {sending ? 'Sending' : 'Post'}
        </button>
      </form>
      {error && (
        <p role="alert" className="pb-1 text-sm text-danger-700">
          {error}
        </p>
      )}
    </div>
  );
}
