// A vet's own profile.
// Feature: Tele-Vet.
// FLOW: GET /api/vet/profile fills the form -> save -> PUT /api/vet/profile -> VetProfileService.update -> table vet_profiles.
// MODIFY: a new input has 3 places: EMPTY, toForm and a <Field> in the form. payload already sends the whole form.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import { EmptyState, ErrorBanner, FieldError, ModuleHeader, Stars, VerifiedBadge } from '@/components/ui/CareUi';
import Spinner from '@/components/ui/Spinner';
import Button from '@/components/ui/Button';

const EMPTY = {
  licenseNumber: '',
  clinicName: '',
  specialization: '',
  experienceYears: '',
  bio: '',
  consultationFee: '',
  languages: '',
  available: true,
};

function toForm(p) {
  return {
    licenseNumber: p.licenseNumber || '',
    clinicName: p.clinicName || '',
    specialization: p.specialization || '',
    experienceYears: p.experienceYears ?? '',
    bio: p.bio || '',
    consultationFee: p.consultationFee ?? '',
    languages: p.languages || '',
    available: p.available,
  };
}

export default function VetOwnProfilePage() {
  const { isVet } = useAuth();
  const [profile, setProfile] = useState(null);
  const [form, setForm] = useState(EMPTY);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);
  const [fieldErrors, setFieldErrors] = useState({});
  const [saveError, setSaveError] = useState('');
  const [saved, setSaved] = useState(false);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (!isVet) {
      setLoading(false);
      return undefined;
    }
    let cancelled = false;
    setLoading(true);
    api('/api/vet/profile')
      .then((p) => {
        if (cancelled) return;
        setProfile(p);
        setForm(toForm(p));
        setError('');
      })
      .catch((e) => !cancelled && setError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [isVet, reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);
  const set = (key) => (e) => {
    setSaved(false);
    setForm((f) => ({ ...f, [key]: e.target.value }));
  };

  async function save(body, onFail) {
    setSaving(true);
    setSaveError('');
    setFieldErrors({});
    setSaved(false);
    try {
      const p = await api('/api/vet/profile', { method: 'PUT', body });
      setProfile(p);
      setForm(toForm(p));
      setSaved(true);
    } catch (e) {
      onFail?.();
      setSaveError(e.message);
      setFieldErrors(e.fieldErrors || {});
    } finally {
      setSaving(false);
    }
  }

  function payload(f) {
    return {
      ...f,
      experienceYears: f.experienceYears === '' ? null : Number(f.experienceYears),
      consultationFee: f.consultationFee === '' ? null : Number(f.consultationFee),
    };
  }

  function submit(e) {
    e.preventDefault();
    const errors = {};
    if (!form.licenseNumber.trim()) errors.licenseNumber = 'License number is required';
    if (!form.clinicName.trim()) errors.clinicName = 'Clinic name is required';
    if (Object.keys(errors).length) {
      setFieldErrors(errors);
      return;
    }
    save(payload(form));
  }

  // The availability switch saves right away (with the last saved profile, not unsaved edits)
  function toggleAvailable() {
    if (!profile) return;
    const available = !profile.available;
    setProfile((p) => ({ ...p, available })); // show it at once
    save(payload({ ...toForm(profile), available }), () => setProfile((p) => ({ ...p, available: !available })));
  }

  if (!isVet) {
    return (
      <EmptyState emoji="stethoscope" title="Vet accounts only">
        This page is for veterinarian accounts.{' '}
        <Link href="/vets" className="font-semibold text-brand-700 hover:underline">
          Find a vet
        </Link>
      </EmptyState>
    );
  }
  if (loading && !profile) return <Spinner />;
  if (error && !profile) return <ErrorBanner message={error} onRetry={reload} />;

  return (
    <div className="space-y-6">
      <ModuleHeader icon="stethoscope" tone="blue" title="My vet profile" subtitle="This is what pet owners see in the vet directory.">
        <Link href={`/vets/${profile.userId}`} className="btn-outline">
          View public profile
        </Link>
      </ModuleHeader>

      <section className="card flex flex-wrap items-center justify-between gap-4 p-5">
        <div className="flex items-center gap-3">
          <VerifiedBadge verified={profile.verified} />
          <Stars value={profile.averageRating} count={profile.ratingCount} />
        </div>
        <button
          type="button"
          onClick={toggleAvailable}
          disabled={saving}
          role="switch"
          aria-checked={profile.available}
          className={`flex min-h-[48px] items-center gap-3 rounded-full px-5 py-2 text-sm font-bold transition ${
            profile.available ? 'bg-mint-100 text-brand-800 ring-1 ring-mint-300' : 'bg-slate-100 text-slate-600'
          }`}
        >
          <span
            className={`relative inline-block h-5 w-9 rounded-full transition ${profile.available ? 'bg-brand-600' : 'bg-slate-300'}`}
            aria-hidden="true"
          >
            <span
              className={`absolute top-0.5 h-4 w-4 rounded-full bg-white shadow transition ${
                profile.available ? 'left-[1.15rem]' : 'left-0.5'
              }`}
            />
          </span>
          {profile.available ? 'Taking new consultations' : 'Not taking new consultations'}
        </button>
      </section>

      <form onSubmit={submit} className="card space-y-4 p-6" noValidate>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="License number" errors={fieldErrors} name="licenseNumber" hint="Changing it removes the Verified badge until it is checked again.">
            <input id="licenseNumber" className="input" maxLength={60} value={form.licenseNumber} onChange={set('licenseNumber')} />
          </Field>
          <Field label="Clinic name" errors={fieldErrors} name="clinicName">
            <input id="clinicName" className="input" maxLength={120} value={form.clinicName} onChange={set('clinicName')} />
          </Field>
          <Field label="Specialization" errors={fieldErrors} name="specialization">
            <input id="specialization" className="input" maxLength={80} value={form.specialization} onChange={set('specialization')} placeholder="Small animals, dermatology..." />
          </Field>
          <Field label="Years of experience" errors={fieldErrors} name="experienceYears">
            <input id="experienceYears" type="number" min={0} max={60} className="input" value={form.experienceYears} onChange={set('experienceYears')} />
          </Field>
          <Field label="Consultation fee (৳, display only)" errors={fieldErrors} name="consultationFee" hint="Pettis takes no payments.">
            <input id="consultationFee" type="number" min={0} step="0.01" className="input" value={form.consultationFee} onChange={set('consultationFee')} />
          </Field>
          {/* MODIFY: new input, copy this:
              <Field label="Clinic address" errors={fieldErrors} name="clinicAddress">
                <input id="clinicAddress" className="input" maxLength={200} value={form.clinicAddress} onChange={set('clinicAddress')} />
              </Field> */}
          <Field label="Languages" errors={fieldErrors} name="languages">
            <input id="languages" className="input" maxLength={120} value={form.languages} onChange={set('languages')} placeholder="Bangla, English" />
          </Field>
        </div>
        <Field label="About you" errors={fieldErrors} name="bio">
          <textarea id="bio" className="input min-h-[7rem]" maxLength={1000} value={form.bio} onChange={set('bio')} placeholder="Experience, approach, clinic hours..." />
          <p className="mt-1 text-right text-sm text-slate-600">{form.bio.length}/1000</p>
        </Field>
        {saveError && !Object.keys(fieldErrors).length && (
          <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{saveError}</p>
        )}
        {saved && <p className="rounded-lg bg-mint-100 px-3 py-2 text-sm text-brand-800">Profile saved.</p>}
        <Button type="submit" icon="check" loading={saving}>
          Save profile
        </Button>
      </form>
    </div>
  );
}

function Field({ label, name, errors, hint, children }) {
  return (
    <div>
      <label className="label" htmlFor={name}>
        {label}
      </label>
      {children}
      {hint && <p className="mt-1 text-sm text-slate-600">{hint}</p>}
      <FieldError errors={errors} name={name} />
    </div>
  );
}
