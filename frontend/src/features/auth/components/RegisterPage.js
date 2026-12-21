// Register page with the account type choice.
// Feature: Accounts and login.
'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useAuth } from '@/lib/AuthContext';
import { VOLUNTEER_SKILLS } from '@/features/rescue/utils/rescueFormat';
import { PROVIDER_TYPES } from '@/features/bookings/utils/serviceFormat';
import AuthShell from '@/features/auth/components/AuthShell';
import { homeFor } from '@/components/navItems';
import Button from '@/components/ui/Button';
import Field from '@/components/ui/Field';
import OptionCards from '@/components/ui/OptionCards';

const ACCOUNTS = [
  { value: 'OWNER', label: 'Pet owner', hint: 'I have a pet, or I want one', icon: 'dog' },
  { value: 'VET', label: 'Vet', hint: 'I answer pet owners online', icon: 'stethoscope' },
  { value: 'PROVIDER', label: 'Service provider', hint: 'Clinic, grooming, training or rides', icon: 'scissors' },
  { value: 'VOLUNTEER', label: 'Volunteer', hint: 'I help animals in need', icon: 'raised-hand' },
];

export default function RegisterPage() {
  const { user, loading, register } = useAuth();
  const router = useRouter();
  const [account, setAccount] = useState('OWNER');
  const [form, setForm] = useState({ fullName: '', email: '', phone: '', password: '' });
  const [vet, setVet] = useState({ licenseNumber: '', clinicName: '', specialization: '', experienceYears: '' });
  const [provider, setProvider] = useState({ providerType: '', businessName: '', city: '', address: '' });
  const [volunteer, setVolunteer] = useState({ city: '', area: '', skills: [], hasVehicle: false, canFoster: false });
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [submitting, setSubmitting] = useState(false);

  // Also runs right after the account is created, when the user is set
  useEffect(() => {
    if (!loading && user) router.replace(homeFor(user));
  }, [user, loading, router]);

  const set = (update) => (key) => (e) => update((f) => ({ ...f, [key]: e.target.value }));
  const setF = set(setForm);
  const setV = set(setVet);
  const setP = set(setProvider);
  const setVol = set(setVolunteer);

  function body() {
    if (account === 'VET') {
      return { ...form, accountType: 'VET', ...vet, experienceYears: vet.experienceYears === '' ? null : Number(vet.experienceYears) };
    }
    if (account === 'PROVIDER') return { ...form, accountType: 'PROVIDER', ...provider };
    if (account === 'VOLUNTEER') return { ...form, accountType: 'VOLUNTEER', ...volunteer };
    return form;
  }

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');
    setFieldErrors({});
    setSubmitting(true);
    try {
      await register(body());
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
      setSubmitting(false);
    }
  }

  const fe = fieldErrors;

  return (
    <AuthShell
      wide
      title="Create your account"
      subtitle="It takes one minute, and it is free."
      footer={
        <>
          Already have an account?{' '}
          <Link href="/login" className="font-bold text-brand-700 underline">
            Log in
          </Link>
        </>
      }
    >
      <form onSubmit={handleSubmit} className="space-y-6">
        <OptionCards legend="Who are you?" options={ACCOUNTS} value={account} onChange={setAccount} columns={2} required />

        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Full name" required error={fe.fullName}>
            <input className="input" autoComplete="name" value={form.fullName} onChange={setF('fullName')} placeholder="Nusrat Jahan" />
          </Field>
          <Field label="Phone" error={fe.phone} hint="Optional">
            <input className="input" type="tel" autoComplete="tel" value={form.phone} onChange={setF('phone')} placeholder="+880 1712-345678" />
          </Field>
          <Field label="Email" required error={fe.email}>
            <input className="input" type="email" autoComplete="email" value={form.email} onChange={setF('email')} placeholder="you@example.com" />
          </Field>
          <Field label="Password" required error={fe.password} hint="At least 6 characters.">
            <input className="input" type="password" autoComplete="new-password" value={form.password} onChange={setF('password')} minLength={6} />
          </Field>
        </div>

        {account === 'VET' && (
          <div className="grid gap-4 rounded-2xl bg-mint-50 p-4 sm:grid-cols-2">
            <Field label="License number" required error={fe.licenseNumber}>
              <input className="input" value={vet.licenseNumber} onChange={setV('licenseNumber')} placeholder="BVC-12345" maxLength={60} />
            </Field>
            <Field label="Clinic name" required error={fe.clinicName}>
              <input className="input" value={vet.clinicName} onChange={setV('clinicName')} placeholder="Dhanmondi Pet Clinic" maxLength={120} />
            </Field>
            <Field label="What do you treat most?" error={fe.specialization}>
              <input className="input" value={vet.specialization} onChange={setV('specialization')} placeholder="Small animals" maxLength={80} />
            </Field>
            <Field label="Years of experience" error={fe.experienceYears}>
              <input className="input" type="number" min={0} max={60} value={vet.experienceYears} onChange={setV('experienceYears')} placeholder="5" />
            </Field>
          </div>
        )}

        {account === 'PROVIDER' && (
          <div className="space-y-4 rounded-2xl bg-mint-50 p-4">
            <OptionCards
              legend="What do you offer?"
              options={PROVIDER_TYPES}
              value={provider.providerType}
              onChange={(providerType) => setProvider((p) => ({ ...p, providerType }))}
              columns={2}
              required
              error={fe.providerType}
            />
            <div className="grid gap-4 sm:grid-cols-2">
              <Field label="Business name" required error={fe.businessName} className="sm:col-span-2">
                <input className="input" value={provider.businessName} onChange={setP('businessName')} placeholder="Happy Tails Grooming" maxLength={120} />
              </Field>
              <Field label="City" required error={fe.city}>
                <input className="input" value={provider.city} onChange={setP('city')} placeholder="Dhaka" maxLength={80} />
              </Field>
              <Field label="Address" error={fe.address} hint="Optional">
                <input className="input" value={provider.address} onChange={setP('address')} placeholder="Road 5, Dhanmondi" maxLength={250} />
              </Field>
            </div>
            <p className="hint">Customers see the phone number above.</p>
          </div>
        )}

        {account === 'VOLUNTEER' && (
          <div className="space-y-4 rounded-2xl bg-mint-50 p-4">
            <div className="grid gap-4 sm:grid-cols-2">
              <Field label="City" required error={fe.city}>
                <input className="input" value={volunteer.city} onChange={setVol('city')} placeholder="Dhaka" maxLength={80} />
              </Field>
              <Field label="Area" error={fe.area} hint="Optional">
                <input className="input" value={volunteer.area} onChange={setVol('area')} placeholder="Mirpur" maxLength={80} />
              </Field>
            </div>
            <OptionCards
              legend="What can you help with?"
              hint="Choose as many as you like."
              options={VOLUNTEER_SKILLS}
              value={volunteer.skills}
              onChange={(skills) => setVolunteer((v) => ({ ...v, skills }))}
              columns={2}
              multiple
              compact
              error={fe.skills}
            />
            <OptionCards
              legend="Do you also have"
              options={[
                { value: 'hasVehicle', label: 'A vehicle', icon: 'car' },
                { value: 'canFoster', label: 'Room for a foster pet', icon: 'house' },
              ]}
              value={['hasVehicle', 'canFoster'].filter((k) => volunteer[k])}
              onChange={(list) => setVolunteer((v) => ({ ...v, hasVehicle: list.includes('hasVehicle'), canFoster: list.includes('canFoster') }))}
              columns={2}
              multiple
              compact
            />
            <p className="hint">Your phone number stays private. Only the people you help can see it.</p>
          </div>
        )}

        {error && <p role="alert" className="rounded-xl bg-danger-50 px-4 py-3 font-medium text-danger-700">{error}</p>}
        <Button type="submit" variant="accent" icon="paw" full loading={submitting}>
          Create my account
        </Button>
      </form>
    </AuthShell>
  );
}
