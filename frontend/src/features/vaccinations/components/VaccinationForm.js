// Form to add or edit a vaccine.
// Feature: Vaccinations and reminders.
'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import {
  REMINDER_DAY_OPTIONS,
  VACCINE_SUGGESTIONS,
  addDaysIso,
  todayIso,
} from '@/features/vaccinations/utils/vaccineFormat';
import { mediaUrl, speciesEmoji } from '@/lib/media';
import Spinner from '@/components/ui/Spinner';
import Button from '@/components/ui/Button';
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import Emoji from '@/components/ui/Emoji';
import { confirmAction } from '@/components/ui/Modal';
import OptionCards from '@/components/ui/OptionCards';
import PhotoPicker from '@/components/ui/PhotoPicker';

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
    setFieldErrors((f) => ({ ...f, certificateUrl: undefined }));
    setUploading(true);
    try {
      const data = new FormData();
      data.append('file', file);
      const res = await api('/api/vaccinations/certificate', { method: 'POST', body: data });
      setForm((f) => ({ ...f, certificateUrl: res.url }));
    } catch (e) {
      setFieldErrors((f) => ({ ...f, certificateUrl: e.fieldErrors?.file || e.message }));
    } finally {
      setUploading(false);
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
    if (!(await confirmAction(`Delete the ${initial.vaccineName} record for ${initial.petName}? This cannot be undone.`))) return;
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
    fieldErrors[key] ? <p className="mt-1 text-sm text-danger-700">{fieldErrors[key]}</p> : null;

  if (pets === null) return <Spinner />;

  const today = todayIso();
  const showDaysBefore = form.reminderEnabled && form.nextDueOn;
  const sendOn = showDaysBefore ? addDaysIso(form.nextDueOn, -Number(form.reminderDaysBefore)) : '';
  const petName = pets.find((p) => String(p.id) === form.petId)?.name;

  if (pets.length === 0) {
    return (
      <div className="card flex flex-col items-center gap-3 p-10 text-center">
        <span className="text-5xl"><Emoji name="dog-full" decorative /></span>
        <h3 className="text-lg font-bold text-brand-900">Add a pet first</h3>
        <p className="max-w-sm text-sm text-slate-600">Vaccination records belong to a pet. Create your pet, then come back.</p>
        <Link href="/pets/new" className="btn-primary">
          <Emoji name="plus" size={20} decorative /> Create Pet ID
        </Link>
      </div>
    );
  }

  return (
    <div className="grid gap-5 lg:grid-cols-[1fr_340px]">
      <form onSubmit={handleSubmit} className="card space-y-4 p-6">
        <div>
          <span className="badge bg-mint-100 text-brand-700">{initial ? 'Edit record' : 'New record'}</span>
          <h1 className="mt-2 text-2xl font-extrabold text-brand-900">
            {initial ? `Edit ${initial.vaccineName}` : 'Add Vaccine Record'}
          </h1>
          <p className="text-sm text-slate-600">Keep every dose in one place and get an email before the next one is due.</p>
        </div>

        <OptionCards
          legend="Which pet?"
          options={pets.map((p) => ({ value: String(p.id), label: p.name, hint: p.species, icon: speciesEmoji(p.species) }))}
          value={form.petId}
          onChange={(petId) => setForm((f) => ({ ...f, petId }))}
          columns={3}
          required
          error={fieldErrors.petId}
        />

        <div className="grid gap-4 sm:grid-cols-2">
          <div className="sm:col-span-2">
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
            <p className="hint">Usually one year later. Your vet wrote it on the card.</p>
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
          <PhotoPicker
            label="Photo of the certificate (optional)"
            photoUrl={form.certificateUrl}
            onFile={uploadFile}
            onRemove={() => setForm((f) => ({ ...f, certificateUrl: '' }))}
            uploading={uploading}
            error={fieldErrors.certificateUrl}
            fallbackEmoji="page"
          />
          {form.certificateUrl && (
            <a href={mediaUrl(form.certificateUrl)} target="_blank" rel="noreferrer" className="text-btn mt-2">
              Open the certificate in full size
            </a>
          )}
        </div>

        <div className="rounded-xl border border-brand-100 bg-mint-100 p-3">
          <label className="flex cursor-pointer items-center justify-between gap-4">
            <span className="flex items-center gap-3">
              <span className="flex h-9 w-9 items-center justify-center rounded-full bg-brand-700 text-white"><Emoji name="bell" decorative /></span>
              <span>
                <span className="block text-sm font-bold text-slate-800">Email me before the due date</span>
                <span className="block text-sm text-slate-600">We send it to {user?.email}.</span>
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
            <p className="mt-2 text-sm text-sun-600">Add a next due date above to schedule the reminder.</p>
          )}
          {showDaysBefore && (
            <div className="mt-3">
              <OptionCards
                legend="How many days before?"
                options={REMINDER_DAY_OPTIONS.map((d) => ({ value: d, label: `${d} ${d === 1 ? 'day' : 'days'}` }))}
                value={Number(form.reminderDaysBefore)}
                onChange={(reminderDaysBefore) => setForm((f) => ({ ...f, reminderDaysBefore }))}
                columns={5}
                compact
                error={fieldErrors.reminderDaysBefore}
              />
            </div>
          )}
        </div>

        {error && <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>}

        <div className="flex flex-wrap items-center gap-3 pt-1">
          <Button type="submit" icon="syringe" loading={saving} disabled={uploading || deleting}>
            {initial ? 'Save changes' : 'Save vaccine'}
          </Button>
          <Link href="/vaccinations" className="btn-outline">
            Cancel
          </Link>
          {initial && (
            <button
              type="button"
              onClick={handleDelete}
              disabled={deleting || saving}
              className="btn-outline ml-auto !text-danger-700 hover:!bg-danger-50"
            >
              {deleting ? 'Deleting...' : 'Delete'}
            </button>
          )}
        </div>
      </form>

      {/* Reminder preview */}
      <aside className="card h-fit space-y-4 p-5">
        <div>
          <h2 className="text-base font-extrabold text-brand-900">Reminder Preview</h2>
          <p className="text-sm text-slate-600">What lands in your inbox.</p>
        </div>

        <div className="overflow-hidden rounded-2xl border border-brand-100">
          <div className="bg-brand-700 px-4 py-2 text-sm font-bold tracking-wide text-white"><Emoji name="paw" decorative /> Pettis reminder</div>
          <div className="space-y-1 p-4 text-sm">
            <p className="font-bold text-slate-800">
              {form.vaccineName || 'Vaccine'} for {petName || 'your pet'}
            </p>
            <p className="text-sm text-slate-600">
              {form.nextDueOn ? <>Due on <DateTimeBadge value={form.nextDueOn} variant="text" dateOnly /></> : 'No due date yet'}
            </p>
          </div>
        </div>

        <p className="text-sm text-slate-600">
          {!form.reminderEnabled
            ? <><Emoji name="bell-off" decorative /> Email reminder is off for this record.</>
            : sendOn
              ? <><Emoji name="calendar" decorative /> We will email you on <DateTimeBadge value={sendOn < today ? today : sendOn} variant="text" dateOnly />{sendOn < today ? ' (at the next daily check)' : ''}.</>
              : <><Emoji name="calendar" decorative /> Set a due date to schedule the email.</>}
        </p>

        {initial && (
          <div className="border-t border-slate-100 pt-4">
            <button
              type="button"
              onClick={sendTest}
              disabled={testing}
              className="btn-primary w-full"
            >
              {testing ? 'Sending...' : 'Send test reminder now'}
            </button>
            <p className="mt-1 text-sm text-slate-600">Uses the saved record. Does not affect the scheduled reminder.</p>
            {testResult && (
              <p className={`mt-2 text-sm font-medium ${testResult.sent ? 'text-brand-700' : 'text-danger-700'}`}>
                {testResult.message}
              </p>
            )}
          </div>
        )}
      </aside>
    </div>
  );
}
