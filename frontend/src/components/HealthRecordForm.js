'use client';

import { useEffect, useRef, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import {
  ATTACHMENT_ACCEPT,
  LIMITS,
  RECORD_TYPES,
  SEVERITIES,
  SEVERITY_META,
  TITLE_HINTS,
  TYPE_FIELDS,
  TYPE_META,
  attachmentProblem,
  daysFromToday,
  isPdfUrl,
  todayIso,
  validateHealthForm,
} from '@/lib/healthFormat';
import HealthRecordCard from '@/components/HealthRecordCard';
import Spinner from '@/components/Spinner';

const TIPS = {
  MEDICAL_HISTORY: 'Long-term conditions, surgeries and past illnesses. Add the diagnosis and who made it.',
  ALLERGY: 'Foods, medicines or things that cause a reaction. Severe allergies show in red on the summary.',
  TREATMENT: 'Medicines and treatment courses. Add a follow-up date to see it on the summary.',
  VET_VISIT: 'Check-ups and appointments: who you saw, what they found and when to go back.',
};

/**
 * Shared create/edit form for a health record.
 * `initial` is a record from the API when editing, undefined when creating.
 * `onDeleted` is only used on the edit page.
 */
export default function HealthRecordForm({ initial, defaultPetId, defaultType, onSaved, onDeleted }) {
  const [pets, setPets] = useState(null);
  const [form, setForm] = useState({
    petId: initial?.petId ? String(initial.petId) : defaultPetId ? String(defaultPetId) : '',
    type: initial?.type || (RECORD_TYPES.includes(defaultType) ? defaultType : 'VET_VISIT'),
    title: initial?.title || '',
    recordDate: initial?.recordDate || (initial ? '' : todayIso()),
    details: initial?.details || '',
    severity: initial?.severity || '',
    vetName: initial?.vetName || '',
    clinicName: initial?.clinicName || '',
    diagnosis: initial?.diagnosis || '',
    treatment: initial?.treatment || '',
    medication: initial?.medication || '',
    followUpDate: initial?.followUpDate || '',
    attachmentUrl: initial?.attachmentUrl || '',
  });
  const [uploading, setUploading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const fileInput = useRef(null);

  useEffect(() => {
    api('/api/pets')
      .then((list) => {
        setPets(list);
        // Preselect the only pet so a one-pet owner doesn't have to pick
        setForm((f) => (!f.petId && list.length === 1 ? { ...f, petId: String(list[0].id) } : f));
      })
      .catch((e) => {
        setPets([]);
        setError(e.message);
      });
  }, []);

  const set = (key) => (e) => {
    const value = e.target.value;
    setForm((f) => ({ ...f, [key]: value }));
    // Clear a field's error as soon as it is edited
    setFieldErrors((errs) => (errs[key] ? { ...errs, [key]: undefined } : errs));
  };

  /** A field shows when its type uses it, or when it already has a value (so nothing is hidden and lost). */
  const show = (key) => TYPE_FIELDS[form.type]?.includes(key) || Boolean(form[key]);

  async function uploadFile(file) {
    if (!file) return;
    const problem = attachmentProblem(file);
    if (problem) {
      setFieldErrors((errs) => ({ ...errs, attachmentUrl: problem }));
      if (fileInput.current) fileInput.current.value = '';
      return;
    }
    setFieldErrors((errs) => ({ ...errs, attachmentUrl: undefined }));
    setUploading(true);
    try {
      const data = new FormData();
      data.append('file', file);
      const res = await api('/api/health-records/attachment', { method: 'POST', body: data });
      setForm((f) => ({ ...f, attachmentUrl: res.url }));
    } catch (e) {
      setFieldErrors((errs) => ({ ...errs, attachmentUrl: e.message }));
    } finally {
      setUploading(false);
      if (fileInput.current) fileInput.current.value = '';
    }
  }

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');
    const problems = validateHealthForm(form);
    if (Object.keys(problems).length > 0) {
      setFieldErrors(problems);
      setError('Please fix the highlighted fields.');
      return;
    }
    setFieldErrors({});
    setSaving(true);
    try {
      const body = {
        petId: Number(form.petId),
        type: form.type,
        title: form.title,
        recordDate: form.recordDate || null,
        details: form.details,
        severity: form.severity || null,
        vetName: form.vetName,
        clinicName: form.clinicName,
        diagnosis: form.diagnosis,
        treatment: form.treatment,
        medication: form.medication,
        followUpDate: form.followUpDate || null,
        attachmentUrl: form.attachmentUrl,
      };
      const saved = initial
        ? await api(`/api/health-records/${initial.id}`, { method: 'PUT', body })
        : await api('/api/health-records', { method: 'POST', body });
      onSaved(saved);
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
      setSaving(false);
    }
  }

  async function handleDelete() {
    if (!window.confirm(`Delete "${initial.title}" from ${initial.petName}'s health records? This cannot be undone.`)) {
      return;
    }
    setDeleting(true);
    setError('');
    try {
      await api(`/api/health-records/${initial.id}`, { method: 'DELETE' });
      onDeleted?.();
    } catch (e) {
      setError(e.message);
      setDeleting(false);
    }
  }

  const errId = (key) => `hr-${key}-error`;
  const fieldError = (key) =>
    fieldErrors[key] ? (
      <p id={errId(key)} className="mt-1 text-[11px] text-red-600">
        {fieldErrors[key]}
      </p>
    ) : null;
  /** aria wiring so screen readers announce the error with its input. */
  const invalid = (key) =>
    fieldErrors[key] ? { 'aria-invalid': true, 'aria-describedby': errId(key) } : {};

  if (pets === null) return <Spinner />;

  if (pets.length === 0) {
    return (
      <div className="card flex flex-col items-center gap-3 p-10 text-center">
        <span className="text-5xl">🐕</span>
        <h3 className="text-lg font-bold text-slate-800">Add a pet first</h3>
        <p className="max-w-sm text-sm text-slate-500">
          {error || 'Health records belong to a pet. Create your pet, then come back.'}
        </p>
        <Link href="/pets/new" className="btn-primary">
          + Create Pet ID
        </Link>
      </div>
    );
  }

  const today = todayIso();
  const pet = pets.find((p) => String(p.id) === form.petId);
  const preview = {
    ...form,
    id: initial?.id ?? 0,
    title: form.title.trim() || TITLE_HINTS[form.type],
    severity: form.severity || null,
    petName: pet?.name || 'Your pet',
    petPhotoUrl: pet?.photoUrl,
    daysUntilFollowUp: form.followUpDate ? daysFromToday(form.followUpDate) : null,
    // Same rule as the backend: changing the follow-up date makes it a new, not-done follow-up
    followUpDone: Boolean(initial?.followUpDone) && form.followUpDate === initial?.followUpDate,
  };

  return (
    <div className="grid gap-5 lg:grid-cols-[1fr_340px]">
      <form onSubmit={handleSubmit} noValidate className="card min-w-0 space-y-4 p-4 sm:p-6">
        <div>
          <span className="badge bg-brand-50 text-brand-700">{initial ? 'Edit record' : 'New record'}</span>
          <h1 className="mt-2 text-2xl font-extrabold text-slate-900">
            {initial ? `Edit ${initial.title}` : 'Add Health Record'}
          </h1>
          <p className="text-sm text-slate-500">Medical history, allergies, treatments and vet visits in one place.</p>
        </div>

        <fieldset>
          <legend className="label">Record type *</legend>
          <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
            {RECORD_TYPES.map((t) => (
              <label
                key={t}
                className={`flex cursor-pointer items-center gap-2 rounded-xl border px-3 py-2 text-sm font-semibold transition focus-within:ring-2 focus-within:ring-brand-500/30 ${
                  form.type === t
                    ? 'border-brand-500 bg-brand-50 text-brand-800'
                    : 'border-slate-200 bg-white text-slate-600 hover:bg-slate-50'
                }`}
              >
                <input
                  type="radio"
                  name="hr-type"
                  value={t}
                  checked={form.type === t}
                  onChange={set('type')}
                  className="sr-only"
                />
                <span aria-hidden>{TYPE_META[t].icon}</span>
                {TYPE_META[t].label}
              </label>
            ))}
          </div>
          {fieldError('type')}
        </fieldset>

        <div className="grid gap-4 sm:grid-cols-2">
          <div>
            <label className="label" htmlFor="hr-pet">
              Pet *
            </label>
            <select id="hr-pet" className="input" value={form.petId} onChange={set('petId')} required {...invalid('petId')}>
              <option value="" disabled>
                Choose a pet
              </option>
              {pets.map((p) => (
                <option key={p.id} value={String(p.id)}>
                  {p.name} ({p.species})
                </option>
              ))}
            </select>
            {fieldError('petId')}
          </div>
          <div>
            <label className="label" htmlFor="hr-date">
              {form.type === 'VET_VISIT' ? 'Visit date *' : form.type === 'ALLERGY' ? 'Date noticed *' : 'Date *'}
            </label>
            <input
              id="hr-date"
              type="date"
              className="input"
              value={form.recordDate}
              onChange={set('recordDate')}
              max={today}
              required
              {...invalid('recordDate')}
            />
            {fieldError('recordDate')}
          </div>
          <div className="sm:col-span-2">
            <label className="label" htmlFor="hr-title">
              Title *
            </label>
            <input
              id="hr-title"
              className="input"
              value={form.title}
              onChange={set('title')}
              placeholder={TITLE_HINTS[form.type]}
              maxLength={LIMITS.title}
              required
              {...invalid('title')}
            />
            {fieldError('title')}
          </div>
        </div>

        {show('severity') && (
          <fieldset>
            <legend className="label">Severity {form.type === 'ALLERGY' ? '*' : '(optional)'}</legend>
            <div className="flex flex-wrap gap-2">
              {SEVERITIES.map((s) => (
                <label
                  key={s}
                  className={`cursor-pointer rounded-full px-3 py-1.5 text-xs font-bold transition focus-within:ring-2 focus-within:ring-red-400/40 ${
                    form.severity === s ? SEVERITY_META[s].chip : 'bg-white text-slate-600 ring-1 ring-slate-200 hover:bg-slate-50'
                  }`}
                >
                  <input
                    type="radio"
                    name="hr-severity"
                    value={s}
                    checked={form.severity === s}
                    onChange={set('severity')}
                    className="sr-only"
                  />
                  {SEVERITY_META[s].label}
                </label>
              ))}
              {form.type !== 'ALLERGY' && form.severity && (
                <button
                  type="button"
                  onClick={() => setForm((f) => ({ ...f, severity: '' }))}
                  className="text-xs font-semibold text-slate-500 hover:underline"
                >
                  Clear
                </button>
              )}
            </div>
            {fieldError('severity')}
          </fieldset>
        )}

        {(show('vetName') || show('clinicName')) && (
          <div className="grid gap-4 sm:grid-cols-2">
            {show('vetName') && (
              <div>
                <label className="label" htmlFor="hr-vet">
                  Vet name
                </label>
                <input
                  id="hr-vet"
                  className="input"
                  value={form.vetName}
                  onChange={set('vetName')}
                  placeholder="Dr. Farhana Akter"
                  maxLength={LIMITS.vetName}
                  {...invalid('vetName')}
                />
                {fieldError('vetName')}
              </div>
            )}
            {show('clinicName') && (
              <div>
                <label className="label" htmlFor="hr-clinic">
                  Clinic
                </label>
                <input
                  id="hr-clinic"
                  className="input"
                  value={form.clinicName}
                  onChange={set('clinicName')}
                  placeholder="Dhaka Pet Care Clinic"
                  maxLength={LIMITS.clinicName}
                  {...invalid('clinicName')}
                />
                {fieldError('clinicName')}
              </div>
            )}
          </div>
        )}

        {show('diagnosis') && (
          <div>
            <label className="label" htmlFor="hr-diagnosis">
              Diagnosis
            </label>
            <input
              id="hr-diagnosis"
              className="input"
              value={form.diagnosis}
              onChange={set('diagnosis')}
              placeholder="Mild conjunctivitis"
              maxLength={LIMITS.diagnosis}
              {...invalid('diagnosis')}
            />
            {fieldError('diagnosis')}
          </div>
        )}

        {(show('treatment') || show('medication')) && (
          <div className="grid gap-4 sm:grid-cols-2">
            {show('treatment') && (
              <div>
                <label className="label" htmlFor="hr-treatment">
                  Treatment
                </label>
                <input
                  id="hr-treatment"
                  className="input"
                  value={form.treatment}
                  onChange={set('treatment')}
                  placeholder="Ear cleaning, then drops at home"
                  maxLength={LIMITS.treatment}
                  {...invalid('treatment')}
                />
                {fieldError('treatment')}
              </div>
            )}
            {show('medication') && (
              <div>
                <label className="label" htmlFor="hr-medication">
                  Medication &amp; dose
                </label>
                <input
                  id="hr-medication"
                  className="input"
                  value={form.medication}
                  onChange={set('medication')}
                  placeholder="Otomax, 5 drops twice a day for 10 days"
                  maxLength={LIMITS.medication}
                  {...invalid('medication')}
                />
                {fieldError('medication')}
              </div>
            )}
          </div>
        )}

        {show('followUpDate') && (
          <div className="sm:w-1/2 sm:pr-2">
            <label className="label" htmlFor="hr-followup">
              Follow-up date
            </label>
            <input
              id="hr-followup"
              type="date"
              className="input"
              value={form.followUpDate}
              onChange={set('followUpDate')}
              min={form.recordDate || undefined}
              {...invalid('followUpDate')}
            />
            {fieldError('followUpDate')}
          </div>
        )}

        <div>
          <label className="label" htmlFor="hr-details">
            {form.type === 'ALLERGY' ? 'Reaction & notes (optional)' : 'Details (optional)'}
          </label>
          <textarea
            id="hr-details"
            className="input min-h-[90px]"
            value={form.details}
            onChange={set('details')}
            placeholder={
              form.type === 'ALLERGY'
                ? 'What happens, what to avoid, what helps...'
                : 'Anything worth remembering: weight, symptoms, instructions...'
            }
            maxLength={LIMITS.details}
            {...invalid('details')}
          />
          {fieldError('details')}
        </div>

        <div>
          <label className="label" htmlFor="hr-file">
            Attachment (optional)
          </label>
          {form.attachmentUrl ? (
            <div className="flex flex-wrap items-center gap-3 rounded-xl border border-brand-100 bg-brand-50/40 p-3">
              <a href={form.attachmentUrl} target="_blank" rel="noreferrer" className="shrink-0">
                {isPdfUrl(form.attachmentUrl) ? (
                  <span className="flex h-20 w-20 flex-col items-center justify-center rounded-lg border border-slate-200 bg-white text-3xl">
                    📄<span className="text-[10px] font-bold text-slate-500">PDF</span>
                  </span>
                ) : (
                  // eslint-disable-next-line @next/next/no-img-element
                  <img
                    src={form.attachmentUrl}
                    alt="Health record attachment"
                    className="h-20 w-20 rounded-lg border border-slate-200 bg-white object-cover"
                  />
                )}
              </a>
              <div className="min-w-0 flex-1">
                <p className="text-sm font-semibold text-slate-700">
                  {uploading ? 'Uploading new file...' : isPdfUrl(form.attachmentUrl) ? 'PDF attached' : 'Image attached'}
                </p>
                <p className="text-[11px] text-slate-500">Click it to open. It stays unless you replace or remove it.</p>
              </div>
              <div className="flex gap-1 sm:flex-col">
                <button
                  type="button"
                  onClick={() => fileInput.current?.click()}
                  disabled={uploading}
                  className="btn-outline !py-1.5 text-xs"
                >
                  Replace
                </button>
                <button
                  type="button"
                  onClick={() => setForm((f) => ({ ...f, attachmentUrl: '' }))}
                  disabled={uploading}
                  className="btn-outline !py-1.5 text-xs !text-red-600 hover:!bg-red-50"
                >
                  Remove
                </button>
              </div>
            </div>
          ) : (
            <button
              type="button"
              onClick={() => fileInput.current?.click()}
              disabled={uploading}
              className="flex w-full flex-col items-center gap-1 rounded-xl border-2 border-dashed border-brand-200 bg-brand-50/40 px-4 py-5 text-center transition hover:bg-brand-50"
            >
              <span className="text-xl" aria-hidden>
                📎
              </span>
              <span className="text-sm font-semibold text-slate-700">
                {uploading ? 'Uploading...' : 'Upload a lab report, prescription or photo'}
              </span>
              <span className="text-[11px] text-slate-400">PDF, JPG or PNG, up to 5 MB.</span>
            </button>
          )}
          <input
            id="hr-file"
            ref={fileInput}
            type="file"
            accept={ATTACHMENT_ACCEPT}
            className="sr-only"
            tabIndex={-1}
            onChange={(e) => uploadFile(e.target.files?.[0])}
          />
          {fieldError('attachmentUrl')}
        </div>

        {error && <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}

        <div className="flex flex-wrap items-center gap-3 pt-1">
          <button type="submit" disabled={saving || uploading || deleting} className="btn-primary">
            {saving ? 'Saving...' : initial ? 'Save changes' : 'Save record'}
          </button>
          <Link href="/health-records" className="btn-outline">
            Cancel
          </Link>
          {initial && (
            <button
              type="button"
              onClick={handleDelete}
              disabled={deleting || saving}
              className="btn-outline ml-auto !text-red-600 hover:!bg-red-50"
            >
              {deleting ? 'Deleting...' : 'Delete'}
            </button>
          )}
        </div>
      </form>

      {/* Live preview of the timeline entry */}
      <aside className="card h-fit min-w-0 space-y-4 p-5">
        <div>
          <h2 className="text-base font-extrabold text-slate-900">Timeline Preview</h2>
          <p className="text-xs text-slate-500">How this entry will look in the health record.</p>
        </div>
        <HealthRecordCard record={preview} preview />
        <p className="rounded-xl bg-brand-50/60 p-3 text-xs text-slate-600">
          <span aria-hidden>{TYPE_META[form.type].icon} </span>
          {TIPS[form.type]}
        </p>
      </aside>
    </div>
  );
}
