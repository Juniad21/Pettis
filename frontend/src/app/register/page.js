'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useAuth } from '@/lib/AuthContext';
import AuthShell from '@/components/AuthShell';

export default function RegisterPage() {
  const { user, loading, register } = useAuth();
  const router = useRouter();
  const [form, setForm] = useState({ fullName: '', email: '', phone: '', password: '' });
  const [isVetAccount, setIsVetAccount] = useState(false);
  const [vet, setVet] = useState({ licenseNumber: '', clinicName: '', specialization: '', experienceYears: '' });
  const [isProviderAccount, setIsProviderAccount] = useState(false);
  const [provider, setProvider] = useState({ providerType: '', businessName: '', city: '', address: '' });
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    if (!loading && user) router.replace('/dashboard');
  }, [user, loading, router]);

  const set = (key) => (e) => setForm((f) => ({ ...f, [key]: e.target.value }));
  const setV = (key) => (e) => setVet((v) => ({ ...v, [key]: e.target.value }));
  const setP = (key) => (e) => setProvider((p) => ({ ...p, [key]: e.target.value }));

  function toggleVet(checked) {
    setIsVetAccount(checked);
    if (checked) setIsProviderAccount(false);
  }

  function toggleProvider(checked) {
    setIsProviderAccount(checked);
    if (checked) setIsVetAccount(false);
  }

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');
    setFieldErrors({});
    setSubmitting(true);
    try {
      await register(
        isVetAccount
          ? {
              ...form,
              accountType: 'VET',
              licenseNumber: vet.licenseNumber,
              clinicName: vet.clinicName,
              specialization: vet.specialization,
              experienceYears: vet.experienceYears === '' ? null : Number(vet.experienceYears),
            }
          : isProviderAccount
            ? {
                ...form,
                accountType: 'PROVIDER',
                providerType: provider.providerType,
                businessName: provider.businessName,
                city: provider.city,
                address: provider.address,
              }
            : form
      );
      router.replace(isVetAccount ? '/vet/dashboard' : isProviderAccount ? '/provider/dashboard' : '/dashboard');
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
      setSubmitting(false);
    }
  }

  const fe = (k) => (fieldErrors[k] ? <p className="mt-1 text-[11px] text-red-600">{fieldErrors[k]}</p> : null);

  return (
    <AuthShell
      title="Create your account"
      subtitle="Start protecting your pets in a minute."
      footer={
        <>
          Already have an account?{' '}
          <Link href="/login" className="font-semibold text-brand-700 hover:underline">
            Log in
          </Link>
        </>
      }
    >
      <form onSubmit={handleSubmit} className="space-y-4">
        <div>
          <label className="label">Full name</label>
          <input className="input" value={form.fullName} onChange={set('fullName')} placeholder="H.M. Junaid Rahman" required />
          {fe('fullName')}
        </div>
        <div>
          <label className="label">Email</label>
          <input className="input" type="email" value={form.email} onChange={set('email')} placeholder="you@example.com" required />
          {fe('email')}
        </div>
        <div>
          <label className="label">Phone (optional)</label>
          <input className="input" value={form.phone} onChange={set('phone')} placeholder="+880 1712-345678" />
        </div>
        <div>
          <label className="label">Password</label>
          <input className="input" type="password" value={form.password} onChange={set('password')} placeholder="At least 6 characters" minLength={6} required />
          {fe('password')}
        </div>
        <div className="rounded-xl border border-slate-200 bg-slate-50/60 p-3">
          <label className="flex cursor-pointer items-center justify-between gap-3">
            <span>
              <span className="block text-sm font-semibold text-slate-800">I am a veterinarian</span>
              <span className="block text-[11px] text-slate-500">Offer online consultations to pet owners.</span>
            </span>
            <input
              type="checkbox"
              role="switch"
              aria-checked={isVetAccount}
              checked={isVetAccount}
              onChange={(e) => toggleVet(e.target.checked)}
              className="h-5 w-5 accent-brand-700"
            />
          </label>
          {isVetAccount && (
            <div className="mt-3 space-y-3">
              <div>
                <label className="label">License number</label>
                <input className="input" value={vet.licenseNumber} onChange={setV('licenseNumber')} placeholder="BVC-12345" maxLength={60} required />
                {fe('licenseNumber')}
              </div>
              <div>
                <label className="label">Clinic name</label>
                <input className="input" value={vet.clinicName} onChange={setV('clinicName')} placeholder="Paws & Claws Clinic" maxLength={120} required />
                {fe('clinicName')}
              </div>
              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="label">Specialization</label>
                  <input className="input" value={vet.specialization} onChange={setV('specialization')} placeholder="Small animals" maxLength={80} />
                  {fe('specialization')}
                </div>
                <div>
                  <label className="label">Years of experience</label>
                  <input className="input" type="number" min={0} max={60} value={vet.experienceYears} onChange={setV('experienceYears')} placeholder="5" />
                  {fe('experienceYears')}
                </div>
              </div>
            </div>
          )}
        </div>
        <div className="rounded-xl border border-slate-200 bg-slate-50/60 p-3">
          <label className="flex cursor-pointer items-center justify-between gap-3">
            <span>
              <span className="block text-sm font-semibold text-slate-800">I am a service provider</span>
              <span className="block text-[11px] text-slate-500">
                Vet clinic, grooming, training or pet transport business.
              </span>
            </span>
            <input
              type="checkbox"
              role="switch"
              aria-checked={isProviderAccount}
              checked={isProviderAccount}
              onChange={(e) => toggleProvider(e.target.checked)}
              className="h-5 w-5 accent-brand-700"
            />
          </label>
          {isProviderAccount && (
            <div className="mt-3 space-y-3">
              <div>
                <label className="label">What do you provide?</label>
                <select className="input" value={provider.providerType} onChange={setP('providerType')} required>
                  <option value="">Choose a service type</option>
                  <option value="VET_CLINIC">Vet clinic</option>
                  <option value="GROOMING">Grooming</option>
                  <option value="TRAINING">Training</option>
                  <option value="TRANSPORT">Pet transport</option>
                </select>
                {fe('providerType')}
              </div>
              <div>
                <label className="label">Business name</label>
                <input className="input" value={provider.businessName} onChange={setP('businessName')} placeholder="Happy Tails Grooming" maxLength={120} required />
                {fe('businessName')}
              </div>
              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="label">City</label>
                  <input className="input" value={provider.city} onChange={setP('city')} placeholder="Dhaka" maxLength={80} required />
                  {fe('city')}
                </div>
                <div>
                  <label className="label">Address (optional)</label>
                  <input className="input" value={provider.address} onChange={setP('address')} placeholder="Road 5, Dhanmondi" maxLength={250} />
                  {fe('address')}
                </div>
              </div>
              <p className="text-[11px] text-slate-500">The phone number above is shown to customers as your business phone.</p>
            </div>
          )}
        </div>
        {error &&<p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}
        <button type="submit" disabled={submitting} className="btn-primary w-full">
          {submitting ? 'Creating account...' : 'Create account'}
        </button>
      </form>
    </AuthShell>
  );
}
