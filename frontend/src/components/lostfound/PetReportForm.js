'use client';

import { useEffect, useRef, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import WeatherAdviceCard from '@/components/lostfound/WeatherAdviceCard';
import {
  GENDER_OPTIONS,
  SIZE_OPTIONS,
  SPECIES_OPTIONS,
  getCurrentPosition,
  todayIso,
  toQuery,
} from '@/lib/lostFoundFormat';

const MAX_PHOTO_BYTES = 5 * 1024 * 1024;
const PHOTO_TYPES = ['image/jpeg', 'image/png', 'image/webp', 'image/gif'];

/** Client-side checks that mirror the backend, so most mistakes show before saving. */
function validate(form) {
  const errors = {};
  if (!form.species.trim()) errors.species = 'Species is required';
  if (!form.color.trim()) errors.color = 'Color is required';
  if (!form.description.trim()) errors.description = 'Description is required';
  if (!form.locationText.trim()) errors.locationText = 'Location is required';
  if (!form.eventDate) errors.eventDate = 'Date is required';
  else if (form.eventDate > todayIso()) errors.eventDate = 'The date cannot be in the future';
  if (!form.contactName.trim()) errors.contactName = 'Contact name is required';
  if (form.contactPhone.trim().length < 5) errors.contactPhone = 'Enter a valid phone number';
  else if (!/^[0-9+()\-\s.]*$/.test(form.contactPhone)) errors.contactPhone = 'Phone may contain only digits, spaces, + - ( )';
  if (form.contactEmail && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.contactEmail.trim()))
    errors.contactEmail = 'Enter a valid email address';
  const hasLat = form.latitude !== '';
  const hasLng = form.longitude !== '';
  if (hasLat !== hasLng) errors[hasLat ? 'longitude' : 'latitude'] = 'Give both latitude and longitude, or neither';
  if (hasLat && (Number.isNaN(Number(form.latitude)) || Math.abs(Number(form.latitude)) > 90))
    errors.latitude = 'Latitude must be between -90 and 90';
  if (hasLng && (Number.isNaN(Number(form.longitude)) || Math.abs(Number(form.longitude)) > 180))
    errors.longitude = 'Longitude must be between -180 and 180';
  if (form.approxAgeYears !== '' && (Number(form.approxAgeYears) < 0 || Number(form.approxAgeYears) > 40))
    errors.approxAgeYears = 'Age must be between 0 and 40';
  return errors;
}

/**
 * Create/edit form for a Lost & Found report. `initial` is a report from the API when editing.
 * `defaultType` ("MISSING" or "FOUND") preselects the toggle on the new page.
 * `defaultPetId` (from a pet card's "Report missing" link) picks that pet when creating.
 */
export default function PetReportForm({ initial, defaultType = 'MISSING', defaultPetId = '', onSaved }) {
  const { user } = useAuth();
  const [pets, setPets] = useState([]);
  const [form, setForm] = useState({
    type: initial?.type || defaultType,
    petId: initial?.petId ? String(initial.petId) : '',
    petName: initial?.petName || '',
    species: initial?.species || '',
    breed: initial?.breed || '',
    color: initial?.color || '',
    sizeLabel: initial?.sizeLabel || '',
    gender: initial?.gender || 'UNKNOWN',
    approxAgeYears: initial?.approxAgeYears ?? '',
    description: initial?.description || '',
    distinguishingMarks: initial?.distinguishingMarks || '',
    photoUrl: initial?.photoUrl || '',
    eventDate: initial?.eventDate || todayIso(),
    locationText: initial?.locationText || '',
    latitude: initial?.latitude ?? '',
    longitude: initial?.longitude ?? '',
    contactName: initial?.contactName || user?.fullName || '',
    contactPhone: initial?.contactPhone || user?.phone || '',
    contactEmail: initial ? initial.contactEmail || '' : user?.email || '',
  });
  const [uploading, setUploading] = useState(false);
  const [locating, setLocating] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [weather, setWeather] = useState(null);
  const [weatherLoading, setWeatherLoading] = useState(false);
  const [weatherError, setWeatherError] = useState('');
  const fileInput = useRef(null);

  // Read-only use of the existing pets API, for "Pick one of my pets"
  useEffect(() => {
    api('/api/pets')
      .then(setPets)
      .catch(() => setPets([]));
  }, []);

  // Prefill from ?petId= once the user's pets have loaded (new reports only)
  const prefilled = useRef(false);
  useEffect(() => {
    if (initial || !defaultPetId || prefilled.current || pets.length === 0) return;
    prefilled.current = true;
    if (pets.some((p) => String(p.id) === String(defaultPetId))) pickPet({ target: { value: String(defaultPetId) } });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [pets, defaultPetId, initial]);

  const set = (key) => (e) => setForm((f) => ({ ...f, [key]: e.target.value }));
  const isFound = form.type === 'FOUND';

  function pickPet(e) {
    const id = e.target.value;
    const pet = pets.find((p) => String(p.id) === id);
    setForm((f) =>
      pet
        ? {
            ...f,
            petId: id,
            petName: pet.name || f.petName,
            species: pet.species || f.species,
            breed: pet.breed || f.breed,
            photoUrl: pet.photoUrl || f.photoUrl,
            approxAgeYears: pet.ageYears ?? f.approxAgeYears,
          }
        : { ...f, petId: '' },
    );
  }

  async function uploadPhoto(file) {
    if (!file) return;
    if (!PHOTO_TYPES.includes(file.type)) {
      setFieldErrors((fe) => ({ ...fe, photoUrl: 'Only JPG, PNG, WEBP or GIF images are allowed.' }));
      return;
    }
    if (file.size > MAX_PHOTO_BYTES) {
      setFieldErrors((fe) => ({ ...fe, photoUrl: 'Photo is too large. Maximum size is 5 MB.' }));
      return;
    }
    setFieldErrors((fe) => ({ ...fe, photoUrl: undefined }));
    setUploading(true);
    try {
      const data = new FormData();
      data.append('file', file);
      const res = await api('/api/lost-found/photo', { method: 'POST', body: data });
      setForm((f) => ({ ...f, photoUrl: res.url }));
    } catch (err) {
      setFieldErrors((fe) => ({ ...fe, photoUrl: err.message }));
    } finally {
      setUploading(false);
      if (fileInput.current) fileInput.current.value = '';
    }
  }

  async function useMyLocation() {
    setLocating(true);
    setFieldErrors((fe) => ({ ...fe, latitude: undefined, longitude: undefined }));
    try {
      const { lat, lng } = await getCurrentPosition();
      setForm((f) => ({ ...f, latitude: lat, longitude: lng }));
    } catch (err) {
      setFieldErrors((fe) => ({ ...fe, latitude: err.message }));
    } finally {
      setLocating(false);
    }
  }

  async function checkConditions() {
    setWeather(null);
    setWeatherError('');
    if (form.latitude === '' || form.longitude === '') {
      setWeatherError('Add the location coordinates first (use "Use my current location").');
      return;
    }
    setWeatherLoading(true);
    try {
      setWeather(await api(`/api/lost-found/weather${toQuery({ lat: form.latitude, lng: form.longitude })}`));
    } catch (err) {
      setWeatherError(err.message);
    } finally {
      setWeatherLoading(false);
    }
  }

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');
    const clientErrors = validate(form);
    setFieldErrors(clientErrors);
    if (Object.keys(clientErrors).length > 0) {
      setError('Please fix the highlighted fields.');
      return;
    }
    setSaving(true);
    try {
      const body = {
        type: form.type,
        petId: form.petId ? Number(form.petId) : null,
        petName: form.petName,
        species: form.species,
        breed: form.breed,
        color: form.color,
        sizeLabel: form.sizeLabel || null,
        gender: form.gender || 'UNKNOWN',
        approxAgeYears: form.approxAgeYears === '' ? null : Number(form.approxAgeYears),
        description: form.description,
        distinguishingMarks: form.distinguishingMarks,
        photoUrl: form.photoUrl,
        eventDate: form.eventDate || null,
        locationText: form.locationText,
        latitude: form.latitude === '' ? null : Number(form.latitude),
        longitude: form.longitude === '' ? null : Number(form.longitude),
        contactName: form.contactName,
        contactPhone: form.contactPhone,
        contactEmail: form.contactEmail.trim() || null,
      };
      const saved = initial
        ? await api(`/api/lost-found/reports/${initial.id}`, { method: 'PUT', body })
        : await api('/api/lost-found/reports', { method: 'POST', body });
      onSaved(saved);
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
      setSaving(false);
    }
  }

  const fieldError = (key) =>
    fieldErrors[key] ? (
      <p className="mt-1 text-[11px] text-red-600" role="alert">
        {fieldErrors[key]}
      </p>
    ) : null;

  return (
    <div className="grid gap-5 lg:grid-cols-[1fr_340px]">
      <form onSubmit={handleSubmit} noValidate className="card min-w-0 space-y-5 p-4 sm:p-6">
        <div>
          <span className="badge bg-brand-50 text-brand-700">Module 2 · Lost &amp; Found</span>
          <h1 className="mt-2 text-2xl font-extrabold text-slate-900">
            {initial ? 'Edit report' : isFound ? 'Report a found pet' : 'Report a missing pet'}
          </h1>
          <p className="text-sm text-slate-500">
            Clear details help neighbours recognise the pet and get it home fast.
          </p>
        </div>

        {/* Missing / Found toggle */}
        <fieldset>
          <legend className="label">This pet is *</legend>
          <div className="grid grid-cols-2 gap-2" role="radiogroup">
            {[
              { value: 'MISSING', label: 'Missing', hint: 'I lost my pet', active: 'border-red-500 bg-red-50 text-red-700' },
              { value: 'FOUND', label: 'Found', hint: 'I found a pet', active: 'border-brand-600 bg-brand-50 text-brand-800' },
            ].map((o) => (
              <label
                key={o.value}
                className={`cursor-pointer rounded-xl border-2 px-3 py-2 text-center transition ${
                  form.type === o.value ? o.active : 'border-slate-200 text-slate-600 hover:bg-slate-50'
                }`}
              >
                <input
                  type="radio"
                  name="lf-type"
                  value={o.value}
                  checked={form.type === o.value}
                  onChange={set('type')}
                  className="sr-only"
                />
                <span className="block text-sm font-extrabold">{o.label}</span>
                <span className="block text-[11px] opacity-80">{o.hint}</span>
              </label>
            ))}
          </div>
          {fieldError('type')}
        </fieldset>

        {pets.length > 0 && (
          <div>
            <label className="label" htmlFor="lf-pet">
              Pick one of my pets (optional)
            </label>
            <select id="lf-pet" className="input" value={form.petId} onChange={pickPet}>
              <option value="">— Not one of my pets —</option>
              {pets.map((p) => (
                <option key={p.id} value={String(p.id)}>
                  {p.name} ({p.species})
                </option>
              ))}
            </select>
            <p className="mt-1 text-[11px] text-slate-500">Fills in the name, species, breed, age and photo for you.</p>
            {fieldError('petId')}
          </div>
        )}

        {/* Photo */}
        <div>
          <span className="label">Photo</span>
          {form.photoUrl ? (
            <div className="flex flex-wrap items-center gap-3 rounded-xl border border-brand-100 bg-brand-50/40 p-3">
              {/* eslint-disable-next-line @next/next/no-img-element */}
              <img src={form.photoUrl} alt="Pet preview" className="h-24 w-24 rounded-lg border border-slate-200 bg-white object-cover" />
              <div className="flex flex-col gap-1">
                <button type="button" onClick={() => fileInput.current?.click()} className="btn-outline !py-1.5 text-xs">
                  {uploading ? 'Uploading...' : 'Replace'}
                </button>
                <button
                  type="button"
                  onClick={() => setForm((f) => ({ ...f, photoUrl: '' }))}
                  className="btn-outline !py-1.5 text-xs !text-red-600 hover:!bg-red-50"
                >
                  Remove
                </button>
              </div>
            </div>
          ) : (
            <>
              <button
                type="button"
                onClick={() => fileInput.current?.click()}
                className="flex w-full flex-col items-center gap-1 rounded-xl border-2 border-dashed border-brand-200 bg-brand-50/40 px-4 py-5 text-center transition hover:bg-brand-50"
              >
                <span className="text-xl">📷</span>
                <span className="text-sm font-semibold text-slate-700">{uploading ? 'Uploading...' : 'Upload a photo'}</span>
                <span className="text-[11px] text-slate-400">JPG, PNG, WEBP or GIF, up to 5 MB.</span>
              </button>
              <p className="mt-1 rounded-lg bg-sun-50 px-3 py-2 text-[11px] text-sun-600">
                A clear photo greatly increases the chance that someone recognises the pet.
              </p>
            </>
          )}
          <input
            ref={fileInput}
            type="file"
            accept="image/jpeg,image/png,image/webp,image/gif"
            className="hidden"
            aria-label="Choose a photo"
            onChange={(e) => uploadPhoto(e.target.files?.[0])}
          />
          {fieldError('photoUrl')}
        </div>

        {/* About the pet */}
        <div className="grid gap-4 sm:grid-cols-2">
          <div>
            <label className="label" htmlFor="lf-name">
              Pet name {isFound ? '(if known)' : ''}
            </label>
            <input id="lf-name" className="input" value={form.petName} onChange={set('petName')} maxLength={60}
              placeholder={isFound ? 'Unknown' : 'Bruno'} />
            {fieldError('petName')}
          </div>
          <div>
            <label className="label" htmlFor="lf-species">Species *</label>
            <input id="lf-species" className="input" list="lf-species-list" value={form.species} onChange={set('species')}
              maxLength={40} placeholder="Dog" required />
            <datalist id="lf-species-list">
              {SPECIES_OPTIONS.map((s) => (
                <option key={s} value={s} />
              ))}
            </datalist>
            {fieldError('species')}
          </div>
          <div>
            <label className="label" htmlFor="lf-breed">Breed</label>
            <input id="lf-breed" className="input" value={form.breed} onChange={set('breed')} maxLength={60}
              placeholder="Labrador, mixed, not sure..." />
            {fieldError('breed')}
          </div>
          <div>
            <label className="label" htmlFor="lf-color">Color *</label>
            <input id="lf-color" className="input" value={form.color} onChange={set('color')} maxLength={60}
              placeholder="Brown and white" required />
            {fieldError('color')}
          </div>
          <div>
            <label className="label" htmlFor="lf-size">Size</label>
            <select id="lf-size" className="input" value={form.sizeLabel} onChange={set('sizeLabel')}>
              <option value="">Not sure</option>
              {SIZE_OPTIONS.map((o) => (
                <option key={o.value} value={o.value}>
                  {o.label}
                </option>
              ))}
            </select>
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="label" htmlFor="lf-gender">Gender</label>
              <select id="lf-gender" className="input" value={form.gender} onChange={set('gender')}>
                {GENDER_OPTIONS.map((o) => (
                  <option key={o.value} value={o.value}>
                    {o.label}
                  </option>
                ))}
              </select>
            </div>
            <div>
              <label className="label" htmlFor="lf-age">Approx. age</label>
              <input id="lf-age" type="number" min={0} max={40} className="input" value={form.approxAgeYears}
                onChange={set('approxAgeYears')} placeholder="Years" />
              {fieldError('approxAgeYears')}
            </div>
          </div>
        </div>

        <div>
          <label className="label" htmlFor="lf-desc">Description *</label>
          <textarea id="lf-desc" className="input min-h-[90px]" value={form.description} onChange={set('description')}
            maxLength={1000} required
            placeholder={isFound ? 'Where and how you found the pet, its behaviour, where it is now...' : 'What happened, behaviour, whether it is shy or friendly...'} />
          <p className="mt-1 text-right text-[10px] text-slate-400">{form.description.length}/1000</p>
          {fieldError('description')}
        </div>

        <div>
          <label className="label" htmlFor="lf-marks">Distinguishing marks (optional)</label>
          <input id="lf-marks" className="input" value={form.distinguishingMarks} onChange={set('distinguishingMarks')}
            maxLength={300} placeholder="Red collar, scar on left ear, microchip number..." />
          {fieldError('distinguishingMarks')}
        </div>

        {/* Where and when */}
        <div className="grid gap-4 sm:grid-cols-2">
          <div>
            <label className="label" htmlFor="lf-date">{isFound ? 'Date found *' : 'Date last seen *'}</label>
            <input id="lf-date" type="date" className="input" value={form.eventDate} onChange={set('eventDate')}
              max={todayIso()} required />
            {fieldError('eventDate')}
          </div>
          <div>
            <label className="label" htmlFor="lf-loc">{isFound ? 'Area where found *' : 'Area last seen *'}</label>
            <input id="lf-loc" className="input" value={form.locationText} onChange={set('locationText')} maxLength={200}
              placeholder="Mirpur 10, Dhaka" required />
            {fieldError('locationText')}
          </div>
        </div>
        <p className="rounded-lg bg-brand-50 px-3 py-2 text-[11px] text-brand-800">
          🔒 Privacy: share an area or street, not your home address. Your phone is only shown in full to logged-in
          users who open this report.
        </p>

        <div className="rounded-xl border border-slate-100 p-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <p className="text-xs font-bold text-slate-700">Map position (optional, enables distance and weather)</p>
            <button type="button" onClick={useMyLocation} disabled={locating} className="btn-outline !py-1.5 text-xs">
              {locating ? 'Locating...' : '📍 Use my current location'}
            </button>
          </div>
          <div className="mt-2 grid grid-cols-2 gap-3">
            <div>
              <label className="label" htmlFor="lf-lat">Latitude</label>
              <input id="lf-lat" type="number" step="any" min={-90} max={90} className="input" value={form.latitude}
                onChange={set('latitude')} placeholder="23.8103" />
              {fieldError('latitude')}
            </div>
            <div>
              <label className="label" htmlFor="lf-lng">Longitude</label>
              <input id="lf-lng" type="number" step="any" min={-180} max={180} className="input" value={form.longitude}
                onChange={set('longitude')} placeholder="90.4125" />
              {fieldError('longitude')}
            </div>
          </div>
        </div>

        {/* Contact */}
        <div>
          <p className="text-sm font-extrabold text-slate-800">Contact</p>
          <div className="mt-2 grid gap-4 sm:grid-cols-3">
            <div>
              <label className="label" htmlFor="lf-cname">Name *</label>
              <input id="lf-cname" className="input" value={form.contactName} onChange={set('contactName')} maxLength={100} required />
              {fieldError('contactName')}
            </div>
            <div>
              <label className="label" htmlFor="lf-cphone">Phone *</label>
              <input id="lf-cphone" type="tel" className="input" value={form.contactPhone} onChange={set('contactPhone')}
                maxLength={30} placeholder="+880 1712 345345" required />
              {fieldError('contactPhone')}
            </div>
            <div>
              <label className="label" htmlFor="lf-cemail">Email (optional)</label>
              <input id="lf-cemail" type="email" className="input" value={form.contactEmail} onChange={set('contactEmail')}
                maxLength={150} />
              {fieldError('contactEmail')}
            </div>
          </div>
        </div>

        {error && <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}

        <div className="flex flex-wrap items-center gap-3 pt-1">
          <button type="submit" disabled={saving || uploading} className="btn-primary">
            {saving ? 'Saving...' : initial ? 'Save changes' : 'Publish report'}
          </button>
          <Link href={initial ? `/lost-found/${initial.id}` : '/lost-found'} className="btn-outline">
            Cancel
          </Link>
        </div>
      </form>

      <aside className="h-fit space-y-3">
        <div className="card p-5">
          <h2 className="text-base font-extrabold text-slate-900">Going out to search?</h2>
          <p className="mt-1 text-xs text-slate-500">
            Check the weather at the map position before you head out. Free data from Open-Meteo.
          </p>
          <button type="button" onClick={checkConditions} disabled={weatherLoading} className="btn-primary mt-3 w-full !py-2 text-xs">
            {weatherLoading ? 'Checking...' : '🌦️ Check search conditions'}
          </button>
        </div>
        {(weatherLoading || weather || weatherError) && (
          <WeatherAdviceCard advice={weather} loading={weatherLoading} error={weatherError} />
        )}
      </aside>
    </div>
  );
}
