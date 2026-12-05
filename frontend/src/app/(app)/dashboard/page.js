'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import StatCard from '@/components/StatCard';
import PetCard from '@/components/PetCard';
import ScanAlertsPanel from '@/components/ScanAlertsPanel';
import NotificationCard from '@/components/NotificationCard';
import Spinner from '@/components/Spinner';

export default function DashboardPage() {
  const { user } = useAuth();
  const [pets, setPets] = useState([]);
  const [alerts, setAlerts] = useState([]);
  const [summary, setSummary] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    try {
      const [p, a, s] = await Promise.all([
        api('/api/pets'),
        api('/api/alerts?limit=10'),
        api('/api/dashboard/summary'),
      ]);
      setPets(p);
      setAlerts(a);
      setSummary(s);
      setError('');
    } catch (e) {
      setError(e.message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
    // Light polling so a fresh scan shows up without a manual refresh during the demo
    const id = setInterval(load, 10000);
    return () => clearInterval(id);
  }, [load]);

  async function handleDelete(pet) {
    if (!window.confirm(`Delete ${pet.name}'s Smart Pet ID? Its QR code will stop working.`)) return;
    try {
      await api(`/api/pets/${pet.id}`, { method: 'DELETE' });
      load();
    } catch (e) {
      setError(e.message);
    }
  }

  async function handleStatus(alert, status) {
    try {
      await api(`/api/alerts/${alert.id}/status`, { method: 'PATCH', body: { status } });
      load();
    } catch (e) {
      setError(e.message);
    }
  }

  if (loading) return <Spinner />;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <span className="badge bg-brand-50 text-brand-700">Module 1 • Pet Identity</span>
          <h1 className="mt-2 text-3xl font-extrabold text-slate-900">Smart Pet ID &amp; Scan Alerts</h1>
          <p className="text-sm text-slate-500">
            Hi {user.fullName.split(' ')[0]}! Every time a QR tag is scanned, you get an instant alert.
          </p>
        </div>
        <Link href="/pets/new" className="btn-primary">
          + Create Pet ID
        </Link>
      </div>

      {error && <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}

      <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        <StatCard icon="🐾" label="Pets with Smart ID" value={summary?.petCount ?? 0} />
        <StatCard icon="📷" label="Scans this month" value={summary?.scansThisMonth ?? 0} />
        <StatCard icon="🔔" label="Unseen alerts" value={summary?.newAlerts ?? 0} badge={summary?.newAlerts ? 'NEW' : null} />
        <StatCard icon="📲" label="ntfy alerts" value={summary?.notificationsActive ? 'Active' : 'Off'} />
      </div>

      <div className="grid gap-5 lg:grid-cols-[1fr_380px]">
        <section>
          <h2 className="mb-3 text-lg font-extrabold text-slate-900">My Pet IDs</h2>
          {pets.length === 0 ? (
            <div className="card flex flex-col items-center gap-3 p-10 text-center">
              <span className="text-5xl">🐕</span>
              <h3 className="text-lg font-bold text-slate-800">No pets yet</h3>
              <p className="max-w-sm text-sm text-slate-500">
                Create your first Smart Pet ID to get a unique QR code you can attach to your pet&apos;s collar.
              </p>
              <Link href="/pets/new" className="btn-primary">
                + Create Pet ID
              </Link>
            </div>
          ) : (
            <div className="space-y-4">
              {pets.map((pet) => (
                <PetCard key={pet.id} pet={pet} onDelete={handleDelete} />
              ))}
            </div>
          )}
        </section>

        <div className="space-y-4">
          <ScanAlertsPanel alerts={alerts} onStatus={handleStatus} />
          <NotificationCard user={user} />
        </div>
      </div>
    </div>
  );
}
