// Asks why a report is being closed.
// Feature: Lost and Found.
// FLOW: onConfirm is markFound in ReportDetailPage.js -> PATCH /api/lost-found/reports/{id}/resolved.
// MODIFY: the reasons are RESOLVED_REASON_OPTIONS in lostFoundFormat.js and LostFoundResolvedReason.java.
'use client';

import { useState } from 'react';
import { RESOLVED_REASON_OPTIONS } from '@/features/lostfound/utils/lostFoundFormat';
import Button from '@/components/ui/Button';
import Modal from '@/components/ui/Modal';
import OptionCards from '@/components/ui/OptionCards';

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
    <Modal open title={`How was ${petName} found?`} icon="party" onClose={() => !busy && onClose()}>
      <form onSubmit={submit} className="space-y-4">
        <OptionCards
          legend="Choose one (optional)"
          options={RESOLVED_REASON_OPTIONS}
          value={reason}
          onChange={setReason}
          columns={1}
          disabled={busy}
        />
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
        {error && <p role="alert" className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>}
        <div className="flex flex-col gap-3 sm:flex-row">
          <Button type="submit" icon="check" loading={busy} className="sm:flex-1">
            Mark as found
          </Button>
          <Button variant="secondary" onClick={onClose} disabled={busy}>
            Cancel
          </Button>
        </div>
      </form>
    </Modal>
  );
}
