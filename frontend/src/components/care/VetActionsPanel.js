'use client';

import { useState } from 'react';
import { api } from '@/lib/api';
import { formatDate, todayIso } from '@/lib/careFormat';
import { FieldError } from '@/components/care/CareUi';

/** Accept / Decline / Complete / meeting link, for the consultation's vet. onChanged gets the updated consultation. */
export default function VetActionsPanel({ consultation, onChanged }) {
  const c = consultation;
  const [mode, setMode] = useState(null); // 'decline' | 'complete'
  const [vetNote, setVetNote] = useState('');
  const [complete, setComplete] = useState({ advice: '', followUpDate: '', meetingLink: '' });
  const [meetingLink, setMeetingLink] = useState(c.meetingLink || '');
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  async function run(path, body) {
    setBusy(true);
    setError('');
    setFieldErrors({});
    try {
      const updated = await api(`/api/consultations/${c.id}/${path}`, { method: 'PATCH', body });
      setMode(null);
      onChanged(updated);
    } catch (e) {
      setError(e.message);
      setFieldErrors(e.fieldErrors || {});
    } finally {
      setBusy(false);
    }
  }

  function submitComplete(e) {
    e.preventDefault();
    const advice = complete.advice.trim();
    const errors = {};
    if (advice.length < 10) errors.advice = 'Write your advice in at least 10 characters';
    if (complete.meetingLink && !complete.meetingLink.trim().toLowerCase().startsWith('https://')) {
      errors.meetingLink = 'Meeting link must start with https://';
    }
    if (Object.keys(errors).length) {
      setFieldErrors(errors);
      return;
    }
    run('complete', {
      advice,
      followUpDate: complete.followUpDate || null,
      meetingLink: complete.meetingLink.trim() || null,
    });
  }

  function submitLink(e) {
    e.preventDefault();
    const link = meetingLink.trim();
    if (link && !link.toLowerCase().startsWith('https://')) {
      setFieldErrors({ meetingLink: 'Meeting link must start with https://' });
      return;
    }
    run('meeting-link', { meetingLink: link || null });
  }

  if (c.status !== 'REQUESTED' && c.status !== 'ACCEPTED') return null;

  return (
    <section className="card space-y-4 border-l-4 border-brand-600 p-5">
      <h2 className="font-bold text-slate-900">Vet actions</h2>

      {c.status === 'REQUESTED' && mode !== 'decline' && (
        <div className="flex flex-wrap gap-2">
          <button type="button" className="btn-primary" disabled={busy} onClick={() => run('accept')}>
            Accept
          </button>
          <button type="button" className="btn-outline" disabled={busy} onClick={() => setMode('decline')}>
            Decline...
          </button>
        </div>
      )}

      {c.status === 'REQUESTED' && mode === 'decline' && (
        <form
          onSubmit={(e) => {
            e.preventDefault();
            run('decline', { vetNote: vetNote.trim() || null });
          }}
          className="space-y-2"
        >
          <label className="label" htmlFor="v-note">
            Reason (shown to the owner)
          </label>
          <textarea
            id="v-note"
            className="input min-h-[5rem]"
            maxLength={300}
            value={vetNote}
            onChange={(e) => setVetNote(e.target.value)}
            placeholder="e.g. This needs an in-person visit. Please see a local clinic."
          />
          <FieldError errors={fieldErrors} name="vetNote" />
          <div className="flex gap-2">
            <button type="submit" className="btn-primary !bg-red-600 hover:!bg-red-700" disabled={busy}>
              Decline consultation
            </button>
            <button type="button" className="btn-outline" onClick={() => setMode(null)}>
              Back
            </button>
          </div>
        </form>
      )}

      {c.status === 'ACCEPTED' && (
        <>
          <form onSubmit={submitLink} className="space-y-1">
            <label className="label" htmlFor="v-link">
              Video call link (optional)
            </label>
            <div className="flex gap-2">
              <input
                id="v-link"
                className="input"
                value={meetingLink}
                maxLength={500}
                onChange={(e) => setMeetingLink(e.target.value)}
                placeholder="https://meet.google.com/..."
              />
              <button type="submit" className="btn-outline" disabled={busy}>
                Save
              </button>
            </div>
            {mode !== 'complete' && <FieldError errors={fieldErrors} name="meetingLink" />}
          </form>

          {mode !== 'complete' ? (
            <button type="button" className="btn-primary" onClick={() => setMode('complete')}>
              Complete with written advice...
            </button>
          ) : (
            <form onSubmit={submitComplete} className="space-y-3">
              <div>
                <label className="label" htmlFor="v-advice">
                  Advice and prescription notes
                </label>
                <textarea
                  id="v-advice"
                  className="input min-h-[9rem]"
                  maxLength={4000}
                  value={complete.advice}
                  onChange={(e) => setComplete((f) => ({ ...f, advice: e.target.value }))}
                  placeholder="Diagnosis impression, care steps, medication and dosage, warning signs..."
                />
                <div className="flex justify-between">
                  <FieldError errors={fieldErrors} name="advice" />
                  <span className="ml-auto mt-1 text-[11px] text-slate-400">{complete.advice.length}/4000</span>
                </div>
              </div>
              <div className="grid gap-3 sm:grid-cols-2">
                <div>
                  <label className="label" htmlFor="v-follow">
                    Follow-up date (optional)
                  </label>
                  <input
                    id="v-follow"
                    type="date"
                    className="input"
                    min={todayIso()}
                    value={complete.followUpDate}
                    onChange={(e) => setComplete((f) => ({ ...f, followUpDate: e.target.value }))}
                  />
                  <FieldError errors={fieldErrors} name="followUpDate" />
                </div>
                <div>
                  <label className="label" htmlFor="v-link2">
                    Meeting link (optional)
                  </label>
                  <input
                    id="v-link2"
                    className="input"
                    maxLength={500}
                    value={complete.meetingLink}
                    onChange={(e) => setComplete((f) => ({ ...f, meetingLink: e.target.value }))}
                    placeholder={c.meetingLink || 'https://...'}
                  />
                  <FieldError errors={fieldErrors} name="meetingLink" />
                </div>
              </div>
              <div className="flex gap-2">
                <button type="submit" className="btn-primary" disabled={busy}>
                  {busy ? 'Saving...' : 'Complete consultation'}
                </button>
                <button type="button" className="btn-outline" onClick={() => setMode(null)}>
                  Back
                </button>
              </div>
            </form>
          )}
        </>
      )}

      {error && !Object.keys(fieldErrors).length && (
        <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>
      )}
    </section>
  );
}

/** Read-only health file of the consultation's pet, loaded on demand (vet only, ACCEPTED or COMPLETED). */
export function PetHealthFile({ consultationId }) {
  const [file, setFile] = useState(null);
  const [open, setOpen] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  async function toggle() {
    if (open) {
      setOpen(false);
      return;
    }
    setOpen(true);
    if (file) return;
    setLoading(true);
    setError('');
    try {
      setFile(await api(`/api/consultations/${consultationId}/pet`));
    } catch (e) {
      setError(e.message);
    } finally {
      setLoading(false);
    }
  }

  return (
    <section className="card p-5">
      <button type="button" onClick={toggle} className="flex w-full items-center justify-between text-left" aria-expanded={open}>
        <span className="font-bold text-slate-900">📋 View pet health file</span>
        <span className="text-sm text-slate-400">{open ? 'Hide' : 'Show'}</span>
      </button>
      {open && (
        <div className="mt-4 space-y-4 text-sm">
          {loading && <p className="text-slate-400">Loading health file...</p>}
          {error && <p className="rounded-lg bg-red-50 px-3 py-2 text-red-700">{error}</p>}
          {file && (
            <>
              <div className="rounded-lg bg-slate-50 p-3">
                <p className="font-semibold text-slate-800">
                  {file.pet.name} · {file.pet.species}
                  {file.pet.breed ? ` · ${file.pet.breed}` : ''} · {file.pet.ageYears} yr
                </p>
                {file.careNotes && <p className="mt-1 whitespace-pre-line text-slate-600">{file.careNotes}</p>}
              </div>
              <div>
                <h3 className="text-xs font-bold uppercase tracking-wide text-slate-500">Health records</h3>
                {file.healthRecords.length === 0 ? (
                  <p className="mt-1 text-slate-400">No health records.</p>
                ) : (
                  <ul className="mt-2 space-y-2">
                    {file.healthRecords.map((r) => (
                      <li key={r.id} className="rounded-lg border border-slate-100 p-3">
                        <div className="flex flex-wrap items-center justify-between gap-2">
                          <span className="font-semibold text-slate-800">{r.title}</span>
                          <span className="text-xs text-slate-400">
                            {r.type?.replace('_', ' ').toLowerCase()} · {formatDate(r.recordDate)}
                          </span>
                        </div>
                        {r.severity && <p className="text-xs text-red-600">Severity: {r.severity.toLowerCase()}</p>}
                        {r.diagnosis && <p className="text-slate-600">Diagnosis: {r.diagnosis}</p>}
                        {r.treatment && <p className="text-slate-600">Treatment: {r.treatment}</p>}
                        {r.medication && <p className="text-slate-600">Medication: {r.medication}</p>}
                        {r.details && <p className="mt-1 whitespace-pre-line text-slate-500">{r.details}</p>}
                      </li>
                    ))}
                  </ul>
                )}
              </div>
              <div>
                <h3 className="text-xs font-bold uppercase tracking-wide text-slate-500">Vaccinations</h3>
                {file.vaccinations.length === 0 ? (
                  <p className="mt-1 text-slate-400">No vaccinations recorded.</p>
                ) : (
                  <ul className="mt-2 divide-y divide-slate-100 rounded-lg border border-slate-100">
                    {file.vaccinations.map((v) => (
                      <li key={v.id} className="flex flex-wrap justify-between gap-2 p-3">
                        <span className="font-semibold text-slate-800">{v.vaccineName}</span>
                        <span className="text-xs text-slate-500">
                          Given {formatDate(v.vaccinatedOn)}
                          {v.nextDueOn && ` · next due ${formatDate(v.nextDueOn)}`}
                        </span>
                      </li>
                    ))}
                  </ul>
                )}
              </div>
            </>
          )}
        </div>
      )}
    </section>
  );
}
