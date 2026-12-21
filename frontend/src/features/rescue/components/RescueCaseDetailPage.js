// One rescue case and its progress.
// Feature: Volunteers, Rescue and Foster.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams } from 'next/navigation';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import {
  CONDITIONS,
  RESCUE_SOURCE,
  RESCUE_STATUS,
  RESOLUTIONS,
  distanceLabel,
  resolutionLabel,
} from '@/features/rescue/utils/rescueFormat';
import { ErrorBanner, FieldError } from '@/components/ui/CareUi';
import { Chip, Modal, SuccessBanner, Timeline, VolunteersOnly } from '@/features/rescue/components/RescueUi';
import Spinner from '@/components/ui/Spinner';
import Button from '@/components/ui/Button';
import Field from '@/components/ui/Field';
import MapView from '@/components/ui/MapView';
import OptionCards from '@/components/ui/OptionCards';
import Emoji from '@/components/ui/Emoji';
import { confirmAction } from '@/components/ui/Modal';
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import SafeImage from '@/components/ui/SafeImage';

export default function VolunteerCaseDetailPage() {
  const { id } = useParams();
  const { isVolunteer } = useAuth();
  const [c, setCase] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [busy, setBusy] = useState(false);
  const [resolving, setResolving] = useState(false);
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    if (!isVolunteer) return undefined;
    let cancelled = false;
    setLoading(true);
    api(`/api/volunteer/cases/${id}`)
      .then((res) => {
        if (cancelled) return;
        setCase(res);
        setError('');
      })
      .catch((e) => !cancelled && setError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [id, isVolunteer, reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  async function act(path, message, confirmText) {
    if (confirmText && !(await confirmAction(confirmText))) return;
    setBusy(true);
    setError('');
    setNotice('');
    try {
      setCase(await api(path, { method: 'POST' }));
      setNotice(message);
    } catch (e) {
      setError(e.message);
      if (e.status === 409) reload();
    } finally {
      setBusy(false);
    }
  }

  if (!isVolunteer) return <VolunteersOnly />;
  if (loading && !c) return <Spinner />;
  if (!c) {
    return (
      <div className="space-y-3">
        <ErrorBanner message={error || 'Case not found'} onRetry={reload} />
        <Link href="/volunteer/cases" className="back-link">
          ← Back to cases
        </Link>
      </div>
    );
  }

  const active = c.status === 'CLAIMED' || c.status === 'IN_PROGRESS';

  return (
    <div className="space-y-6">
      <Link href="/volunteer/cases" className="back-link">
        ← Back to cases
      </Link>

      <div className="card space-y-4 p-5">
        <div className="flex flex-wrap items-center gap-2">
          <Chip meta={CONDITIONS} value={c.condition} />
          <Chip meta={RESCUE_STATUS} value={c.status} />
          <span className="badge bg-slate-100 text-slate-600">
            <Emoji name={RESCUE_SOURCE[c.source]?.icon} decorative /> {RESCUE_SOURCE[c.source]?.label}
          </span>
          {c.resolution && <span className="badge bg-info-50 text-info-700">{resolutionLabel(c.resolution)}</span>}
        </div>
        <h1 className="text-2xl font-extrabold text-brand-900">
          {c.petName ? `${c.petName} (${c.species})` : `${c.species} needs help`}
        </h1>
        {c.photoUrl && (
          <SafeImage src={c.photoUrl} alt="Reported animal" className="h-72 w-full rounded-2xl sm:h-80" fallbackEmoji="paw" />
        )}
        <p className="whitespace-pre-line text-slate-700">{c.description}</p>
        <p className="text-sm text-slate-600">
          <Emoji name="pin" decorative /> {c.address}
          {distanceLabel(c.distanceKm) ? ` · ${distanceLabel(c.distanceKm)}` : ''}
        </p>
        <MapView lat={c.latitude} lng={c.longitude} address={c.address} label="Where the animal is" />
        <p className="text-xs text-slate-600">
          Reported by {c.reporterFirstName} · <DateTimeBadge value={c.createdAt} variant="text" />
          {c.claimedByName ? ` · claimed by ${c.claimedByMe ? 'you' : c.claimedByName}` : ''}
        </p>

        <SuccessBanner message={notice} />
        <ErrorBanner message={error} />

        <div className="flex flex-wrap gap-2">
          {c.status === 'OPEN' && (
            <Button variant="accent" icon="raised-hand" loading={busy} onClick={() => act(`/api/volunteer/cases/${c.id}/claim`, 'You claimed this case. The reporter has been told.')}>
              I will help this animal
            </Button>
          )}
          {c.claimedByMe && active && (
            <>
              <Button icon="check" onClick={() => setResolving(true)}>
                Mark as finished
              </Button>
              <button
                type="button"
                className="btn-outline"
                disabled={busy}
                onClick={() => act(`/api/volunteer/cases/${c.id}/release`, 'Case released. It is open for other volunteers again.', 'Release this case so another volunteer can take it?')}
              >
                Release case
              </button>
            </>
          )}
        </div>
      </div>

      {c.claimedByMe && active && (
        <UpdateForm
          caseId={c.id}
          status={c.status}
          onPosted={(updated) => {
            setCase(updated);
            setNotice('Update posted. Everyone following this case has been notified.');
          }}
        />
      )}

      <section className="card space-y-3 p-5">
        <h2 className="text-lg font-bold text-brand-900">Timeline</h2>
        <Timeline updates={c.updates} />
      </section>

      {resolving && (
        <ResolveDialog
          caseId={c.id}
          onClose={() => setResolving(false)}
          onResolved={(updated) => {
            setResolving(false);
            setCase(updated);
            setNotice('Case resolved. Thank you for helping!');
          }}
        />
      )}
    </div>
  );
}

function UpdateForm({ caseId, status, onPosted }) {
  const [text, setText] = useState('');
  const [statusAfter, setStatusAfter] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  async function submit(e) {
    e.preventDefault();
    setSaving(true);
    setError('');
    setFieldErrors({});
    try {
      const updated = await api(`/api/volunteer/cases/${caseId}/updates`, {
        method: 'POST',
        body: { text, statusAfter: statusAfter || null },
      });
      setText('');
      setStatusAfter('');
      onPosted(updated);
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
    } finally {
      setSaving(false);
    }
  }

  return (
    <form onSubmit={submit} className="card space-y-3 p-5">
      <h2 className="text-lg font-bold text-brand-900">Post an update</h2>
      <div>
        <textarea aria-label="Your update" className="input" rows={3} value={text} onChange={(e) => setText(e.target.value)} maxLength={400} placeholder="Reached the spot, the dog is calm and drinking water..." required />
        <FieldError errors={fieldErrors} name="text" />
      </div>
      {status === 'CLAIMED' && (
        <label className="flex items-center gap-2 text-sm text-slate-700">
          <input type="checkbox" checked={statusAfter === 'IN_PROGRESS'} onChange={(e) => setStatusAfter(e.target.checked ? 'IN_PROGRESS' : '')} className="accent-brand-700" />
          Mark the case as in progress
        </label>
      )}
      <FieldError errors={fieldErrors} name="statusAfter" />
      <ErrorBanner message={error} />
      <div className="flex justify-end">
        <button type="submit" className="btn-primary" disabled={saving}>
          {saving ? 'Posting...' : 'Post update'}
        </button>
      </div>
    </form>
  );
}

function ResolveDialog({ caseId, onClose, onResolved }) {
  const [resolution, setResolution] = useState('VET_TREATED');
  const [text, setText] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  async function submit(e) {
    e.preventDefault();
    setSaving(true);
    setError('');
    setFieldErrors({});
    try {
      onResolved(
        await api(`/api/volunteer/cases/${caseId}/updates`, {
          method: 'POST',
          body: { text, statusAfter: 'RESOLVED', resolution },
        })
      );
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
      setSaving(false);
    }
  }

  return (
    <Modal title="Mark case resolved" onClose={onClose}>
      <form onSubmit={submit} className="space-y-3">
        <OptionCards legend="How did it end?" options={RESOLUTIONS} value={resolution} onChange={setResolution} columns={2} compact error={fieldErrors.resolution} />
        <Field label="Closing note" required error={fieldErrors.text}>
          <textarea className="input" rows={3} value={text} onChange={(e) => setText(e.target.value)} maxLength={400} placeholder="Treated at the clinic and handed back to the owner." />
        </Field>
        <ErrorBanner message={error} />
        <div className="flex justify-end gap-2">
          <button type="button" className="btn-outline" onClick={onClose}>
            Cancel
          </button>
          <button type="submit" className="btn-primary" disabled={saving}>
            {saving ? 'Saving...' : 'Resolve case'}
          </button>
        </div>
      </form>
    </Modal>
  );
}
