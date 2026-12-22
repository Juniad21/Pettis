// Register a pet as a donor.
// Feature: Blood Donors.
'use client';

import { useCallback, useEffect, useMemo, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import Field from '@/components/ui/Field';
import { confirmAction } from '@/components/ui/Modal';
import OptionCards from '@/components/ui/OptionCards';
import {
  BLOOD_DISCLAIMER,
  BLOOD_REQUEST_STATUS,
  BLOOD_TYPES,
  OFFER_STATUS,
  URGENCY,
  bloodSpeciesOf,
  bloodTypeLabel,
  eligibility,
  numberOrNull } from '@/features/rescue/utils/rescueFormat';
import { Disclaimer, EmptyState, ErrorBanner, FieldError, ModuleHeader } from '@/components/ui/CareUi';
import { Chip, LocationButton, SuccessBanner } from '@/features/rescue/components/RescueUi';
import PetAvatar from '@/components/ui/PetAvatar';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import DateTimeBadge from '@/components/ui/DateTimeBadge';

const EMPTY = {
  petId: '',
  bloodType: '',
  weightKg: '',
  ageYears: '',
  vaccinationUpToDate: false,
  healthyNoMedication: false,
  lastDonationDate: '',
  city: '',
  area: '',
  lat: null,
  lng: null,
  notes: '',
};

export default function BloodDonatePage() {
  const [donors, setDonors] = useState(null);
  const [pets, setPets] = useState([]);
  const [responses, setResponses] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);
  const [editing, setEditing] = useState(null);
  const [notice, setNotice] = useState('');

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    Promise.all([api('/api/blood/donors/mine'), api('/api/pets'), api('/api/blood/responses/mine')])
      .then(([d, p, r]) => {
        if (cancelled) return;
        setDonors(d || []);
        setPets(p || []);
        setResponses(r || []);
        setError('');
      })
      .catch((e) => !cancelled && setError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  const registeredPetIds = new Set((donors || []).map((d) => d.petId));
  const eligiblePets = pets.filter((p) => bloodSpeciesOf(p.species) && !registeredPetIds.has(p.id));

  async function act(path, method, body, message) {
    setNotice('');
    setError('');
    try {
      await api(path, { method, body });
      setNotice(message);
      reload();
    } catch (e) {
      setError(e.message);
    }
  }

  return (
    <div className="space-y-6">
      <ModuleHeader
        icon="drop-of-blood"
        tone="red"
        title="My donor pets"
        subtitle="Register your dog or cat as a blood donor and answer requests from owners who need help."
      >
        <Link href="/blood" className="btn-outline">
          Find donors
        </Link>
        <Link href="/blood/board" className="btn-outline">
          Open requests
        </Link>
      </ModuleHeader>

      <Disclaimer>{BLOOD_DISCLAIMER}</Disclaimer>
      <SuccessBanner message={notice} />
      <ErrorBanner message={error} onRetry={reload} />

      {loading && donors === null ? (
        <Spinner />
      ) : (
        <>
          <DonorForm
            key={editing ? `edit-${editing.id}` : 'new'}
            pets={editing ? pets : eligiblePets}
            editing={editing}
            onCancel={() => setEditing(null)}
            onSaved={(msg) => {
              setEditing(null);
              setNotice(msg);
              reload();
            }}
          />

          <section className="space-y-3">
            <h2 className="text-xl font-bold text-brand-900">Registered donors</h2>
            {donors && donors.length === 0 ? (
              <EmptyState emoji="drop-of-blood" title="No donor pets yet">
                Dogs aged 1-8 weighing 25 kg or more and cats aged 1-8 weighing 4 kg or more can usually donate.
              </EmptyState>
            ) : (
              <ul className="auto-grid auto-grid-wide">
                {(donors || []).map((d) => (
                  <li key={d.id} className="card space-y-3 p-4">
                    <div className="flex items-center gap-3">
                      <PetAvatar photoUrl={d.photoUrl} species={d.species} name={d.petName} size="h-14 w-14" />
                      <div className="min-w-0 flex-1">
                        <p className="font-bold text-slate-900">{d.petName}</p>
                        <p className="text-sm text-slate-600">
                          {bloodTypeLabel(d.bloodType)} · {d.weightKg} kg · {d.ageYears} yr ·{' '}
                          {[d.area, d.city].filter(Boolean).join(', ')}
                        </p>
                      </div>
                      {d.availableNow ? (
                        <span className="badge bg-mint-100 text-brand-800">Available</span>
                      ) : (
                        <span className="badge bg-slate-100 text-slate-600">Not available</span>
                      )}
                    </div>
                    <EligibilityBox result={d.eligibility} />
                    {d.lastDonationDate && (
                      <p className="text-sm text-slate-600">Last donation: <DateTimeBadge value={d.lastDonationDate} variant="text" dateOnly /></p>
                    )}
                    <div className="flex flex-wrap gap-2">
                      <label className="flex items-center gap-2 text-sm text-slate-700">
                        <input
                          type="checkbox"
                          role="switch"
                          checked={d.available}
                          onChange={(e) =>
                            act(`/api/blood/donors/${d.id}/availability`, 'PATCH', { available: e.target.checked },
                              e.target.checked ? `${d.petName} is available again.` : `${d.petName} is paused.`)
                          }
                          className="h-4 w-4 accent-brand-700"
                        />
                        Available to donate
                      </label>
                      <button
                        type="button"
                        className="btn-outline"
                        onClick={() =>
                          act(`/api/blood/donors/${d.id}/donated`, 'PATCH', {},
                            `Thank you! ${d.petName} is resting until the cooldown ends.`)
                        }
                      >
                        Mark donated today
                      </button>
                      <button type="button" className="btn-outline" onClick={() => setEditing(d)}>
                        Edit
                      </button>
                      <button
                        type="button"
                        className="btn-outline text-danger-700"
                        onClick={async () => {
                          if ((await confirmAction(`Remove ${d.petName} from the donor registry?`))) {
                            act(`/api/blood/donors/${d.id}`, 'DELETE', undefined, `${d.petName} was removed.`);
                          }
                        }}
                      >
                        Delete
                      </button>
                    </div>
                  </li>
                ))}
              </ul>
            )}
          </section>

          <section className="space-y-3">
            <h2 className="text-xl font-bold text-brand-900">Invitations and my offers</h2>
            {responses.length === 0 ? (
              <EmptyState emoji="mail-in" title="No invitations or offers yet">
                Owners who find your pet in the donor search can invite you. You can also answer{' '}
                <Link href="/blood/board" className="font-semibold text-brand-700 hover:underline">
                  open requests
                </Link>
                .
              </EmptyState>
            ) : (
              <ul className="space-y-3">
                {responses.map(({ response: x, request: r }) => (
                  <ResponseCard key={x.id} response={x} request={r} onAct={act} />
                ))}
              </ul>
            )}
          </section>
        </>
      )}
    </div>
  );
}

function ResponseCard({ response: x, request: r, onAct }) {
  const [message, setMessage] = useState('');
  const awaitingMe = x.invited && !x.confirmedByDonor && x.status === 'OFFERED';
  return (
    <li className="card space-y-2 p-4">
      <div className="flex flex-wrap items-center gap-2">
        <p className="font-semibold text-slate-900">
          {x.petName} → {r.clinicName}, {r.city}
        </p>
        <Chip meta={URGENCY} value={r.urgency} />
        <Chip meta={BLOOD_REQUEST_STATUS} value={r.status} />
        <Chip meta={OFFER_STATUS} value={x.status} />
        {awaitingMe && <span className="badge bg-mint-100 text-brand-700">Invitation</span>}
      </div>
      <p className="text-sm text-slate-600">
        Needs {bloodTypeLabel(r.bloodTypeNeeded)} for a {r.species === 'DOG' ? 'dog' : 'cat'} · {r.unitsNeeded} unit(s) ·
        by <DateTimeBadge value={r.neededBy} variant="text" /> · asked by {r.requesterFirstName}
      </p>
      {r.note && <p className="text-sm text-slate-600">“{r.note}”</p>}
      {x.status === 'ACCEPTED' && r.contactPhone && (
        <p className="rounded-lg bg-mint-100 px-3 py-2 text-sm text-brand-800">
          Accepted! Call {r.requesterFirstName} on <strong>{r.contactPhone}</strong> to arrange the visit to {r.clinicName}.
        </p>
      )}
      {awaitingMe && r.status === 'OPEN' && (
        <div className="space-y-2">
          <input
            className="input"
            value={message}
            onChange={(e) => setMessage(e.target.value)}
            maxLength={200}
            placeholder="Optional message, e.g. when you can bring your pet"
          />
          <div className="flex gap-2">
            <button
              type="button"
              className="btn-primary"
              onClick={() =>
                onAct(`/api/blood/requests/${r.id}/respond`, 'POST', { donorProfileId: x.donorProfileId, message },
                  'Thank you! The requester has been told you can help.')
              }
            >
              Yes, {x.petName} can help
            </button>
            <button
              type="button"
              className="btn-outline"
              onClick={() => onAct(`/api/blood/responses/${x.id}/withdraw`, 'PATCH', undefined, 'Invitation declined.')}
            >
              Not this time
            </button>
          </div>
        </div>
      )}
      {!awaitingMe && (x.status === 'OFFERED' || x.status === 'ACCEPTED') && (
        <button
          type="button"
          className="btn-outline"
          onClick={() => onAct(`/api/blood/responses/${x.id}/withdraw`, 'PATCH', undefined, 'Your offer was withdrawn.')}
        >
          Withdraw offer
        </button>
      )}
    </li>
  );
}

function EligibilityBox({ result }) {
  if (!result) return null;
  return result.eligible ? (
    <p className="rounded-lg bg-mint-100 px-3 py-2 text-sm text-brand-800"><Emoji name="check" decorative /> Meets the eligibility guide</p>
  ) : (
    <div className="rounded-lg bg-slate-50 px-3 py-2 text-sm text-slate-600">
      <p className="font-semibold">Not eligible right now</p>
      <ul className="list-disc pl-5 text-xs">
        {result.reasons.map((r) => (
          <li key={r}>{r}</li>
        ))}
      </ul>
    </div>
  );
}

function DonorForm({ pets, editing, onCancel, onSaved }) {
  const [form, setForm] = useState(() =>
    editing
      ? {
          ...EMPTY,
          petId: String(editing.petId),
          bloodType: editing.bloodType,
          weightKg: String(editing.weightKg),
          ageYears: String(editing.ageYears),
          vaccinationUpToDate: editing.vaccinationUpToDate,
          healthyNoMedication: editing.healthyNoMedication,
          lastDonationDate: editing.lastDonationDate || '',
          city: editing.city,
          area: editing.area || '',
          lat: editing.latitude,
          lng: editing.longitude,
          notes: editing.notes || '',
        }
      : { ...EMPTY, petId: pets[0] ? String(pets[0].id) : '', ageYears: pets[0]?.ageYears ?? '' }
  );
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  const pet = pets.find((p) => String(p.id) === form.petId);
  const species = editing ? editing.species : bloodSpeciesOf(pet?.species);
  const preview = useMemo(() => eligibility({ ...form, species }), [form, species]);

  const set = (key) => (e) => {
    const value = e.target.type === 'checkbox' ? e.target.checked : e.target.value;
    setForm((f) => {
      const next = { ...f, [key]: value };
      if (key === 'petId') {
        const p = pets.find((x) => String(x.id) === value);
        next.bloodType = '';
        next.ageYears = p?.ageYears ?? '';
      }
      return next;
    });
  };

  const pick = (key) => (value) => set(key)({ target: { value } });

  async function submit(e) {
    e.preventDefault();
    if (!form.bloodType) {
      setFieldErrors({ bloodType: 'Choose the blood type, or "Unknown"' });
      return;
    }
    setSaving(true);
    setError('');
    setFieldErrors({});
    const body = {
      petId: numberOrNull(form.petId),
      bloodType: form.bloodType,
      weightKg: numberOrNull(form.weightKg),
      ageYears: numberOrNull(form.ageYears),
      vaccinationUpToDate: form.vaccinationUpToDate,
      healthyNoMedication: form.healthyNoMedication,
      lastDonationDate: form.lastDonationDate || null,
      city: form.city,
      area: form.area,
      lat: form.lat,
      lng: form.lng,
      notes: form.notes,
    };
    try {
      if (editing) {
        await api(`/api/blood/donors/${editing.id}`, { method: 'PUT', body });
        onSaved(`${editing.petName}'s donor profile was updated.`);
      } else {
        await api('/api/blood/donors', { method: 'POST', body });
        onSaved(`${pet?.name || 'Your pet'} is now registered as a blood donor. Thank you!`);
      }
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
      setSaving(false);
    }
  }

  if (!editing && pets.length === 0) {
    return (
      <div className="card p-4 text-sm text-slate-600">
        All your dogs and cats are registered, or you have none yet.{' '}
        <Link href="/dashboard" className="font-semibold text-brand-700 hover:underline">
          Add a pet
        </Link>{' '}
        to register it as a donor. Only dogs and cats can donate.
      </div>
    );
  }

  return (
    <form onSubmit={submit} className="card space-y-5 p-5">
      <h2 className="section-title">{editing ? `Edit ${editing.petName}` : 'Register a donor pet'}</h2>
      <OptionCards
        legend="Which pet?"
        options={pets.map((p) => ({ value: String(p.id), label: p.name, hint: p.species, icon: bloodSpeciesOf(p.species) === 'CAT' ? 'cat' : 'dog' }))}
        value={String(form.petId)}
        onChange={pick('petId')}
        disabled={!!editing}
        columns={4}
        error={fieldErrors.petId}
      />
      <OptionCards
        legend="Blood type"
        hint="Not sure? Choose Unknown. A vet always checks before a transfusion."
        options={(BLOOD_TYPES[species] || []).map((t) => ({ ...t, icon: 'drop-of-blood' }))}
        value={form.bloodType}
        onChange={pick('bloodType')}
        columns={4}
        required
        error={fieldErrors.bloodType}
      />
      <div className="auto-grid">
        <Field label="Weight in kg" required error={fieldErrors.weightKg}>
          <input className="input" type="number" step="0.1" min={0.5} max={150} value={form.weightKg} onChange={set('weightKg')} placeholder="28" />
        </Field>
        <Field label="Age in years" required error={fieldErrors.ageYears}>
          <input className="input" type="number" min={0} max={30} value={form.ageYears} onChange={set('ageYears')} placeholder="3" />
        </Field>
        <Field label="Last donation" error={fieldErrors.lastDonationDate} hint="Leave empty if this is the first time.">
          <input className="input" type="date" value={form.lastDonationDate} onChange={set('lastDonationDate')} />
        </Field>
        <Field label="City" required error={fieldErrors.city}>
          <input className="input" value={form.city} onChange={set('city')} placeholder="Dhaka" maxLength={80} />
        </Field>
        <Field label="Area" error={fieldErrors.area} hint="People see this when they search.">
          <input className="input" value={form.area} onChange={set('area')} placeholder="Dhanmondi" maxLength={80} />
        </Field>
      </div>
      <OptionCards
        legend="Please confirm"
        options={[
          { value: 'vaccinationUpToDate', label: 'Vaccinations are up to date', icon: 'syringe' },
          { value: 'healthyNoMedication', label: 'Healthy and takes no medicine', icon: 'heart' },
        ]}
        value={['vaccinationUpToDate', 'healthyNoMedication'].filter((k) => form[k])}
        onChange={(list) =>
          setForm((f) => ({
            ...f,
            vaccinationUpToDate: list.includes('vaccinationUpToDate'),
            healthyNoMedication: list.includes('healthyNoMedication'),
          }))
        }
        columns={2}
        multiple
      />
      <div className="flex flex-wrap items-start gap-3">
        <LocationButton
          located={form.lat !== null && form.lat !== undefined}
          label="Add my location (for distance)"
          onLocated={({ lat, lng }) => setForm((f) => ({ ...f, lat, lng }))}
        />
        <p className="text-sm text-slate-600">Others only see your area and a rounded location, never your address.</p>
        <FieldError errors={fieldErrors} name="lat" />
      </div>
      <div>
        <label className="label" htmlFor="bd-notes">
          Notes (optional)
        </label>
        <textarea id="bd-notes" className="input" rows={2} value={form.notes} onChange={set('notes')} maxLength={300} placeholder="Calm at the vet, best on weekday mornings..." />
        <FieldError errors={fieldErrors} name="notes" />
      </div>
      <div>
        <p className="label">Can this pet donate? (a guide only)</p>
        <EligibilityBox result={preview} />
      </div>
      <ErrorBanner message={error} />
      <div className="flex justify-end gap-2">
        {editing && (
          <button type="button" className="btn-outline" onClick={onCancel}>
            Cancel
          </button>
        )}
        <button type="submit" className="btn-primary" disabled={saving}>
          {saving ? 'Saving...' : editing ? 'Save changes' : 'Register donor'}
        </button>
      </div>
    </form>
  );
}
