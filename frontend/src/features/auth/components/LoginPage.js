// Login page.
// Feature: Accounts and login.
'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useAuth } from '@/lib/AuthContext';
import AuthShell from '@/features/auth/components/AuthShell';
import { homeFor } from '@/components/navItems';
import Button from '@/components/ui/Button';
import Field from '@/components/ui/Field';

export default function LoginPage() {
  const { user, loading, login } = useAuth();
  const router = useRouter();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  // Also runs right after a successful login, when the user is set
  useEffect(() => {
    if (!loading && user) router.replace(homeFor(user));
  }, [user, loading, router]);

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');
    setSubmitting(true);
    try {
      await login(email, password);
    } catch (err) {
      setError(err.message);
      setSubmitting(false);
    }
  }

  return (
    <AuthShell
      title="Welcome back"
      subtitle="Log in to take care of your pets."
      footer={
        <>
          New to Pettis?{' '}
          <Link href="/register" className="font-bold text-brand-700 underline">
            Create an account
          </Link>
        </>
      }
    >
      <form onSubmit={handleSubmit} className="space-y-5">
        <Field label="Email">
          <input className="input" type="email" autoComplete="email" value={email} onChange={(e) => setEmail(e.target.value)} placeholder="you@example.com" required />
        </Field>
        <Field label="Password">
          <input className="input" type="password" autoComplete="current-password" value={password} onChange={(e) => setPassword(e.target.value)} required />
        </Field>
        {error && <p role="alert" className="rounded-xl bg-danger-50 px-4 py-3 font-medium text-danger-700">{error}</p>}
        <Button type="submit" variant="accent" icon="paw" full loading={submitting}>
          Log in
        </Button>
      </form>
    </AuthShell>
  );
}
