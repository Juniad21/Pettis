// Form to add or edit a pet.
// Feature: Smart Pet ID and scan alerts.
// FLOW: input -> form state -> handleSubmit -> POST or PUT /api/pets -> PetController -> PetService -> table pets -> onSaved.
// MODIFY: a new input needs a key in useState and a <Field> in the JSX. handleSubmit already sends the whole form.
//         PetRequest (PetDtos.java) must have the same name, otherwise the backend ignores the value without an error.
'use client';

import { useState } from 'react';
import { api } from '@/lib/api';
import { ageLabel } from '@/lib/format';
import { speciesEmoji } from '@/lib/media';
import PetAvatar from '@/components/ui/PetAvatar';
import Button from '@/components/ui/Button';
import Emoji from '@/components/ui/Emoji';
import Field from '@/components/ui/Field';
import OptionCards from '@/components/ui/OptionCards';
import PhotoPicker from '@/components/ui/PhotoPicker';
import QrCode from '@/components/ui/QrCode';

const SPECIES = ['Dog', 'Cat', 'Bird', 'Rabbit', 'Other'].map((s) => ({ value: s, label: s, icon: speciesEmoji(s) }));

/**
 * Create or edit a pet, with a live preview of the collar tag.
 * `initial` is a pet object when editing, undefined when creating.
 */
export default function PetForm({ initial, defaultOwnerName, onSaved }) {
  const [form, setForm] = useState({
    name: initial?.name || '',
    // MODIFY: new input, first step:  color: initial?.color || '',
    species: initial?.species || 'Dog',
    breed: initial?.breed || '',
    ageYears: initial?.ageYears ?? '',
    photoUrl: initial?.photoUrl || '',
    ownerName: initial?.ownerName || defaultOwnerName || '',
    ownerPhone: initial?.ownerPhone || '',
    careNotes: initial?.careNotes || '',
    alertsEnabled: initial?.alertsEnabled ?? true,
  });
  const [uploading, setUploading] = useState(false);
  const [photoError, setPhotoError] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});

  // set('name') gives the onChange handler of the input "name"
  const set = (key) => (e) => setForm((f) => ({ ...f, [key]: e.target.value }));

  // The photo is sent on its own first. We keep the address we get back and save it with the form.
  async function uploadFile(file) {
    setPhotoError('');
    setUploading(true);
    try {
      const data = new FormData();
      data.append('file', file);
      const res = await api('/api/pets/photo', { method: 'POST', body: data });
      setForm((f) => ({ ...f, photoUrl: res.url }));
    } catch (e) {
      setPhotoError(e.fieldErrors?.file || e.message);
    } finally {
      setUploading(false);
    }
  }

  // With `initial` we edit (PUT), without it we create (POST). fieldErrors from the backend go under the inputs.
  async function handleSubmit(e) {
    e.preventDefault();
    setError('');
    setFieldErrors({});
    setSaving(true);
    try {
      const body = { ...form, ageYears: form.ageYears === '' ? null : Number(form.ageYears) };
      const saved = initial
        ? await api(`/api/pets/${initial.id}`, { method: 'PUT', body })
        : await api('/api/pets', { method: 'POST', body });
      onSaved(saved);
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
      setSaving(false);
    }
  }

  // An older pet can have a species outside the list: keep it as a choice
  const speciesOptions = SPECIES.some((s) => s.value === form.species)
    ? SPECIES
    : [...SPECIES, { value: form.species, label: form.species, icon: 'paw' }];
  const previewSubtitle = [form.species, form.breed, form.ageYears !== '' ? ageLabel(form.ageYears) : ''].filter(Boolean).join(', ');

  return (
    <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_340px]">
      <form onSubmit={handleSubmit} className="card space-y-6 p-5 sm:p-7">
        <div>
          <h1 className="text-3xl font-extrabold text-brand-900">{initial ? `Edit ${initial.name}` : 'Add a pet'}</h1>
          <p className="mt-1 text-base text-slate-600">Tell us about your pet. We make a QR tag for the collar when you save.</p>
        </div>

        <PhotoPicker
          label="Photo of your pet"
          photoUrl={form.photoUrl}
          onFile={uploadFile}
          onRemove={() => setForm((f) => ({ ...f, photoUrl: '' }))}
          uploading={uploading}
          error={photoError || fieldErrors.photoUrl}
          fallbackEmoji={speciesEmoji(form.species)}
        />

        <OptionCards
          legend="What animal is it?"
          options={speciesOptions}
          value={form.species}
          onChange={(species) => setForm((f) => ({ ...f, species }))}
          columns={5}
          compact
          required
          error={fieldErrors.species}
        />

        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Pet name" required error={fieldErrors.name}>
            <input className="input" value={form.name} onChange={set('name')} placeholder="Luna" maxLength={60} />
          </Field>
          <Field label="Age in years" required error={fieldErrors.ageYears} hint="Use 0 for under one year.">
            <input className="input" type="number" min="0" max="40" value={form.ageYears} onChange={set('ageYears')} placeholder="3" />
          </Field>
          <Field label="Breed" error={fieldErrors.breed}>
            <input className="input" value={form.breed} onChange={set('breed')} placeholder="Beagle" maxLength={60} />
          </Field>
          {/* MODIFY: new input, second step. Copy this without the comment signs:
              <Field label="Colour" error={fieldErrors.color}>
                <input className="input" value={form.color} onChange={set('color')} maxLength={40} />
              </Field> */}
          <Field label="Owner name" required error={fieldErrors.ownerName}>
            <input className="input" value={form.ownerName} onChange={set('ownerName')} autoComplete="name" maxLength={100} />
          </Field>
          <Field label="Owner phone" required error={fieldErrors.ownerPhone} hint="A person who scans the tag sees this number.">
            <input className="input" type="tel" value={form.ownerPhone} onChange={set('ownerPhone')} placeholder="+880 1712-345678" autoComplete="tel" maxLength={30} />
          </Field>
        </div>

        <Field label="Care notes for the person who finds your pet" error={fieldErrors.careNotes} hint="For example allergies, medicine or how to calm your pet.">
          <textarea
            className="input min-h-[96px]"
            value={form.careNotes}
            onChange={set('careNotes')}
            placeholder="Friendly with people. Allergic to chicken."
            maxLength={1000}
          />
        </Field>

        <label className="flex cursor-pointer items-center justify-between gap-4 rounded-2xl bg-mint-100 p-4">
          <span className="flex items-center gap-3">
            <Emoji name="bell" size={30} decorative />
            <span>
              <span className="block font-bold text-brand-900">Alert me when the tag is scanned</span>
              <span className="block text-sm text-slate-700">You get a message with the time, and the place if it is shared.</span>
            </span>
          </span>
          <input
            type="checkbox"
            role="switch"
            aria-checked={form.alertsEnabled}
            className="h-6 w-6 shrink-0 accent-brand-700"
            checked={form.alertsEnabled}
            onChange={(e) => setForm((f) => ({ ...f, alertsEnabled: e.target.checked }))}
          />
        </label>

        {error && <p role="alert" className="rounded-xl bg-danger-50 px-4 py-3 font-medium text-danger-700">{error}</p>}

        <div className="flex flex-col gap-3 sm:flex-row">
          <Button type="submit" variant="accent" icon="check" loading={saving} disabled={uploading}>
            {initial ? 'Save changes' : 'Save and make the QR tag'}
          </Button>
          <Button href="/dashboard" variant="secondary">
            Cancel
          </Button>
        </div>
      </form>

      <aside className="card h-fit p-5" aria-label="Tag preview">
        <h2 className="section-title">Your tag</h2>
        <p className="mb-4 text-sm text-slate-600">This is what goes on the collar.</p>
        <div className="rounded-3xl bg-brand-800 p-6 text-center text-white">
          <p className="text-xs font-bold uppercase tracking-widest">Pettis Smart Pet ID</p>
          <div className="mt-4 flex justify-center">
            <PetAvatar photoUrl={form.photoUrl} species={form.species} name={form.name} size="h-24 w-24" />
          </div>
          <p className="mt-3 break-words text-2xl font-extrabold">{form.name || 'Pet name'}</p>
          <p className="text-sm">{previewSubtitle}</p>
          <div className="mx-auto mt-4 w-40 rounded-2xl bg-white p-2 text-brand-900">
            {initial ? (
              <QrCode value={initial.publicUrl} label={`QR code for ${initial.name}`} className="aspect-square w-full" />
            ) : (
              <div className="flex aspect-square items-center justify-center text-sm font-semibold text-slate-600">
                The QR code appears after you save
              </div>
            )}
          </div>
          <p className="mt-3 text-sm">Scan me if I am lost</p>
        </div>
      </aside>
    </div>
  );
}
