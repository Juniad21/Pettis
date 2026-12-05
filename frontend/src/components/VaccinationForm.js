'use client';

import { useEffect, useRef, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import {
  REMINDER_DAY_OPTIONS,
  VACCINE_SUGGESTIONS,
  addDaysIso,
  formatDate,
  todayIso,
} from '@/lib/vaccineFormat';
import Spinner from '@/components/Spinner';

/**
 * Shared create/edit form for a vaccination record (Figma 1.2).
 * `initial` is a record from the API when editing, undefined when creating.
 * `onDeleted` is only used on the edit page.
 */
export default function VaccinationForm({ initial, defaultPetId, onSaved, onDeleted }) {
  const { user } = useAuth();
  const [pets, setPets] = useState(null);
  const [form, setForm] = useState({
    petId: initial?.petId ? String(initial.petId) : defaultPetId ? String(defaultPetId) : '',
    vaccineName: initial?.vaccineName || '',
    vaccinatedOn: initial?.vaccinatedOn || '',
    nextDueOn: initial?.nextDueOn || '',
    notes: initial?.notes || '',
    certificateUrl: initial?.certificateUrl || '',
    reminderEnabled: initial?.reminderEnabled ?? true,
    reminderDaysBefore: initial?.reminderDaysBefore ?? 7,
  });
  const [uploading, setUploading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [testing, setTesting] = useState(false);
  const [testResult, setTestResult] = useState(null);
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

  const set = (key) => (e) => setForm((f) => ({ ...f, [key]: e.target.value }));

  async function uploadFile(file) {
    if (!file) return;
    if (!file.type.startsWith('image/')) {
      setError('Please choose an image of the certificate (JPG, PNG, WEBP or GIF).');
      return;
    }
    if (file.size > 5 * 1024 * 1024) {
      setError('Image is too large. Maximum size is 5 MB.');
      return;
    }
    setError('');
    setUploading(true);
    try {
      const data = new FormData();
      data.append('file', file);
      const res = await api('/api/vaccinations/certificate', { method: 'POST', body: data });
      setForm((f) => ({ ...f, certificateUrl: res.url }));
    } catch (e) {
      setError(e.message);
    } finally {
      setUploading(false);
      if (fileInput.current) fileInput.current.value = '';
    }
  }

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');
    setFieldErrors({});
    if (form.reminderEnabled && !form.nextDueOn) {
      setFieldErrors({ nextDueOn: 'Set a next due date to get an email reminder, or turn the reminder off.' });
      return;
    }
    setSaving(true);
    try {
      const body = {
        petId: form.petId ? Number(form.petId) : null,
        vaccineName: form.vaccineName,
        vaccinatedOn: form.vaccinatedOn || null,
        nextDueOn: form.nextDueOn || null,
        notes: form.notes,
        certificateUrl: form.certificateUrl,
        reminderEnabled: form.reminderEnabled,
        reminderDaysBefore: Number(form.reminderDaysBefore),
      };
      const saved = initial
        ? await api(`/api/vaccinations/${initial.id}`, { method: 'PUT', body })
        : await api('/api/vaccinations', { method: 'POST', body });
      onSaved(saved);
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
      setSaving(false);
    }
  }

  async function handleDelete() {
    if (!window.confirm(`Delete the ${initial.vaccineName} record for ${initial.petName}? This cannot be undone.`)) return;
    setDeleting(true);
    setError('');
    try {
      await api(`/api/vaccinations/${initial.id}`, { method: 'DELETE' });
      onDeleted?.();
    } catch (e) {
      setError(e.message);
      setDeleting(false);
    }
  }

  async function sendTest() {
    setTesting(true);
    setTestResult(null);
    try {
      setTestResult(await api(`/api/vaccinations/${initial.id}/send-reminder`, { method: 'POST' }));
    } catch (e) {
      setTestResult({ sent: false, message: e.message });
    } finally {
      setTesting(false);
    }
  }

  const fieldError = (key) =>
    fieldErrors[key] ? <p className="mt-1 text-[11px] text-red-600">{fieldErrors[key]}</p> : null;

  if (pets === null) return <Spinner />;

  const today = todayIso();
  const showDaysBefore = form.reminderEnabled && form.nextDueOn;
  const sendOn = showDaysBefore ? addDaysIso(form.nextDueOn, -Number(form.reminderDaysBefore)) : '';
  const petName = pets.find((p) => String(p.id) === form.petId)?.name;

  if (pets.length === 0) {
    return (
      <div className="card flex flex-col items-center gap-3 p-10 text-center">
        <span className="text-5xl">🐕</span>
        <h3 className="text-lg font-bold text-slate-800">Add a pet first</h3>
        <p className="max-w-sm text-sm text-slate-500">Vaccination records belong to a pet. Create your pet, then come back.</p>
        <Link href="/pets/new" className="btn-primary">
          + Create Pet ID
        </Link>
      </div>
    );
  }

  return (
    <div className="grid gap-5 lg:grid-cols-[1fr_340px]">
      <form onSubmit={handleSubmit} className="card space-y-4 p-6">
        <div>
          <span className="badge bg-brand-50 text-brand-700">{initial ? 'Edit record' : 'New record'}</span>
          <h1 className="mt-2 text-2xl font-extrabold text-slate-900">
            {initial ? `Edit ${initial.vaccineName}` : 'Add Vaccine Record'}
          </h1>
          <p className="text-sm text-slate-500">Keep every dose in one place and get an email before the next one is due.</p>
        </div>

        <div className="grid gap-4 sm:grid-cols-2">
          <div>
            <label className="label" htmlFor="vx-pet">Pet *</label>
            <select id="vx-pet" className="input" value={form.petId} onChange={set('petId')} required>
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
            <label className="label" htmlFor="vx-name">Vaccine name *</label>
            <input
              id="vx-name"
              className="input"
              list="vx-suggestions"
              value={form.vaccineName}
              onChange={set('vaccineName')}
              placeholder="Rabies"
              maxLength={100}
              required
            />
            <datalist id="vx-suggestions">
              {VACCINE_SUGGESTIONS.map((v) => (
                <option key={v} value={v} />
              ))}
            </datalist>
            {fieldError('vaccineName')}
          </div>
          <div>
            <label className="label" htmlFor="vx-on">Vaccination date *</label>
            <input
              id="vx-on"
              type="date"
              className="input"
              value={form.vaccinatedOn}
              onChange={set('vaccinatedOn')}
              max={today}
              required
            />
            {fieldError('vaccinatedOn')}
          </div>
          <div>
            <label className="label" htmlFor="vx-due">Next due date</label>
            <input
              id="vx-due"
              type="date"
              className="input"
              value={form.nextDueOn}
              onChange={set('nextDueOn')}
              min={form.vaccinatedOn ? addDaysIso(form.vaccinatedOn, 1) : undefined}
            />
            {fieldError('nextDueOn')}
          </div>
        </div>

        <div>
          <label className="label" htmlFor="vx-notes">Notes (optional)</label>
          <textarea
            id="vx-notes"
            className="input min-h-[70px]"
            value={form.notes}
            onChange={set('notes')}
            placeholder="Batch number, clinic, vet name..."
            maxLength={500}
          />
          {fieldError('notes')}
        </div>

        <div>
          <label className="label">Certificate (optional)</label>
          {form.certificateUrl ? (
            <div className="flex items-center gap-3 rounded-xl border border-brand-100 bg-brand-50/40 p-3">
              <a href={form.certificateUrl} target="_blank" rel="noreferrer" className="shrink-0">
                {/* eslint-disable-next-line @next/next/no-img-element */}
                <img
                  src={form.certificateUrl}
                  alt="Vaccination certificate"
                  className="h-20 w-20 rounded-lg border border-slate-200 bg-white object-cover"
                />
              </a>
              <div className="min-w-0 flex-1">
                <p className="text-sm font-semibold text-slate-700">Certificate uploaded</p>
                <p className="text-[11px] text-slate-500">Click the image to open it full size.</p>
              </div>
              <div className="flex flex-col gap-1">
                <button type="button" onClick={() => fileInput.current?.click()} className="btn-outline !py-1.5 text-xs">
                  Replace
                </button>
                <button
                  type="button"
                  onClick={() => setForm((f) => ({ ...f, certificateUrl: '' }))}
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
              className="flex w-full flex-col items-center gap-1 rounded-xl border-2 border-dashed border-brand-200 bg-brand-50/40 px-4 py-5 text-center transition hover:bg-brand-50"
            >
              <span className="text-xl">📄</span>
              <span className="text-sm font-semibold text-slate-700">
                {uploading ? 'Uploading...' : 'Upload a photo of the certificate'}
              </span>
              <span className="text-[11px] text-slate-400">JPG, PNG, WEBP or GIF, up to 5 MB.</span>
            </button>
          )}
          <input
            ref={fileInput}
            type="file"
            accept="image/jpeg,image/png,image/webp,image/gif"
            className="hidden"
            onChange={(e) => uploadFile(e.target.files?.[0])}
          />
        </div>

        <div className="rounded-xl border border-brand-100 bg-brand-50/60 p-3">
          <label className="flex cursor-pointer items-center justify-between gap-4">
            <span className="flex items-center gap-3">
              <span className="flex h-9 w-9 items-center justify-center rounded-full bg-brand-700 text-white">🔔</span>
              <span>
                <span className="block text-sm font-bold text-slate-800">Email me before the due date</span>
                <span className="block text-[11px] text-slate-500">Sent to {user?.email} through our email API.</span>
              </span>
            </span>
            <input
              type="checkbox"
              className="peer sr-only"
              checked={form.reminderEnabled}
              onChange={(e) => setForm((f) => ({ ...f, reminderEnabled: e.target.checked }))}
            />
            <span className="relative h-6 w-11 shrink-0 rounded-full bg-slate-300 transition peer-checked:bg-brand-700 after:absolute after:left-0.5 after:top-0.5 after:h-5 after:w-5 after:rounded-full after:bg-white after:transition peer-checked:after:translate-x-5" />
          </label>

          {form.reminderEnabled && !form.nextDueOn && (
            <p className="mt-2 text-[11px] text-sun-600">Add a next due date above to schedule the reminder.</p>
          )}
          {showDaysBefore && (
            <div className="mt-3 flex flex-wrap items-center gap-2 text-sm">
              <label htmlFor="vx-days" className="text-xs font-semibold text-slate-600">
                Remind me
              </label>
              <select
                id="vx-days"
                className="input !w-auto !py-1.5"
                value={form.reminderDaysBefore}
                onChange={set('reminderDaysBefore')}
              >
                {REMINDER_DAY_OPTIONS.map((d) => (
                  <option key={d} value={d}>
                    {d} {d === 1 ? 'day' : 'days'}
                  </option>
                ))}
              </select>
              <span className="text-xs text-slate-600">before the due date</span>
              {fieldError('reminderDaysBefore')}
            </div>
          )}
        </div>

        {error && <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}

        <div className="flex items-center gap-3 pt-1">
          <button type="submit" disabled={saving || uploading || deleting} className="btn-primary">
            {saving ? 'Saving...' : initial ? 'Save changes' : 'Save record'}
          </button>
          <Link href="/vaccinations" className="btn-outline">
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

      {/* Reminder preview */}
      <aside className="card h-fit space-y-4 p-5">
        <div>
          <h2 className="text-base font-extrabold text-slate-900">Reminder Preview</h2>
          <p className="text-xs text-slate-500">What lands in your inbox.</p>
        </div>

        <div className="overflow-hidden rounded-2xl border border-brand-100">
          <div className="bg-brand-700 px-4 py-2 text-[11px] font-bold tracking-wide text-white">🐾 PETTIS • REMINDER</div>
          <div className="space-y-1 p-4 text-sm">
            <p className="font-bold text-slate-800">
              {form.vaccineName || 'Vaccine'} for {petName || 'your pet'}
            </p>
            <p className="text-xs text-slate-500">
              {form.nextDueOn ? `Due on ${formatDate(form.nextDueOn)}` : 'No due date yet'}
            </p>
          </div>
        </div>

        <p className="text-xs text-slate-600">
          {!form.reminderEnabled
            ? '🔕 Email reminder is off for this record.'
            : sendOn
              ? `📅 We will email you on ${formatDate(sendOn < today ? today : sendOn)}${sendOn < today ? ' (at the next daily check)' : ''}.`
              : '📅 Set a due date to schedule the email.'}
        </p>

        {initial && (
          <div className="border-t border-slate-100 pt-4">
            <button
              type="button"
              onClick={sendTest}
              disabled={testing}
              className="btn-primary w-full !py-2 text-xs"
            >
              {testing ? 'Sending...' : 'Send test reminder now'}
            </button>
            <p className="mt-1 text-[11px] text-slate-400">Uses the saved record. Does not affect the scheduled reminder.</p>
            {testResult && (
              <p className={`mt-2 text-xs font-medium ${testResult.sent ? 'text-brand-700' : 'text-red-600'}`}>
                {testResult.message}
              </p>
            )}
          </div>
        )}
      </aside>
    </div>
  );
}
