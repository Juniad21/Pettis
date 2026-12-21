// Ask for blood.
// Feature: Blood Donors.
'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import Button from '@/components/ui/Button';
import Field from '@/components/ui/Field';
import OptionCards from '@/components/ui/OptionCards';
import { optionsOf } from '@/features/rescue/utils/rescueFormat';
import { useAuth } from '@/lib/AuthContext';
import { localDateTimeNow } from '@/lib/careFormat';
import {
  BLOOD_DISCLAIMER,
  BLOOD_SPECIES,
  BLOOD_TYPES,
  URGENCY,
  bloodSpeciesOf,
  localToIso,
  numberOrNull,
} from '@/features/rescue/utils/rescueFormat';
import { Disclaimer, ErrorBanner, FieldError, ModuleHeader } from '@/components/ui/CareUi';
import { LocationButton } from '@/features/rescue/components/RescueUi';
import WithTips from '@/components/ui/WithTips';

export default function NewBloodRequestPage() {
  const { user } = useAuth();
  const router = useRouter();
  const [pets, setPets] = useState([]);
  const [form, setForm] = useState({
    patientPetId: '',
    species: 'DOG',
    bloodTypeNeeded: 'ANY',
    urgency: 'URGENT',
    clinicName: '',
    city: '',
    area: '',
    lat: null,
    lng: null,
    neededBy: '',
    unitsNeeded: '1',
    contactPhone: user?.phone || '',
    note: '',
  });
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    let cancelled = false;
    api('/api/pets')
      .then((list) => !cancelled && setPets((list || []).filter((p) => bloodSpeciesOf(p.species))))
      .catch(() => {});
    return () => {
      cancelled = true;
    };
  }, []);

  const set = (key) => (e) => {
    const value = e.target.value;
    setForm((f) => {
      const next = { ...f, [key]: value };
      if (key === 'species') next.bloodTypeNeeded = 'ANY';
      if (key === 'patientPetId' && value) {
        const p = pets.find((x) => String(x.id) === value);
        const s = bloodSpeciesOf(p?.species);
        if (s && s !== f.species) {
          next.species = s;
          next.bloodTypeNeeded = 'ANY';
        }
      }
      return next;
    });
  };

  const pick = (key) => (value) => set(key)({ target: { value } });

  async function submit(e) {
    e.preventDefault();
    setSaving(true);
    setError('');
    setFieldErrors({});
    try {
      await api('/api/blood/requests', {
        method: 'POST',
        body: {
          patientPetId: numberOrNull(form.patientPetId),
          species: form.species,
          bloodTypeNeeded: form.bloodTypeNeeded,
          urgency: form.urgency,
          clinicName: form.clinicName,
          city: form.city,
          area: form.area,
          lat: form.lat,
          lng: form.lng,
          neededBy: localToIso(form.neededBy),
          unitsNeeded: numberOrNull(form.unitsNeeded),
          contactPhone: form.contactPhone,
          note: form.note,
        },
      });
      router.push('/blood/requests');
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
      setSaving(false);
    }
  }

  return (
    <WithTips topic="blood">
      <ModuleHeader icon="drop-of-blood" tone="red" title="Ask for blood for a pet" subtitle="Compatible donors nearby are notified as soon as you post.">
        <Link href="/blood/requests" className="btn-outline">
          ← My requests
        </Link>
      </ModuleHeader>
      <Disclaimer>{BLOOD_DISCLAIMER}</Disclaimer>

      <form onSubmit={submit} className="card space-y-6 p-5 sm:p-6">
        <OptionCards
          legend="How urgent is it?"
          options={optionsOf(URGENCY)}
          value={form.urgency}
          onChange={pick('urgency')}
          columns={3}
          required
          error={fieldErrors.urgency}
        />
        {pets.length > 0 && (
          <OptionCards
            legend="Which pet needs blood?"
            options={[
              ...pets.map((p) => ({ value: String(p.id), label: p.name, hint: p.species, icon: bloodSpeciesOf(p.species) === 'CAT' ? 'cat' : 'dog' })),
              { value: '', label: 'Another pet', hint: 'Not in my list', icon: 'paw' },
            ]}
            value={String(form.patientPetId)}
            onChange={pick('patientPetId')}
            columns={3}
            error={fieldErrors.patientPetId}
          />
        )}
        <OptionCards
          legend="What animal is it?"
          options={BLOOD_SPECIES}
          value={form.species}
          onChange={pick('species')}
          columns={2}
          error={fieldErrors.species}
        />
        <OptionCards
          legend="Blood type needed"
          options={[
            { value: 'ANY', label: 'Not known yet', hint: 'The vet will test it' },
            ...BLOOD_TYPES[form.species].filter((t) => t.value !== 'UNKNOWN').map((t) => ({ ...t, icon: 'drop-of-blood' })),
          ]}
          value={form.bloodTypeNeeded}
          onChange={pick('bloodTypeNeeded')}
          columns={2}
          error={fieldErrors.bloodTypeNeeded}
        />
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Clinic or hospital" required error={fieldErrors.clinicName} className="sm:col-span-2">
            <input className="input" value={form.clinicName} onChange={set('clinicName')} maxLength={120} placeholder="Central Vet Hospital" />
          </Field>
          <Field label="City" required error={fieldErrors.city}>
            <input className="input" value={form.city} onChange={set('city')} maxLength={80} placeholder="Dhaka" />
          </Field>
          <Field label="Area" error={fieldErrors.area} hint="Optional">
            <input className="input" value={form.area} onChange={set('area')} maxLength={80} placeholder="Gulshan" />
          </Field>
          <Field label="Needed by" required error={fieldErrors.neededBy} hint="For example tomorrow, 10:00 AM.">
            <input className="input" type="datetime-local" min={localDateTimeNow()} value={form.neededBy} onChange={set('neededBy')} />
          </Field>
          <Field label="Units needed" error={fieldErrors.unitsNeeded} hint="Ask your vet. Usually 1.">
            <input className="input" type="number" min={1} max={5} value={form.unitsNeeded} onChange={set('unitsNeeded')} />
          </Field>
          <Field label="Contact phone" required error={fieldErrors.contactPhone} hint="Only donors you accept can see it.">
            <input className="input" type="tel" value={form.contactPhone} onChange={set('contactPhone')} minLength={6} maxLength={20} placeholder="+880 1712-345678" />
          </Field>
          <div className="flex items-end">
            <LocationButton
              located={form.lat !== null}
              label="Use my location (nearest donors first)"
              onLocated={({ lat, lng }) => setForm((f) => ({ ...f, lat, lng }))}
            />
          </div>
        </div>
        <div>
          <label className="label" htmlFor="br-note">
            Note (optional)
          </label>
          <textarea id="br-note" className="input" rows={3} value={form.note} onChange={set('note')} maxLength={400} placeholder="What happened, and anything donors should know." />
          <FieldError errors={fieldErrors} name="note" />
        </div>
        <ErrorBanner message={error} />
        <Button type="submit" variant="danger" icon="drop-of-blood" full loading={saving}>
          Ask donors now
        </Button>
      </form>
    </WithTips>
  );
}
