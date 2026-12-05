'use client';

import { useRef, useState } from 'react';
import Link from 'next/link';
import { API_URL, api } from '@/lib/api';
import { ageLabel } from '@/lib/format';
import PetAvatar from '@/components/PetAvatar';

const SPECIES = ['Dog', 'Cat', 'Bird', 'Rabbit', 'Other'];

/**
 * Shared create/edit form with the live collar-tag preview from the Figma design.
 * `initial` is a pet object when editing, undefined when creating.
 */
export default function PetForm({ initial, defaultOwnerName, onSaved }) {
  const [form, setForm] = useState({
    name: initial?.name || '',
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
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [dragOver, setDragOver] = useState(false);
  const fileInput = useRef(null);

  const set = (key) => (e) => setForm((f) => ({ ...f, [key]: e.target.value }));

  async function uploadFile(file) {
    if (!file) return;
    if (!file.type.startsWith('image/')) {
      setError('Please choose an image file (JPG, PNG, WEBP or GIF).');
      return;
    }
    if (file.size > 5 * 1024 * 1024) {
      setError('Photo is too large. Maximum size is 5 MB.');
      return;
    }
    setError('');
    setUploading(true);
    try {
      const data = new FormData();
      data.append('file', file);
      const res = await api('/api/pets/photo', { method: 'POST', body: data });
      setForm((f) => ({ ...f, photoUrl: res.url }));
    } catch (e) {
      setError(e.message);
    } finally {
      setUploading(false);
    }
  }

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

  const fieldError = (key) =>
    fieldErrors[key] ? <p className="mt-1 text-[11px] text-red-600">{fieldErrors[key]}</p> : null;

  const previewSubtitle = [form.species, form.breed, form.ageYears !== '' ? ageLabel(form.ageYears) : '']
    .filter(Boolean)
    .join(' • ');

  return (
    <div className="grid gap-5 lg:grid-cols-[1fr_340px]">
      <form onSubmit={handleSubmit} className="card space-y-4 p-6">
        <div>
          <span className="badge bg-brand-50 text-brand-700">{initial ? 'Edit Smart Pet ID' : 'New Smart Pet ID'}</span>
          <h1 className="mt-2 text-2xl font-extrabold text-slate-900">
            {initial ? `Edit ${initial.name}` : 'Create Smart Pet ID'}
          </h1>
          <p className="text-sm text-slate-500">Add your pet&apos;s details. We&apos;ll store the photo and generate a unique QR tag.</p>
        </div>

        <div className="grid gap-4 sm:grid-cols-2">
          <div>
            <label className="label">Pet Name *</label>
            <input className="input" value={form.name} onChange={set('name')} placeholder="Luna" required />
            {fieldError('name')}
          </div>
          <div>
            <label className="label">Species *</label>
            <select className="input" value={form.species} onChange={set('species')}>
              {SPECIES.map((s) => (
                <option key={s}>{s}</option>
              ))}
            </select>
          </div>
          <div>
            <label className="label">Breed</label>
            <input className="input" value={form.breed} onChange={set('breed')} placeholder="Beagle" />
          </div>
          <div>
            <label className="label">Age (years) *</label>
            <input
              className="input"
              type="number"
              min="0"
              max="40"
              value={form.ageYears}
              onChange={set('ageYears')}
              placeholder="3"
              required
            />
            {fieldError('ageYears')}
          </div>
        </div>

        <div>
          <label className="label">Pet Photo</label>
          <div
            onClick={() => fileInput.current?.click()}
            onDragOver={(e) => {
              e.preventDefault();
              setDragOver(true);
            }}
            onDragLeave={() => setDragOver(false)}
            onDrop={(e) => {
              e.preventDefault();
              setDragOver(false);
              uploadFile(e.dataTransfer.files?.[0]);
            }}
            className={`flex cursor-pointer flex-col items-center gap-1 rounded-xl border-2 border-dashed px-4 py-6 text-center transition ${
              dragOver ? 'border-brand-500 bg-brand-50' : 'border-brand-200 bg-brand-50/40 hover:bg-brand-50'
            }`}
          >
            <span className="text-xl">⬆️</span>
            <p className="text-sm font-semibold text-slate-700">
              {uploading ? 'Uploading...' : form.photoUrl ? 'Photo uploaded - click to replace' : 'Drag & drop a photo or click to browse'}
            </p>
            <p className="text-[11px] text-slate-400">JPG, PNG or WEBP, up to 5 MB. Optimised by Cloudinary.</p>
            <input
              ref={fileInput}
              type="file"
              accept="image/jpeg,image/png,image/webp,image/gif"
              className="hidden"
              onChange={(e) => uploadFile(e.target.files?.[0])}
            />
          </div>
        </div>

        <div className="grid gap-4 sm:grid-cols-2">
          <div>
            <label className="label">Owner Name *</label>
            <input className="input" value={form.ownerName} onChange={set('ownerName')} required />
            {fieldError('ownerName')}
          </div>
          <div>
            <label className="label">Owner Phone * (shown on public page)</label>
            <input className="input" value={form.ownerPhone} onChange={set('ownerPhone')} placeholder="+880 1712-345678" required />
            {fieldError('ownerPhone')}
          </div>
        </div>

        <div>
          <label className="label">Care notes for finders (optional)</label>
          <textarea
            className="input min-h-[80px]"
            value={form.careNotes}
            onChange={set('careNotes')}
            placeholder="Friendly with people. Allergic to chicken."
            maxLength={1000}
          />
        </div>

        <label className="flex cursor-pointer items-center justify-between gap-4 rounded-xl border border-brand-100 bg-brand-50/60 p-3">
          <span className="flex items-center gap-3">
            <span className="flex h-9 w-9 items-center justify-center rounded-full bg-brand-700 text-white">🔔</span>
            <span>
              <span className="block text-sm font-bold text-slate-800">Enable instant scan alerts (ntfy)</span>
              <span className="block text-[11px] text-slate-500">
                Get a push notification with the time whenever this pet&apos;s QR code is scanned.
              </span>
            </span>
          </span>
          <input
            type="checkbox"
            className="peer sr-only"
            checked={form.alertsEnabled}
            onChange={(e) => setForm((f) => ({ ...f, alertsEnabled: e.target.checked }))}
          />
          <span className="relative h-6 w-11 shrink-0 rounded-full bg-slate-300 transition peer-checked:bg-brand-700 after:absolute after:left-0.5 after:top-0.5 after:h-5 after:w-5 after:rounded-full after:bg-white after:transition peer-checked:after:translate-x-5" />
        </label>

        {error && <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}

        <div className="flex items-center gap-3 pt-1">
          <button type="submit" disabled={saving || uploading} className="btn-primary">
            {saving ? 'Saving...' : initial ? 'Save changes' : 'Save & Generate QR'}
          </button>
          <Link href="/dashboard" className="btn-outline">
            Cancel
          </Link>
        </div>
      </form>

      {/* Live tag preview */}
      <aside className="card h-fit p-5">
        <h2 className="text-base font-extrabold text-slate-900">Live ID Tag Preview</h2>
        <p className="mb-3 text-xs text-slate-500">This is what gets printed on the collar tag.</p>

        <div className="rounded-2xl bg-gradient-to-b from-brand-700 to-brand-900 p-5 text-center text-white">
          <p className="text-[10px] font-bold tracking-[0.2em] text-brand-200">🐾 PETTIS • SMART PET ID</p>
          <div className="mt-3 flex justify-center">
            <PetAvatar photoUrl={form.photoUrl} species={form.species} name={form.name} size="h-20 w-20" />
          </div>
          <p className="mt-2 text-xl font-extrabold">{form.name || 'Pet name'}</p>
          <p className="text-xs text-brand-100">{previewSubtitle || 'Species • Breed • Age'}</p>

          <div className="mx-auto mt-3 w-36 rounded-xl bg-white p-2 text-brand-900">
            {initial ? (
              // eslint-disable-next-line @next/next/no-img-element
              <img src={`${API_URL}/api/public/pets/${initial.tagCode}/qr`} alt="QR" className="w-full" />
            ) : (
              <div className="flex aspect-square items-center justify-center text-[11px] font-semibold text-slate-400">
                QR appears after saving
              </div>
            )}
          </div>
          <p className="mt-2 text-[11px] text-brand-100">Scan me if I&apos;m lost!</p>
        </div>

        <ul className="mt-4 space-y-1.5 text-xs text-slate-600">
          <li>✅ Photo uploaded to Cloudinary</li>
          <li>✅ A unique tag code and QR are generated</li>
          <li>✅ Your pet&apos;s public ID page goes live</li>
          <li>✅ ntfy alert sent on every scan</li>
        </ul>
      </aside>
    </div>
  );
}
