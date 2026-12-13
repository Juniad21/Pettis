'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import { STATUSES, STATUS_META } from '@/lib/sosFormat';
import SosCard from '@/components/sos/SosCard';
import StatCard from '@/components/StatCard';
import Spinner from '@/components/Spinner';

const TABS = [{ key: 'ALL', label: 'All' }, ...STATUSES.map((s) => ({ key: s, label: STATUS_META[s].label }))];

function NewSosButton({ disabled }) {
  if (disabled) {
    return (
      <span
        aria-disabled="true"
        title="You have reached the limit of active SOS requests"
        className="inline-flex cursor-not-allowed items-center gap-2 rounded-lg bg-red-300 px-4 py-2.5 text-sm font-bold text-white"
      >
        🚨 New SOS request
      </span>
    );
  }
  return (
    <Link
      href="/sos/new"
      className="inline-flex items-center gap-2 rounded-lg bg-red-600 px-4 py-2.5 text-sm font-bold text-white shadow-sm transition hover:bg-red-700 focus:outline-none focus-visible:ring-2 focus-visible:ring-red-500/50"
    >
      🚨 New SOS request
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
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <span className="badge bg-red-50 text-red-700">Module 2 · Pet Safety</span>
          <h1 className="mt-2 text-3xl font-extrabold text-slate-900">Emergency SOS</h1>
          <p className="text-sm text-slate-500">
            Hi {user.fullName.split(' ')[0]}! Record an emergency with your pet&apos;s details, the location and the help
            you need.
          </p>
        </div>
        <NewSosButton disabled={atLimit} />
      </div>

      {atLimit && (
        <p role="status" className="rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-700">
          You have {summary.active} active SOS requests (the limit is {summary.maxActive}). Resolve or cancel one before
          sending another.
        </p>
      )}

      <div className="grid grid-cols-2 gap-3 md:grid-cols-4">
        <StatCard icon="🚨" label="Active requests" value={summary ? `${summary.active}/${summary.maxActive}` : '–'} />
        <StatCard icon="🔴" label="Open" value={summary ? counts.OPEN : '–'} />
        <StatCard icon="👀" label="Acknowledged" value={summary ? counts.ACKNOWLEDGED : '–'} />
        <StatCard icon="✅" label="Resolved" value={summary ? counts.RESOLVED : '–'} />
      </div>

      {error && (
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">
          <span>{error}</span>
          <button type="button" onClick={reload} className="font-semibold underline">
            Try again
          </button>
        </div>
      )}

      <section className="card p-4 sm:p-5">
        <div role="tablist" aria-label="Filter by status" className="-mx-1 mb-4 flex gap-1 overflow-x-auto px-1 pb-1">
          {TABS.map((t) => {
            const active = tab === t.key;
            const count = t.key === 'ALL' ? summary?.total : counts[t.key];
            return (
              <button
                key={t.key}
                type="button"
                role="tab"
                aria-selected={active}
                aria-controls="sos-list"
                onClick={() => setTab(t.key)}
                className={`shrink-0 whitespace-nowrap rounded-lg px-3 py-1.5 text-sm font-semibold transition ${
                  active ? 'bg-slate-900 text-white' : 'bg-slate-50 text-slate-600 hover:bg-slate-100'
                }`}
              >
                {t.label}
                {count !== undefined && (
                  <span className={`ml-1.5 text-xs ${active ? 'text-slate-300' : 'text-slate-400'}`}>{count}</span>
                )}
              </button>
            );
          })}
        </div>

        <div id="sos-list" role="tabpanel" aria-busy={loading}>
          {loading ? (
            <Spinner />
          ) : error && requests.length === 0 ? (
            <p className="rounded-xl border-2 border-dashed border-red-100 px-4 py-10 text-center text-sm text-slate-500">
              The SOS requests could not be loaded. Use &quot;Try again&quot; above.
            </p>
          ) : requests.length === 0 ? (
            <div className="flex flex-col items-center gap-3 rounded-xl border-2 border-dashed border-slate-200 px-4 py-10 text-center">
              <span className="text-5xl" aria-hidden>
                {tab === 'ALL' ? '🛟' : '🗂️'}
              </span>
              <h2 className="text-lg font-bold text-slate-800">
                {tab === 'ALL' ? 'No SOS requests yet' : `No ${STATUS_META[tab].label.toLowerCase()} requests`}
              </h2>
              <p className="max-w-sm text-sm text-slate-500">
                {tab === 'ALL'
                  ? 'We hope you never need one. If your pet is ever in danger, record an SOS here and get first-aid guidance straight away.'
                  : 'Try another filter to see the rest of your requests.'}
              </p>
              {tab === 'ALL' && <NewSosButton disabled={atLimit} />}
            </div>
          ) : (
            <ul className="grid gap-3 md:grid-cols-2">
              {requests.map((r) => (
                <li key={r.id}>
                  <SosCard sos={r} />
                </li>
              ))}
            </ul>
          )}
        </div>
      </section>

      <p className="text-center text-[11px] text-slate-400">
        Pettis does not replace your vet. In a life-threatening emergency, call a vet or emergency clinic right away.
      </p>
    </div>
  );
}
