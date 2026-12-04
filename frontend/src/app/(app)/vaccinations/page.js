'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import VaccinationCard from '@/components/VaccinationCard';
import UpcomingReminderCard from '@/components/UpcomingReminderCard';
import EmailStatusCard from '@/components/EmailStatusCard';
import Spinner from '@/components/Spinner';

export default function VaccinationsPage() {
  const { user } = useAuth();
  const [pets, setPets] = useState([]);
  const [petId, setPetId] = useState('');
  const [records, setRecords] = useState([]);
  const [upcoming, setUpcoming] = useState([]);
  const [emailStatus, setEmailStatus] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  // Pets and email status do not depend on the filter, so load them once
  useEffect(() => {
    api('/api/pets')
      .then(setPets)
      .catch((e) => setError(e.message));
    api('/api/vaccinations/email-status')
      .then(setEmailStatus)
      .catch(() => setEmailStatus({ configured: false }));
  }, []);

  const load = useCallback(async () => {
    try {
      const query = petId ? `?petId=${petId}` : '';
      const [list, next] = await Promise.all([
        api(`/api/vaccinations${query}`),
        api('/api/vaccinations/upcoming?limit=50'),
      ]);
      setRecords(list);
      setUpcoming(next);
      setError('');
    } catch (e) {
      setError(e.message);
    } finally {
      setLoading(false);
    }
  }, [petId]);

  useEffect(() => {
    load();
  }, [load]);

  const visibleUpcoming = (petId ? upcoming.filter((u) => String(u.petId) === petId) : upcoming).slice(0, 5);
  const addHref = petId ? `/vaccinations/new?petId=${petId}` : '/vaccinations/new';

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <span className="badge bg-brand-50 text-brand-700">Module 1 · Pet Health</span>
          <h1 className="mt-2 text-3xl font-extrabold text-slate-900">Vaccination &amp; Reminders Dashboard</h1>
          <p className="text-sm text-slate-500">
            Hi {user.fullName.split(' ')[0]}! Track every dose and get an email before the next one is due.
          </p>
        </div>
        <Link href={addHref} className="btn-primary">
          + Add Vaccine Record
        </Link>
      </div>

      <div className="flex flex-wrap items-center gap-2">
        <label htmlFor="pet-filter" className="text-xs font-semibold text-slate-600">
          Showing
        </label>
        <select
          id="pet-filter"
          className="input !w-auto !py-2"
          value={petId}
          onChange={(e) => {
            setLoading(true);
            setPetId(e.target.value);
          }}
        >
          <option value="">All pets</option>
          {pets.map((p) => (
            <option key={p.id} value={String(p.id)}>
              {p.name}
            </option>
          ))}
        </select>
      </div>

      {error && <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}

      <div className="grid gap-5 lg:grid-cols-[360px_1fr]">
        <div className="space-y-4">
          <UpcomingReminderCard upcoming={visibleUpcoming} />
          <EmailStatusCard status={emailStatus} onRan={load} />
        </div>

        <section className="card p-5">
          <h2 className="text-lg font-extrabold text-slate-900">Vaccination History</h2>
          <p className="mb-4 text-xs text-slate-500">A clear record of every dose.</p>

          {loading ? (
            <Spinner />
          ) : records.length === 0 ? (
            <div className="flex flex-col items-center gap-3 rounded-xl border-2 border-dashed border-brand-100 px-4 py-10 text-center">
              <span className="text-5xl">💉</span>
              <h3 className="text-lg font-bold text-slate-800">No vaccination records yet</h3>
              <p className="max-w-sm text-sm text-slate-500">
                {pets.length === 0
                  ? 'Create a pet first, then add its vaccinations here.'
                  : 'Add the first dose to start the history and get reminders before the next one.'}
              </p>
              <Link href={pets.length === 0 ? '/pets/new' : addHref} className="btn-primary">
                {pets.length === 0 ? '+ Create Pet ID' : '+ Add first record'}
              </Link>
            </div>
          ) : (
            <div className="space-y-3">
              {records.map((r) => (
                <VaccinationCard key={r.id} record={r} />
              ))}
            </div>
          )}
        </section>
      </div>
    </div>
  );
}
