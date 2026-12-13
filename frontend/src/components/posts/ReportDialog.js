'use client';

import { useState } from 'react';
import { api } from '@/lib/api';
import { LIMITS, POSTS_API, REPORT_REASONS } from '@/lib/postFormat';
import Dialog from '@/components/communities/Dialog';

/** Report a post: a reason and an optional note. One report per user per post (the server answers 409 twice). */
export default function ReportDialog({ post, onClose, onReported }) {
  const [reason, setReason] = useState('');
  const [note, setNote] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [done, setDone] = useState('');

  async function submit(e) {
    e.preventDefault();
    if (!reason) {
      setError('Choose a reason.');
      return;
    }
    setBusy(true);
    setError('');
    try {
      const res = await api(`${POSTS_API}/${post.id}/report`, { method: 'POST', body: { reason, note: note.trim() || null } });
      setDone(res.message);
      onReported?.();
    } catch (err) {
      if (err.status === 409) onReported?.();
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <Dialog title="Report this post" onClose={onClose}>
      {done ? (
        <div className="space-y-4" role="status">
          <p className="rounded-lg bg-brand-50 px-3 py-2 text-sm text-brand-800">{done}</p>
          <div className="flex justify-end">
            <button type="button" className="btn-primary" onClick={onClose}>
              Close
            </button>
          </div>
        </div>
      ) : (
        <form onSubmit={submit} className="space-y-4">
          <fieldset>
            <legend className="label">Why are you reporting it?</legend>
            <div className="space-y-2">
              {REPORT_REASONS.map((r) => (
                <label
                  key={r.value}
                  className={`flex cursor-pointer items-start gap-3 rounded-xl border px-3 py-2.5 transition ${
                    reason === r.value ? 'border-brand-500 bg-brand-50' : 'border-slate-200 hover:bg-slate-50'
                  }`}
                >
                  <input
                    type="radio"
                    name="reason"
                    value={r.value}
                    checked={reason === r.value}
                    onChange={() => setReason(r.value)}
                    className="mt-1 accent-brand-700"
                  />
                  <span>
                    <span className="block text-sm font-semibold text-slate-800">{r.label}</span>
                    <span className="block text-xs text-slate-500">{r.hint}</span>
                  </span>
                </label>
              ))}
            </div>
          </fieldset>
          <div>
            <label htmlFor="report-note" className="label">
              Note (optional)
            </label>
            <textarea
              id="report-note"
              className="input resize-y"
              rows={3}
              maxLength={LIMITS.reportNote}
              value={note}
              onChange={(e) => setNote(e.target.value)}
              placeholder="Anything that helps us understand the problem"
            />
            <p className="mt-1 text-right text-[11px] text-slate-400">
              {note.length}/{LIMITS.reportNote}
            </p>
          </div>
          {error && (
            <p role="alert" className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">
              {error}
            </p>
          )}
          <div className="flex justify-end gap-2">
            <button type="button" className="btn-outline" onClick={onClose}>
              Cancel
            </button>
            <button type="submit" className="btn-primary bg-red-600 hover:bg-red-700" disabled={busy}>
              {busy ? 'Sending...' : 'Send report'}
            </button>
          </div>
        </form>
      )}
    </Dialog>
  );
}
