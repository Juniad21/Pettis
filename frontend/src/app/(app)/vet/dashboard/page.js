'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import { timeAgo } from '@/lib/format';
import { CONSULTATION_STATUS, VET_DISCLAIMER } from '@/lib/careFormat';
import { Disclaimer, EmptyState, ErrorBanner, ModuleHeader, Stars, StatusChip, VerifiedBadge } from '@/components/care/CareUi';
import Spinner from '@/components/Spinner';

export default function VetDashboardPage() {
  const { user, isVet } = useAuth();
  const [profile, setProfile] = useState(null);
  const [requested, setRequested] = useState(null);
  const [active, setActive] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    if (!isVet) {
      setLoading(false);
      return undefined;
    }
    let cancelled = false;
    setLoading(true);
    Promise.all([
      api('/api/vet/profile'),
      api('/api/consultations?status=REQUESTED&size=5'),
      api('/api/consultations?status=ACCEPTED&size=5'),
    ])
      .then(([p, r, a]) => {
        if (cancelled) return;
        setProfile(p);
        setRequested(r);
        setActive(a);
        setError('');
      })
      .catch((e) => !cancelled && setError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [isVet, reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  if (!isVet) {
    return (
      <EmptyState emoji="🩺" title="Vet accounts only">
        This dashboard is for veterinarian accounts.
      </EmptyState>
    );
  }
  if (loading && !profile) return <Spinner />;

  return (
    <div className="space-y-6">
      <ModuleHeader
        badge="Module 3 · Tele-Vet"
        title={`Welcome, ${user.fullName.split(' ')[0]}`}
        subtitle="Your consultation requests and active chats at a glance."
      >
        <Link href="/vet/profile" className="btn-outline">
          Edit profile
        </Link>
        <Link href="/consultations" className="btn-primary">
          All consultations
        </Link>
      </ModuleHeader>

      <ErrorBanner message={error} onRetry={reload} />

      {profile && (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <Tile label="New requests" value={profile.openRequests} tone="text-amber-700" />
          <Tile label="Active consultations" value={profile.activeConsultations} tone="text-emerald-700" />
          <div className="card p-4">
            <p className="text-xs font-semibold text-slate-500">Rating</p>
            <div className="mt-2">
              <Stars value={profile.averageRating} count={profile.ratingCount} />
            </div>
          </div>
          <div className="card flex flex-col gap-2 p-4">
            <p className="text-xs font-semibold text-slate-500">Status</p>
            <div className="flex flex-wrap gap-2">
              <VerifiedBadge verified={profile.verified} />
              {profile.available ? (
                <span className="badge bg-emerald-50 text-emerald-700">Available</span>
              ) : (
                <span className="badge bg-slate-100 text-slate-500">Away</span>
              )}
            </div>
          </div>
        </div>
      )}

      <div className="grid gap-6 lg:grid-cols-2">
        <List title="Waiting for your answer" data={requested} empty="No new requests right now." />
        <List title="Active chats" data={active} empty="No accepted consultations at the moment." />
      </div>

      <Disclaimer>{VET_DISCLAIMER}</Disclaimer>
    </div>
  );
}

function Tile({ label, value, tone }) {
  return (
    <div className="card p-4">
      <p className="text-xs font-semibold text-slate-500">{label}</p>
      <p className={`mt-1 text-3xl font-extrabold ${tone}`}>{value}</p>
    </div>
  );
}

function List({ title, data, empty }) {
  const items = data?.items || [];
  return (
    <section className="card p-5">
      <h2 className="font-bold text-slate-900">{title}</h2>
      {items.length === 0 ? (
        <p className="mt-3 text-sm text-slate-500">{empty}</p>
      ) : (
        <ul className="mt-3 divide-y divide-slate-100">
          {items.map((c) => (
            <li key={c.id}>
              <Link href={`/consultations/${c.id}`} className="flex items-start justify-between gap-3 py-3 hover:bg-slate-50">
                <div className="min-w-0">
                  <p className="flex flex-wrap items-center gap-2 font-semibold text-slate-800">
                    {c.petName} <StatusChip meta={CONSULTATION_STATUS} value={c.status} />
                    {c.unreadCount > 0 && <span className="badge bg-red-600 text-white">{c.unreadCount} new</span>}
                  </p>
                  <p className="text-xs text-slate-500">Owner: {c.otherName}</p>
                  <p className="mt-0.5 line-clamp-1 text-sm text-slate-600">{c.concern}</p>
                </div>
                <span className="shrink-0 text-xs text-slate-400">{timeAgo(c.updatedAt)}</span>
              </Link>
            </li>
          ))}
        </ul>
      )}
      {data?.totalElements > items.length && (
        <Link href="/consultations" className="mt-2 inline-block text-sm font-semibold text-brand-700 hover:underline">
          See all {data.totalElements} →
        </Link>
      )}
    </section>
  );
}
