// The owner's SOS requests.
// Feature: Emergency SOS.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { ModuleHeader } from '@/components/ui/CareUi';
import ModuleTiles from '@/components/ModuleTiles';
import { useAuth } from '@/lib/AuthContext';
import { STATUSES, STATUS_META } from '@/features/sos/utils/sosFormat';
import SosCard from '@/features/sos/components/SosCard';
import StatCard from '@/components/ui/StatCard';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import Tabs from '@/components/ui/Tabs';

const TABS = [{ value: 'ALL', label: 'All' }, ...STATUSES.map((s) => ({ value: s, label: STATUS_META[s].label }))];

function NewSosButton({ disabled }) {
  if (disabled) {
    return (
      <button type="button" disabled title="You have reached the limit of active SOS requests" className="btn-danger btn-lg">
        <Emoji name="siren" decorative /> Ask for help now
      </button>
    );
  }
  return (
    <Link href="/sos/new" className="btn-danger btn-lg">
      <Emoji name="siren" decorative /> Ask for help now
    </Link>
  );
}

export default function SosListPage() {
  const { user } = useAuth();
  const [tab, setTab] = useState('ALL');
  const [requests, setRequests] = useState([]);
  const [summary, setSummary] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    api(`/api/sos${tab !== 'ALL' ? `?status=${tab}` : ''}`)
      .then((list) => {
        if (cancelled) return;
        setRequests(list);
        setError('');
      })
      .catch((e) => !cancelled && setError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [tab, reloadKey]);

  useEffect(() => {
    let cancelled = false;
    api('/api/sos/summary')
      .then((s) => !cancelled && setSummary(s))
      .catch((e) => !cancelled && setError(e.message));
    return () => {
      cancelled = true;
    };
  }, [reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);
  const counts = summary?.countsByStatus || {};
  const atLimit = summary ? !summary.canCreate : false;

  return (
    <div className="space-y-6">
      <ModuleHeader
        icon="siren"
        tone="red"
        title="Emergency SOS"
        subtitle={`Stay calm, ${user.fullName.split(' ')[0]}. Tell us what happened and where. People near you see it at once.`}
      >
        <NewSosButton disabled={atLimit} />
      </ModuleHeader>

      <ModuleTiles of="sos" />

      {atLimit && (
        <p role="status" className="rounded-lg border border-danger-100 bg-danger-50 px-3 py-2 text-sm text-danger-700">
          You have {summary.active} active SOS requests (the limit is {summary.maxActive}). Resolve or cancel one before
          sending another.
        </p>
      )}

      <div className="grid grid-cols-2 gap-3 md:grid-cols-4">
        <StatCard icon="siren" tone="red" label="Active requests" value={summary ? `${summary.active} of ${summary.maxActive}` : '...'} />
        <StatCard icon="red-circle" label="Waiting for help" value={summary ? counts.OPEN : '...'} />
        <StatCard icon="car" label="Help is coming" value={summary ? counts.ACKNOWLEDGED : '...'} />
        <StatCard icon="check" label="Solved" value={summary ? counts.RESOLVED : '...'} />
      </div>

      {error && (
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">
          <span>{error}</span>
          <button type="button" onClick={reload} className="text-btn !text-danger-700 underline">
            Try again
          </button>
        </div>
      )}

      <section className="card p-4 sm:p-5">
        <h2 className="section-title mb-3">My requests</h2>
        <Tabs
          label="Filter by status"
          className="mb-4"
          value={tab}
          onChange={setTab}
          tabs={TABS.map((t) => ({ ...t, count: t.value === 'ALL' ? summary?.total : counts[t.value] }))}
        />

        <div id="sos-list" role="tabpanel" aria-busy={loading}>
          {loading ? (
            <Spinner />
          ) : error && requests.length === 0 ? (
            <p className="rounded-xl border-2 border-dashed border-danger-100 px-4 py-10 text-center text-sm text-slate-600">
              The SOS requests could not be loaded. Use &quot;Try again&quot; above.
            </p>
          ) : requests.length === 0 ? (
            <div className="flex flex-col items-center gap-3 rounded-xl border-2 border-dashed border-slate-200 px-4 py-10 text-center">
              <span className="text-5xl" aria-hidden>
                <Emoji name={tab === 'ALL' ? 'lifebuoy' : 'folder'} decorative />
              </span>
              <h2 className="text-lg font-bold text-brand-900">
                {tab === 'ALL' ? 'No SOS requests yet' : `No ${STATUS_META[tab].label.toLowerCase()} requests`}
              </h2>
              <p className="max-w-sm text-sm text-slate-600">
                {tab === 'ALL'
                  ? 'We hope you never need one. If your pet is ever in danger, record an SOS here and get first-aid guidance straight away.'
                  : 'Try another filter to see the rest of your requests.'}
              </p>
              {tab === 'ALL' && <NewSosButton disabled={atLimit} />}
            </div>
          ) : (
            <ul className="auto-grid auto-grid-wide">
              {requests.map((r) => (
                <li key={r.id}>
                  <SosCard sos={r} />
                </li>
              ))}
            </ul>
          )}
        </div>
      </section>

      <p className="text-center text-sm text-slate-600">
        Pettis does not replace your vet. In a life-threatening emergency, call a vet or emergency clinic right away.
      </p>
    </div>
  );
}
