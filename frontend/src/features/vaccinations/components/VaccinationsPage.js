// All vaccines of the owner's pets.
// Feature: Vaccinations and reminders.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import ModuleTiles from '@/components/ModuleTiles';
import PageHeader from '@/components/ui/PageHeader';
import { useAuth } from '@/lib/AuthContext';
import VaccinationCard from '@/features/vaccinations/components/VaccinationCard';
import VaccineTimeline from '@/features/vaccinations/components/VaccineTimeline';
import UpcomingReminderCard from '@/features/vaccinations/components/UpcomingReminderCard';
import EmailStatusCard from '@/features/vaccinations/components/EmailStatusCard';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import OptionCards from '@/components/ui/OptionCards';
import { speciesEmoji } from '@/lib/media';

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
      <PageHeader
        icon="syringe"
        title="Vaccinations"
        subtitle={`Hi ${user.fullName.split(' ')[0]}! Save every dose. We email you before the next one is due.`}
        action={{ label: 'Add a vaccine', href: addHref, icon: 'plus' }}
      />

      <ModuleTiles of="vaccinations" />

      <OptionCards
        legend="Which pet do you want to see?"
        compact
        columns={4}
        options={[
          { value: '', label: 'All pets', icon: 'paw' },
          ...pets.map((p) => ({ value: String(p.id), label: p.name, icon: speciesEmoji(p.species) })),
        ]}
        value={petId}
        onChange={(value) => {
          setLoading(true);
          setPetId(value);
        }}
      />

      {error && <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>}

      <VaccineTimeline records={records} />

      <div className="grid gap-5 lg:grid-cols-[360px_minmax(0,1fr)] 2xl:grid-cols-[420px_minmax(0,1fr)]">
        <div className="space-y-4">
          <UpcomingReminderCard upcoming={visibleUpcoming} />
          <EmailStatusCard status={emailStatus} onRan={load} />
        </div>

        <section className="card p-5">
          <h2 className="section-title">Vaccines so far</h2>
          <p className="mb-4 text-sm text-slate-600">A clear record of every dose.</p>

          {loading ? (
            <Spinner />
          ) : records.length === 0 ? (
            <div className="flex flex-col items-center gap-3 rounded-xl border-2 border-dashed border-brand-100 px-4 py-10 text-center">
              <span className="text-5xl"><Emoji name="syringe" decorative /></span>
              <h3 className="text-lg font-bold text-brand-900">No vaccination records yet</h3>
              <p className="max-w-sm text-sm text-slate-600">
                {pets.length === 0
                  ? 'Create a pet first, then add its vaccinations here.'
                  : 'Add the first dose to start the history and get reminders before the next one.'}
              </p>
              <Link href={pets.length === 0 ? '/pets/new' : addHref} className="btn-primary">
                <Emoji name="plus" size={20} decorative /> {pets.length === 0 ? 'Add a pet' : 'Add the first vaccine'}
              </Link>
            </div>
          ) : (
            <div className="auto-grid auto-grid-wide">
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
