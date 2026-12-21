// One health entry.
// Feature: Health Records.
'use client';

import { useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { mediaUrl } from '@/lib/media';
import { SEVERITY_META, TYPE_META, followUpLabel, isPdfUrl, severityLabel } from '@/features/healthrecords/utils/healthFormat';
import PetAvatar from '@/components/ui/PetAvatar';
import Emoji from '@/components/ui/Emoji';
import { confirmAction } from '@/components/ui/Modal';
import DateTimeBadge from '@/components/ui/DateTimeBadge';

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
    if (!(await confirmAction(`Delete "${record.title}" from ${record.petName}'s health records? This cannot be undone.`))) {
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
    <article className="rounded-2xl border border-slate-200 bg-white p-4 transition hover:border-brand-300 hover:shadow-card">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="flex min-w-0 items-center gap-3">
          <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-mint-100 text-lg" aria-hidden>
            <Emoji name={meta.icon} decorative />
          </span>
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-2">
              <h3 className="break-words text-base font-extrabold text-brand-900">{record.title || 'Untitled record'}</h3>
              <span className={`badge ${meta.chip}`}>{meta.label}</span>
              {record.severity && (
                <span className={`badge ${SEVERITY_META[record.severity]?.chip || ''}`}>
                  {severityLabel(record.severity)}
                </span>
              )}
            </div>
            <p className="mt-0.5 flex flex-wrap items-center gap-1.5 text-sm text-slate-600">
              <PetAvatar photoUrl={record.petPhotoUrl} name={record.petName} size="h-5 w-5 !ring-0 !text-xs" />
              <span>{record.petName || 'Pet'}</span>
              <span aria-hidden>•</span>
              <span>{record.recordDate ? <DateTimeBadge value={record.recordDate} variant="text" dateOnly /> : 'No date'}</span>
            </p>
          </div>
        </div>
        {!preview && (
          <div className="flex shrink-0 items-center gap-2">
            <Link href={`/health-records/${record.id}/edit`} className="btn-outline">
              Edit
            </Link>
            <button
              type="button"
              onClick={handleDelete}
              disabled={deleting}
              className="btn-outline !text-danger-700 hover:!bg-danger-50"
              aria-label={`Delete ${record.title}`}
            >
              {deleting ? 'Deleting...' : 'Delete'}
            </button>
          </div>
        )}
      </div>

      {details.length > 0 && (
        <dl className="mt-3 grid gap-2 text-sm sm:grid-cols-2">
          {details.map(([key, label]) => (
            <div key={key} className="rounded-lg bg-slate-50 p-2">
              <dt className="text-xs font-bold uppercase tracking-wide text-slate-600">{label}</dt>
              <dd className="break-words font-bold text-slate-700">{record[key]}</dd>
            </div>
          ))}
        </dl>
      )}

      {record.details && (
        <p className="mt-3 whitespace-pre-line break-words text-sm text-slate-600">{record.details}</p>
      )}

      {(record.followUpDate || record.attachmentUrl) && (
        <div className="mt-3 flex flex-wrap items-center gap-2 text-sm">
          {record.followUpDate && (
            <span
              className={`badge ${
                followUpDone || followUpOverdue ? 'bg-slate-100 text-slate-600' : 'bg-sun-50 text-sun-600'
              }`}
            >
              <Emoji name="calendar" decorative /> Follow-up <DateTimeBadge value={record.followUpDate} variant="text" dateOnly />
            </span>
          )}
          {record.followUpDate && followUpDone && <span className="badge bg-mint-100 text-brand-700"><Emoji name="check" decorative /> Follow-up done</span>}
          {record.followUpDate && followUpOverdue && <span className="badge bg-danger-50 text-danger-700">Overdue follow-up</span>}
          {record.followUpDate &&
            !followUpDone &&
            !followUpOverdue &&
            record.daysUntilFollowUp !== null &&
            record.daysUntilFollowUp !== undefined && (
              <span className="text-slate-600">{followUpLabel(record.daysUntilFollowUp)}</span>
            )}
          {record.followUpDate && !preview && (
            <button
              type="button"
              onClick={toggleFollowUpDone}
              disabled={toggling || deleting}
              aria-pressed={followUpDone}
              className={`btn-outline ${followUpDone ? '' : '!border-brand-200 !text-brand-700 hover:!bg-mint-100'}`}
            >
              {toggling ? 'Saving...' : followUpDone ? 'Undo' : 'Mark follow-up done'}
            </button>
          )}
          {record.attachmentUrl && (
            <a
              href={mediaUrl(record.attachmentUrl)}
              target="_blank"
              rel="noreferrer"
              className="text-btn ml-auto"
            >
              {isPdfUrl(record.attachmentUrl) ? <><Emoji name="page" decorative /> View PDF</> : <><Emoji name="picture" decorative /> View attachment</>}
            </a>
          )}
        </div>
      )}

      {error && <p className="mt-3 rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>}
    </article>
  );
}
