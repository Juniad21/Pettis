// The pets of an owner with their QR tags, and who scanned them.
// Feature: Smart Pet ID and scan alerts.
// FLOW: load() -> GET /api/pets, /api/alerts, /api/dashboard/summary -> PetController, AlertController -> state -> cards.
'use client';

import { useCallback, useEffect, useState } from 'react';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import { worksOn } from '@/lib/siteUrl';
import PetCard from '@/features/petid/components/PetCard';
import ScanAlertsPanel from '@/features/petid/components/ScanAlertsPanel';
import NotificationCard from '@/features/notifications/components/NotificationCard';
import EmptyState from '@/components/ui/EmptyState';
import { confirmAction } from '@/components/ui/Modal';
import PageHeader from '@/components/ui/PageHeader';
import PageSkeleton from '@/components/ui/Skeleton';
import StatCard from '@/components/ui/StatCard';
import { Notice } from '@/components/ui/CareUi';

// Where a phone can open the QR code right now. With a tunnel or a real website address there is nothing to say.
const QR_HINTS = {
  wifi: 'To scan a QR code, connect the phone to the same Wi-Fi as this computer. To scan from anywhere, run start-tunnel.ps1.',
  computer: 'This computer has no network, so a phone cannot open the QR codes. Connect to Wi-Fi and wait a few seconds.',
};

export default function DashboardPage() {
  const { user } = useAuth();
  const [pets, setPets] = useState([]);
  const [alerts, setAlerts] = useState([]);
  const [summary, setSummary] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  // Three requests at the same time; the page shows when all are back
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
    // A light refresh, so a new scan shows up without reloading the page
    const id = setInterval(load, 10000);
    return () => clearInterval(id);
  }, [load]);

  // Given to PetCard as onDelete. MODIFY: a new action on a pet is a function like this, passed to PetCard as a prop.
  async function handleDelete(pet) {
    const sure = await confirmAction({
      title: `Delete ${pet.name}'s Smart Pet ID?`,
      message: 'The QR code will stop working and the scan history will be removed.',
      confirmLabel: 'Delete',
      danger: true,
    });
    if (!sure) return;
    try {
      await api(`/api/pets/${pet.id}`, { method: 'DELETE' });
      load();
    } catch (e) {
      setError(e.message);
    }
  }

  // Given to ScanAlertsPanel as onStatus
  async function handleStatus(alert, status) {
    setAlerts((list) => list.map((a) => (a.id === alert.id ? { ...a, status } : a))); // show it straight away
    try {
      await api(`/api/alerts/${alert.id}/status`, { method: 'PATCH', body: { status } });
    } catch (e) {
      setError(e.message);
    }
    load();
  }

  if (loading) return <PageSkeleton tiles />;
  const qrHint = pets.length > 0 && QR_HINTS[worksOn(pets[0].publicUrl)];

  return (
    <div className="space-y-6">
      <PageHeader
        icon="tag"
        title="Pet IDs and QR tags"
        subtitle="Give every pet a QR tag. When someone scans it, you get an alert straight away."
        action={{ label: 'Add a pet', href: '/pets/new', icon: 'plus' }}
        secondary={{ label: 'See my alerts', href: '#scans', icon: 'bell' }}
        pets={['dog', 'cat', 'rabbit', 'bird']}
      />

      {error && <p role="alert" className="rounded-xl bg-danger-50 px-4 py-3 font-medium text-danger-700">{error}</p>}

      <div className="grid gap-3 xs:grid-cols-2 lg:grid-cols-4">
        <StatCard icon="paw" label="Pets with a tag" value={summary?.petCount ?? 0} />
        <StatCard icon="camera" label="Scans this month" value={summary?.scansThisMonth ?? 0} tone="blue" />
        <StatCard
          icon="bell"
          label="New alerts"
          value={summary?.newAlerts ?? 0}
          badge={summary?.newAlerts ? 'New' : null}
          tone="orange"
        />
        <StatCard icon="mobile-alert" label="Phone alerts" value={summary?.notificationsActive ? 'On' : 'Off'} tone="amber" />
      </div>

      {qrHint && (
        <Notice icon="mobile" tone="amber">
          {qrHint}
        </Notice>
      )}

      <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_380px]">
        <section>
          <h2 className="section-title mb-3">My pets</h2>
          {pets.length === 0 ? (
            <EmptyState icon="dog-full" title="No pets yet" actionLabel="Add your first pet" actionHref="/pets/new" actionIcon="plus">
              Add a pet to get its own QR code. Print it and attach it to the collar.
            </EmptyState>
          ) : (
            <div className="grid gap-4 2xl:grid-cols-2">
              {pets.map((pet) => (
                <PetCard key={pet.id} pet={pet} onDelete={handleDelete} />
              ))}
            </div>
          )}
        </section>

        <div id="scans" className="space-y-4">
          <ScanAlertsPanel alerts={alerts} onStatus={handleStatus} />
          <NotificationCard user={user} />
        </div>
      </div>
    </div>
  );
}
