// Form to ask for help.
// Feature: Emergency SOS.
'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import {
  ASSISTANCE_META,
  ASSISTANCE_TYPES,
  LIMITS,
  URGENCIES,
  URGENCY_META,
  defaultUrgency,
  round5,
  validateSosForm,
} from '@/features/sos/utils/sosFormat';
import SosMap from '@/features/sos/components/SosMap';
import Spinner from '@/components/ui/Spinner';
import Button from '@/components/ui/Button';
import Emoji from '@/components/ui/Emoji';
import OptionCards from '@/components/ui/OptionCards';
import { speciesEmoji } from '@/lib/media';

const GEO_ERRORS = {
  1: 'Location permission was denied. You can still type the address, or click the map to place the pin.',
  2: 'Your location could not be found right now. Type the address instead.',
  3: 'Finding your location took too long. Try again or type the address.',
};

/**
 * Create/edit form for an SOS request. `initial` is a request from the API when editing (the pet cannot change),
 * undefined when creating. onSaved(savedRequest) is called after a successful save.
 */
export default function SosForm({ initial, onSaved }) {
  const { user } = useAuth();
  const editing = Boolean(initial);
  const [pets, setPets] = useState(editing ? [] : null);
  const [form, setForm] = useState({
    petId: '',
    assistanceType: initial?.assistanceType || '',
    urgency: initial?.urgency || '',
    description: initial?.description || '',
    incidentAddress: initial?.incidentAddress || '',
    landmark: initial?.landmark || '',
    latitude: initial?.latitude ?? '',
    longitude: initial?.longitude ?? '',
    contactPhone: initial?.contactPhone || user?.phone || '',
    contactName: initial?.contactName || '',
  });
  const [showMap, setShowMap] = useState(true);
  const [locating, setLocating] = useState(false);
  const [geoMessage, setGeoMessage] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});

  useEffect(() => {
    if (editing) return;
    api('/api/pets')
      .then((list) => {
        setPets(list);
        if (list.length === 1) choosePet(list[0]);
      })
      .catch((e) => {
        setPets([]);
        setError(e.message);
      });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [editing]);

  function clearError(key) {
    setFieldErrors((errs) => (errs[key] ? { ...errs, [key]: undefined } : errs));
  }

  const set = (key) => (e) => {
    const value = e.target.value;
    setForm((f) => ({ ...f, [key]: value }));
    clearError(key);
  };

  /** Picking a pet also fills an empty contact phone with the number on its Pet ID. */
  function choosePet(pet) {
    setForm((f) => ({
      ...f,
      petId: String(pet.id),
      contactPhone: f.contactPhone || pet.ownerPhone || '',
    }));
    clearError('petId');
  }

  function setPoint(p) {
    setForm((f) => ({ ...f, latitude: round5(p.lat), longitude: round5(p.lng) }));
    setFieldErrors((errs) => ({ ...errs, latitude: undefined, longitude: undefined }));
  }

  function useMyLocation() {
    setGeoMessage('');
    if (typeof navigator === 'undefined' || !navigator.geolocation) {
      setGeoMessage('This browser cannot share your location. Type the address instead.');
      return;
    }
    setLocating(true);
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        setPoint({ lat: pos.coords.latitude, lng: pos.coords.longitude });
        setGeoMessage('Location added. Click the map to adjust the pin if needed.');
        setLocating(false);
      },
      (err) => {
        setGeoMessage(GEO_ERRORS[err.code] || GEO_ERRORS[2]);
        setLocating(false);
      },
      { enableHighAccuracy: true, timeout: 10000, maximumAge: 60000 }
    );
  }

  function clearLocation() {
    setForm((f) => ({ ...f, latitude: '', longitude: '' }));
    setGeoMessage('');
  }

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');
    const problems = validateSosForm(form, { requirePet: !editing });
    if (Object.keys(problems).length > 0) {
      setFieldErrors(problems);
      setError('Please fix the highlighted fields.');
      return;
    }
    setFieldErrors({});
    setSaving(true);
    const body = {
      assistanceType: form.assistanceType,
      urgency: form.urgency || null,
      description: form.description,
      incidentAddress: form.incidentAddress,
      latitude: form.latitude === '' ? null : Number(form.latitude),
      longitude: form.longitude === '' ? null : Number(form.longitude),
      landmark: form.landmark,
      contactPhone: form.contactPhone,
      contactName: form.contactName,
    };
    try {
      const saved = editing
        ? await api(`/api/sos/${initial.id}`, { method: 'PUT', body })
        : await api('/api/sos', { method: 'POST', body: { petId: Number(form.petId), ...body } });
      onSaved(saved);
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
      setSaving(false);
    }
  }

  const errId = (key) => `sos-${key}-error`;
  const fieldError = (key) =>
    fieldErrors[key] ? (
      <p id={errId(key)} className="mt-1 text-sm text-danger-700">
        {fieldErrors[key]}
      </p>
    ) : null;
  const invalid = (key) => (fieldErrors[key] ? { 'aria-invalid': true, 'aria-describedby': errId(key) } : {});

  if (pets === null) return <Spinner />;

  if (!editing && pets.length === 0) {
    return (
      <div className="card flex flex-col items-center gap-3 p-10 text-center">
        <span className="text-5xl" aria-hidden>
          <Emoji name="dog-full" decorative />
        </span>
        <h2 className="text-lg font-bold text-brand-900">Add a pet first</h2>
        <p className="max-w-sm text-sm text-slate-600">
          {error || 'An SOS request is sent for one of your pets. Create its Pet ID, then come back.'}
        </p>
        <Link href="/pets/new" className="btn-primary">
          <Emoji name="plus" size={20} decorative /> Create Pet ID
        </Link>
      </div>
    );
  }

  const point =
    form.latitude !== '' && form.longitude !== '' && !Number.isNaN(Number(form.latitude)) && !Number.isNaN(Number(form.longitude))
      ? { lat: Number(form.latitude), lng: Number(form.longitude) }
      : null;
  const autoUrgency = form.assistanceType ? defaultUrgency(form.assistanceType) : null;

  return (
    <form onSubmit={handleSubmit} noValidate className="card space-y-6 p-4 sm:p-6" aria-busy={saving}>
      <div>
        <span className="badge bg-danger-50 text-danger-700">
          <Emoji name="siren" size={16} decorative /> {editing ? 'Edit SOS' : 'Emergency'}
        </span>
        <h1 className="mt-2 text-2xl font-extrabold text-brand-900 sm:text-3xl">
          {editing ? `Edit SOS for ${initial.petName}` : 'Ask for help now'}
        </h1>
        <p className="text-slate-600">Tell us which pet, what happened and where you are.</p>
      </div>

      {error && (
        <p role="alert" className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">
          {error}
        </p>
      )}

      {/* 1. Pet */}
      {editing ? (
        <p className="rounded-xl bg-slate-50 px-3 py-2 text-sm text-slate-600">
          Pet: <strong className="text-slate-900">{initial.petName}</strong> (the pet is fixed once a request is sent)
        </p>
      ) : (
        <OptionCards
          legend="1. Which pet needs help?"
          options={pets.map((p) => ({ value: String(p.id), label: p.name, hint: p.species, icon: speciesEmoji(p.species) }))}
          value={form.petId}
          onChange={(value) => choosePet(pets.find((p) => String(p.id) === value))}
          columns={3}
          required
          error={fieldErrors.petId}
        />
      )}

      {/* 2. Assistance type */}
      <OptionCards
        legend="2. What happened?"
        options={ASSISTANCE_TYPES.map((t) => ({ value: t, ...ASSISTANCE_META[t] }))}
        value={form.assistanceType}
        onChange={(value) => set('assistanceType')({ target: { value } })}
        columns={3}
        required
        error={fieldErrors.assistanceType}
      />

      {/* 3. Urgency */}
      <OptionCards
        legend="3. How urgent is it?"
        options={[
          { value: '', label: 'Choose for me', hint: autoUrgency ? `We will use ${URGENCY_META[autoUrgency].label}` : 'Based on what happened', icon: 'sparkles' },
          ...URGENCIES.map((u) => ({ value: u, label: URGENCY_META[u].label, hint: URGENCY_META[u].hint, icon: URGENCY_META[u].icon })),
        ]}
        value={form.urgency}
        onChange={(value) => set('urgency')({ target: { value } })}
        columns={3}
        hint="For a critical request we also send an alert to your own phone."
      />

      {/* 4. Description */}
      <div>
        <label className="label" htmlFor="sos-description">
          4. Tell us more *
        </label>
        <textarea
          id="sos-description"
          className="input min-h-[96px]"
          value={form.description}
          onChange={set('description')}
          maxLength={LIMITS.description}
          placeholder="e.g. Bruno ate chocolate about 20 minutes ago and is now shaking and vomiting."
          required
          {...invalid('description')}
        />
        <p className="mt-1 text-sm text-slate-600">
          Shown on the Community board so others can help. Do not put your phone number or exact address here.
        </p>
        <div className="flex justify-between">
          {fieldError('description') || <span />}
          <span className="mt-1 text-sm text-slate-600">
            {form.description.length}/{LIMITS.description}
          </span>
        </div>
      </div>

      {/* 5. Location */}
      <fieldset className="space-y-3 rounded-2xl border border-slate-200 p-4">
        <legend className="px-1 text-sm font-extrabold text-slate-900">5. Where are you?</legend>
        <div className="grid gap-4 sm:grid-cols-2">
          <div className="sm:col-span-2">
            <label className="label" htmlFor="sos-address">
              Address *
            </label>
            <input
              id="sos-address"
              className="input"
              value={form.incidentAddress}
              onChange={set('incidentAddress')}
              maxLength={LIMITS.incidentAddress}
              placeholder="House 12, Road 5, Dhanmondi, Dhaka"
              autoComplete="street-address"
              required
              {...invalid('incidentAddress')}
            />
            {fieldError('incidentAddress')}
            <p className="mt-1 text-sm text-slate-600">
              Private: the Community board shows only the area (for example &ldquo;Dhanmondi, Dhaka&rdquo;). Only the
              helper you accept sees the full address and your phone number.
            </p>
          </div>
          <div className="sm:col-span-2">
            <label className="label" htmlFor="sos-landmark">
              Landmark (optional)
            </label>
            <input
              id="sos-landmark"
              className="input"
              value={form.landmark}
              onChange={set('landmark')}
              maxLength={LIMITS.landmark}
              placeholder="Opposite the mosque, blue gate"
              {...invalid('landmark')}
            />
            {fieldError('landmark')}
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button type="button" onClick={useMyLocation} disabled={locating} className="btn-outline">
            <span aria-hidden><Emoji name="pin" decorative /></span> {locating ? 'Finding you…' : 'Use my current location'}
          </button>
          {point && (
            <button type="button" onClick={clearLocation} className="text-btn !text-slate-700">
              Remove pin
            </button>
          )}
          <button
            type="button"
            onClick={() => setShowMap((s) => !s)}
            aria-expanded={showMap}
            className="text-btn ml-auto !text-slate-700"
          >
            {showMap ? 'Hide map' : 'Show map'}
          </button>
        </div>
        {geoMessage && (
          <p role="status" className="text-sm text-slate-600">
            {geoMessage}
          </p>
        )}

        {showMap && (
          <div>
            <SosMap point={point} onPick={setPoint} className="h-56 sm:h-64" label="Click the map to place the incident pin" />
            <p className="mt-1 text-sm text-slate-600">
              Optional. Click the map to place or move the pin. The address above is what matters most.
            </p>
          </div>
        )}

        <div className="grid grid-cols-2 gap-3">
          <div>
            <label className="label" htmlFor="sos-lat">
              Latitude
            </label>
            <input
              id="sos-lat"
              className="input"
              inputMode="decimal"
              value={form.latitude}
              onChange={set('latitude')}
              placeholder="23.81030"
              {...invalid('latitude')}
            />
            {fieldError('latitude')}
          </div>
          <div>
            <label className="label" htmlFor="sos-lng">
              Longitude
            </label>
            <input
              id="sos-lng"
              className="input"
              inputMode="decimal"
              value={form.longitude}
              onChange={set('longitude')}
              placeholder="90.41250"
              {...invalid('longitude')}
            />
            {fieldError('longitude')}
          </div>
        </div>
      </fieldset>

      {/* 6. Contact */}
      <div className="grid gap-4 sm:grid-cols-2">
        <div>
          <label className="label" htmlFor="sos-phone">
            Contact phone *
          </label>
          <input
            id="sos-phone"
            type="tel"
            className="input"
            value={form.contactPhone}
            onChange={set('contactPhone')}
            maxLength={LIMITS.contactPhone}
            placeholder="+880 1711-111111"
            autoComplete="tel"
            required
            {...invalid('contactPhone')}
          />
          {fieldError('contactPhone')}
        </div>
        <div>
          <label className="label" htmlFor="sos-name">
            Contact name
          </label>
          <input
            id="sos-name"
            className="input"
            value={form.contactName}
            onChange={set('contactName')}
            maxLength={LIMITS.contactName}
            placeholder={user?.fullName || 'Your name'}
            autoComplete="name"
            {...invalid('contactName')}
          />
          {fieldError('contactName')}
          <p className="mt-1 text-sm text-slate-600">Leave empty to use your account name.</p>
        </div>
      </div>

      <div className="flex flex-col-reverse gap-2 border-t border-slate-100 pt-4 sm:flex-row sm:items-center sm:justify-between">
        <p className="text-sm text-slate-600">
          Pettis records your SOS; it does not call a vet for you. In a life-threatening emergency, call your vet now.
        </p>
        <Button type="submit" variant="danger" icon="siren" loading={saving} className="shrink-0">
          {editing ? 'Save changes' : 'Send SOS now'}
        </Button>
      </div>
    </form>
  );
}
