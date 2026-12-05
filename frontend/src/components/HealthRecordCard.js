'use client';

import { useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { SEVERITY_META, TYPE_META, followUpLabel, formatDate, isPdfUrl, severityLabel } from '@/lib/healthFormat';
import PetAvatar from '@/components/PetAvatar';

const DETAIL_FIELDS = [
  ['vetName', 'Vet'],
  ['clinicName', 'Clinic'],
  ['diagnosis', 'Diagnosis'],
  ['treatment', 'Treatment'],
  ['medication', 'Medication'],
];

/**
 * One entry of the health timeline. `preview` hides the actions (used by the form's live preview).
 * `onDeleted(id)` is called after a confirmed delete succeeded.
 * `onChanged(record)` is called with the updated record after the follow-up was marked done or undone.
 */
export default function HealthRecordCard({ record, onDeleted, onChanged, preview = false }) {
  const [deleting, setDeleting] = useState(false);
  const [toggling, setToggling] = useState(false);
  const [error, setError] = useState('');
  const meta = TYPE_META[record.type] || TYPE_META.MEDICAL_HISTORY;
  const details = DETAIL_FIELDS.filter(([key]) => record[key]);
  const followUpDone = Boolean(record.followUpDone);
  const followUpOverdue =
    !followUpDone && record.daysUntilFollowUp !== null && record.daysUntilFollowUp !== undefined && record.daysUntilFollowUp < 0;

  async function toggleFollowUpDone() {
    setToggling(true);
    setError('');
    try {
      const updated = await api(`/api/health-records/${record.id}/follow-up-done`, {
        method: 'PATCH',
        body: { done: !followUpDone },
      });
      onChanged?.(updated);
    } catch (e) {
      setError(e.message);
    } finally {
      setToggling(false);
    }
  }

  async function handleDelete() {
    if (!window.confirm(`Delete "${record.title}" from ${record.petName}'s health records? This cannot be undone.`)) {
      return;
    }
    setDeleting(true);
    setError('');
    try {
      await api(`/api/health-records/${record.id}`, { method: 'DELETE' });
      onDeleted?.(record.id);
    } catch (e) {
      setError(e.message);
      setDeleting(false);
    }
  }

  return (
    <article className="rounded-xl border border-slate-100 bg-white p-4 transition hover:border-brand-200">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="flex min-w-0 items-center gap-3">
          <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-brand-50 text-lg" aria-hidden>
            {meta.icon}
          </span>
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-2">
              <h3 className="break-words text-base font-extrabold text-slate-900">{record.title || 'Untitled record'}</h3>
              <span className={`badge ${meta.chip}`}>{meta.label}</span>
              {record.severity && (
                <span className={`badge ${SEVERITY_META[record.severity]?.chip || ''}`}>
                  {severityLabel(record.severity)}
                </span>
              )}
            </div>
            <p className="mt-0.5 flex flex-wrap items-center gap-1.5 text-xs text-slate-500">
              <PetAvatar photoUrl={record.petPhotoUrl} name={record.petName} size="h-5 w-5 !ring-0 !text-xs" />
              <span>{record.petName || 'Pet'}</span>
              <span aria-hidden>•</span>
              <span>{record.recordDate ? formatDate(record.recordDate) : 'No date'}</span>
            </p>
          </div>
        </div>
        {!preview && (
          <div className="flex shrink-0 items-center gap-2">
            <Link href={`/health-records/${record.id}/edit`} className="btn-outline !py-1.5 text-xs">
              Edit
            </Link>
            <button
              type="button"
              onClick={handleDelete}
              disabled={deleting}
              className="btn-outline !py-1.5 text-xs !text-red-600 hover:!bg-red-50"
              aria-label={`Delete ${record.title}`}
            >
              {deleting ? 'Deleting...' : 'Delete'}
            </button>
          </div>
        )}
      </div>

      {details.length > 0 && (
        <dl className="mt-3 grid gap-2 text-xs sm:grid-cols-2">
          {details.map(([key, label]) => (
            <div key={key} className="rounded-lg bg-slate-50 p-2">
              <dt className="text-[10px] font-bold uppercase tracking-wide text-slate-400">{label}</dt>
              <dd className="break-words font-bold text-slate-700">{record[key]}</dd>
            </div>
          ))}
        </dl>
      )}

      {record.details && (
        <p className="mt-3 whitespace-pre-line break-words text-sm text-slate-600">{record.details}</p>
      )}

      {(record.followUpDate || record.attachmentUrl) && (
        <div className="mt-3 flex flex-wrap items-center gap-2 text-xs">
          {record.followUpDate && (
            <span
              className={`badge ${
                followUpDone || followUpOverdue ? 'bg-slate-100 text-slate-500' : 'bg-sun-50 text-sun-600'
              }`}
            >
              📅 Follow-up {formatDate(record.followUpDate)}
            </span>
          )}
          {record.followUpDate && followUpDone && <span className="badge bg-brand-50 text-brand-700">✓ Follow-up done</span>}
          {record.followUpDate && followUpOverdue && <span className="badge bg-red-50 text-red-700">Overdue follow-up</span>}
          {record.followUpDate &&
            !followUpDone &&
            !followUpOverdue &&
            record.daysUntilFollowUp !== null &&
            record.daysUntilFollowUp !== undefined && (
              <span className="text-slate-500">{followUpLabel(record.daysUntilFollowUp)}</span>
            )}
          {record.followUpDate && !preview && (
            <button
              type="button"
              onClick={toggleFollowUpDone}
              disabled={toggling || deleting}
              aria-pressed={followUpDone}
              className={`btn-outline !px-2.5 !py-1 text-xs ${followUpDone ? '' : '!border-brand-200 !text-brand-700 hover:!bg-brand-50'}`}
            >
              {toggling ? 'Saving...' : followUpDone ? 'Undo' : 'Mark follow-up done'}
            </button>
          )}
          {record.attachmentUrl && (
            <a
              href={record.attachmentUrl}
              target="_blank"
              rel="noreferrer"
              className="ml-auto font-semibold text-brand-700 hover:underline"
            >
              {isPdfUrl(record.attachmentUrl) ? '📄 View PDF' : '🖼️ View attachment'}
            </a>
          )}
        </div>
      )}

      {error && <p className="mt-3 rounded-lg bg-red-50 px-3 py-2 text-xs text-red-700">{error}</p>}
    </article>
  );
}
