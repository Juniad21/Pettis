'use client';

import { useEffect, useState } from 'react';
import { RESOLVED_REASON_OPTIONS } from '@/lib/lostFoundFormat';

/**
 * "How was <pet> found?" dialog for marking a MISSING report as found. The reason is optional: without one
 * the backend picks "via QR scan" when the tag was scanned or a finder wrote in after the report.
 * onConfirm({reason, note}) may throw; its message is shown.
 */
export default function LostFoundResolveDialog({ petName, onConfirm, onClose }) {
  const [reason, setReason] = useState('');
  const [note, setNote] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    const onKey = (e) => e.key === 'Escape' && !busy && onClose();
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [busy, onClose]);

  async function submit(e) {
    e.preventDefault();
    setBusy(true);
    setError('');
    try {
      await onConfirm({ reason: reason || null, note: note.trim() || null });
    } catch (err) {
      setError(err.message);
      setBusy(false);
    }
  }

  return (
    <div className="fixed inset-0 z-50 flex items-end justify-center bg-black/40 sm:items-center" onClick={() => !busy && onClose()}>
      <form
        role="dialog"
        aria-modal="true"
        aria-labelledby="lf-resolve-title"
        onSubmit={submit}
        onClick={(e) => e.stopPropagation()}
        className="max-h-[92vh] w-full max-w-md space-y-3 overflow-y-auto rounded-t-3xl bg-white p-5 shadow-2xl sm:rounded-3xl"
      >
        <h2 id="lf-resolve-title" className="text-lg font-extrabold text-slate-900">
          🎉 How was {petName} found?
        </h2>
        <fieldset className="space-y-2">
          <legend className="label">Choose one (optional)</legend>
          {RESOLVED_REASON_OPTIONS.map((o) => (
            <label
              key={o.value}
              className={`flex min-h-[44px] cursor-pointer items-center gap-3 rounded-xl border px-3 py-2 text-sm ${
                reason === o.value ? 'border-brand-500 bg-brand-50' : 'border-slate-200'
              }`}
            >
              <input
                type="radio"
                name="lf-reason"
                value={o.value}
                checked={reason === o.value}
                onChange={() => setReason(o.value)}
                className="h-4 w-4 accent-brand-700"
              />
              {o.label}
            </label>
          ))}
        </fieldset>
        <div>
          <label htmlFor="lf-resolve-note" className="label">
            Note (optional)
          </label>
          <textarea
            id="lf-resolve-note"
            className="input min-h-[72px]"
            maxLength={300}
            value={note}
            onChange={(e) => setNote(e.target.value)}
            placeholder="e.g. A neighbour scanned the tag and called me."
          />
        </div>
        {error && <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}
        <div className="flex flex-wrap gap-2">
          <button type="submit" disabled={busy} className="btn-primary min-h-[44px] flex-1">
            {busy ? 'Saving...' : 'Mark as found'}
          </button>
          <button type="button" onClick={onClose} disabled={busy} className="btn-outline min-h-[44px]">
            Cancel
          </button>
        </div>
      </form>
    </div>
  );
}
