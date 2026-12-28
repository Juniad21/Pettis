// Form to add or edit a report.
// Feature: Lost and Found.
// FLOW: input -> form state -> handleSubmit -> POST or PUT /api/lost-found/reports -> PetReportController -> PetReportService
//       -> table pet_reports -> onSaved opens the report.
// MODIFY: a new input has 4 places: validate (if it has a rule), useState, body in handleSubmit, the JSX.
'use client';

import { useEffect, useRef, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import { speciesEmoji } from '@/lib/media';
import WeatherAdviceCard from '@/features/lostfound/components/WeatherAdviceCard';
import {
  GENDER_OPTIONS,
  SIZE_OPTIONS,
  SPECIES_CARDS,
  getCurrentPosition,
  todayIso,
  toQuery,
} from '@/features/lostfound/utils/lostFoundFormat';
import Button from '@/components/ui/Button';
import Emoji from '@/components/ui/Emoji';
import OptionCards from '@/components/ui/OptionCards';
import PhotoPicker from '@/components/ui/PhotoPicker';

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
  // MODIFY: 1. check before sending:  if (form.reward !== '' && Number(form.reward) < 0) errors.reward = 'Reward cannot be negative';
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
    // MODIFY: 2. start value:  reward: initial?.reward ?? '',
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

  const pick = (key) => (value) => setForm((f) => ({ ...f, [key]: value }));
  const knownSpecies = SPECIES_CARDS.some((s) => s.value === form.species && s.value !== 'Other');

  async function uploadPhoto(file) {
    setFieldErrors((fe) => ({ ...fe, photoUrl: undefined }));
    setUploading(true);
    try {
      const data = new FormData();
      data.append('file', file);
      const res = await api('/api/lost-found/photo', { method: 'POST', body: data });
      setForm((f) => ({ ...f, photoUrl: res.url }));
    } catch (err) {
      setFieldErrors((fe) => ({ ...fe, photoUrl: err.fieldErrors?.file || err.message }));
    } finally {
      setUploading(false);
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
        // MODIFY: 3. send it, same name as in PetReportRequest:  reward: form.reward === '' ? null : Number(form.reward),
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
      <p className="mt-1 text-sm text-danger-700" role="alert">
        {fieldErrors[key]}
      </p>
    ) : null;

  return (
    <div className="grid gap-5 lg:grid-cols-[1fr_340px]">
      <form onSubmit={handleSubmit} noValidate className="card min-w-0 space-y-5 p-4 sm:p-6">
        <div>
          <h1 className="text-2xl font-extrabold text-brand-900 sm:text-3xl">
            {initial ? 'Edit report' : isFound ? 'Report a found pet' : 'Report a missing pet'}
          </h1>
          <p className="text-sm text-slate-600">
            Clear details help neighbours recognise the pet and get it home fast.
          </p>
        </div>

        {/* Missing / Found toggle */}
        <OptionCards
          legend="What happened?"
          options={[
            { value: 'MISSING', label: 'My pet is missing', hint: 'Neighbours will help you look', icon: 'siren' },
            { value: 'FOUND', label: 'I found a pet', hint: 'We help you find the owner', icon: 'search' },
          ]}
          value={form.type}
          onChange={pick('type')}
          columns={2}
          required
          error={fieldErrors.type}
        />

        {pets.length > 0 && !isFound && (
          <OptionCards
            legend="Which pet?"
            hint="We fill in the name, animal, breed, age and photo for you."
            options={[
              ...pets.map((p) => ({ value: String(p.id), label: p.name, hint: p.species, icon: speciesEmoji(p.species) })),
              { value: '', label: 'Another pet', icon: 'paw' },
            ]}
            value={form.petId}
            onChange={(value) => pickPet({ target: { value } })}
            columns={3}
            error={fieldErrors.petId}
          />
        )}

        {/* Photo */}
        <div>
          <PhotoPicker
            label="Photo"
            photoUrl={form.photoUrl}
            onFile={uploadPhoto}
            onRemove={() => setForm((f) => ({ ...f, photoUrl: '' }))}
            uploading={uploading}
            error={fieldErrors.photoUrl}
            fallbackEmoji={speciesEmoji(form.species)}
          />
          {!form.photoUrl && <p className="hint">A clear photo helps people recognise the pet.</p>}
        </div>

        <OptionCards
          legend="What animal is it?"
          options={SPECIES_CARDS}
          value={knownSpecies ? form.species : form.species ? 'Other' : ''}
          onChange={pick('species')}
          columns={5}
          required
          error={fieldErrors.species}
        />
        {form.species && !knownSpecies && (
          <div>
            <label className="label" htmlFor="lf-species">Which animal?</label>
            <input id="lf-species" className="input" value={form.species} onChange={set('species')} maxLength={40} placeholder="Hamster, turtle..." />
          </div>
        )}
        <OptionCards
          legend="How big is it?"
          options={[...SIZE_OPTIONS, { value: '', label: 'Not sure', icon: 'question' }]}
          value={form.sizeLabel}
          onChange={pick('sizeLabel')}
          columns={4}
        />
        <OptionCards legend="Boy or girl?" options={GENDER_OPTIONS} value={form.gender} onChange={pick('gender')} columns={3} compact />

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
            <label className="label" htmlFor="lf-age">About how old? (years)</label>
            <input id="lf-age" type="number" min={0} max={40} className="input" value={form.approxAgeYears}
              onChange={set('approxAgeYears')} placeholder="2" />
            {fieldError('approxAgeYears')}
          </div>
        </div>

        <div>
          <label className="label" htmlFor="lf-desc">Description *</label>
          <textarea id="lf-desc" className="input min-h-[90px]" value={form.description} onChange={set('description')}
            maxLength={1000} required
            placeholder={isFound ? 'Where and how you found the pet, its behaviour, where it is now...' : 'What happened, behaviour, whether it is shy or friendly...'} />
          <p className="mt-1 text-right text-sm text-slate-600">{form.description.length}/1000</p>
          {fieldError('description')}
        </div>

        <div>
          <label className="label" htmlFor="lf-marks">Distinguishing marks (optional)</label>
          <input id="lf-marks" className="input" value={form.distinguishingMarks} onChange={set('distinguishingMarks')}
            maxLength={300} placeholder="Red collar, scar on left ear, microchip number..." />
          {fieldError('distinguishingMarks')}
        </div>

        {/* MODIFY: 4. the input itself:
            <div>
              <label className="label" htmlFor="lf-reward">Reward (optional)</label>
              <input id="lf-reward" type="number" min={0} className="input" value={form.reward} onChange={set('reward')} />
              {fieldError('reward')}
            </div> */}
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
        <p className="rounded-lg bg-mint-100 px-3 py-2 text-sm text-brand-800">
          <Emoji name="lock" decorative /> Privacy: share an area or street, not your home address. Your phone is only shown in full to logged-in
          users who open this report.
        </p>

        <div className="rounded-xl border border-slate-100 p-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <p className="text-sm font-bold text-slate-700">Map position (optional, enables distance and weather)</p>
            <button type="button" onClick={useMyLocation} disabled={locating} className="btn-outline">
              {locating ? 'Locating...' : <><Emoji name="pin" decorative /> Use my current location</>}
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

        {error && <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>}

        <div className="flex flex-wrap items-center gap-3 pt-1">
          <Button type="submit" variant={isFound ? 'primary' : 'danger'} icon="megaphone" loading={saving} disabled={uploading}>
            {initial ? 'Save changes' : 'Publish my report'}
          </Button>
          <Link href={initial ? `/lost-found/${initial.id}` : '/lost-found'} className="btn-outline">
            Cancel
          </Link>
        </div>
      </form>

      <aside className="h-fit space-y-3">
        <div className="card p-5">
          <h2 className="text-base font-extrabold text-brand-900">Going out to search?</h2>
          <p className="mt-1 text-sm text-slate-600">
            Check the weather at the map position before you head out.
          </p>
          <button type="button" onClick={checkConditions} disabled={weatherLoading} className="btn-primary mt-3 w-full">
            {weatherLoading ? 'Checking...' : <><Emoji name="sun-rain" decorative /> Check search conditions</>}
          </button>
        </div>
        {(weatherLoading || weather || weatherError) && (
          <WeatherAdviceCard advice={weather} loading={weatherLoading} error={weatherError} />
        )}
      </aside>
    </div>
  );
}
