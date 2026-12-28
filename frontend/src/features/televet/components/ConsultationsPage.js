// The user's consultations.
// Feature: Tele-Vet.
// FLOW: GET /api/consultations?status=... -> ConsultationService.list. Owners see their questions, vets the ones sent to them.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import Tabs from '@/components/ui/Tabs';
import { useAuth } from '@/lib/AuthContext';
import { CONSULTATION_STATUS, CONSULTATION_TABS, VET_DISCLAIMER } from '@/lib/careFormat';
import { Disclaimer, EmptyState, ErrorBanner, ModuleHeader, Pager, StatusChip } from '@/components/ui/CareUi';
import PetAvatar from '@/components/ui/PetAvatar';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import DateTimeBadge from '@/components/ui/DateTimeBadge';

const PAGE_SIZE = 20;

export default function ConsultationsPage() {
  const { isVet } = useAuth();
  const [tab, setTab] = useState('ALL');
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    const params = new URLSearchParams({ page: String(page), size: String(PAGE_SIZE) });
    if (tab !== 'ALL') params.set('status', tab);
    api(`/api/consultations?${params}`)
      .then((res) => {
        if (cancelled) return;
        setData(res);
        setError('');
      })
      .catch((e) => !cancelled && setError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [tab, page, reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);
  const items = data?.items || [];

  return (
    <div className="space-y-6">
      <ModuleHeader
        icon="stethoscope"
        tone="blue"
        title="Consultations"
        subtitle={isVet ? 'Requests from pet owners addressed to you.' : 'Your questions to vets and their answers.'}
      >
        {!isVet && (
          <Link href="/vets" className="btn-primary">
            <Emoji name="plus" size={20} decorative /> Find a vet
          </Link>
        )}
      </ModuleHeader>

      <Disclaimer>{VET_DISCLAIMER}</Disclaimer>

      <Tabs
        label="Consultation status"
        value={tab}
        onChange={(next) => {
          setTab(next);
          setPage(0);
        }}
        tabs={CONSULTATION_TABS.map((t) => ({ value: t, label: t === 'ALL' ? 'All' : CONSULTATION_STATUS[t].label }))}
      />

      <ErrorBanner message={error} onRetry={reload} />

      {loading && !data ? (
        <Spinner />
      ) : items.length === 0 && !error ? (
        <EmptyState
          emoji="stethoscope"
          title="No consultations here"
          action={isVet ? undefined : { label: 'Find a vet', href: '/vets', icon: 'stethoscope' }}
        >
          {isVet
            ? 'When a pet owner asks you something, it shows up here.'
            : 'Find a vet and describe your concern to start a consultation.'}
        </EmptyState>
      ) : (
        <ul className={`space-y-3 ${loading ? 'opacity-60' : ''}`}>
          {items.map((c) => (
            <li key={c.id}>
              <Link
                href={`/consultations/${c.id}`}
                className="card flex items-start gap-4 p-4 transition hover:-translate-y-0.5 hover:shadow-lg"
              >
                <PetAvatar name={c.petName} photoUrl={c.petPhotoUrl} size="h-12 w-12" />
                <div className="min-w-0 flex-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <h3 className="font-bold text-brand-900">{c.petName}</h3>
                    <StatusChip meta={CONSULTATION_STATUS} value={c.status} />
                    {c.unreadCount > 0 && (
                      <span className="badge bg-danger-600 text-white">{c.unreadCount} new</span>
                    )}
                  </div>
                  <p className="text-sm text-slate-600">
                    {isVet ? 'Owner' : 'Vet'}: {c.otherName}
                    {c.preferredTime && <> · Preferred <DateTimeBadge value={c.preferredTime} variant="text" dateOnly /></>}
                  </p>
                  <p className="mt-1 line-clamp-2 text-sm text-slate-700">{c.concern}</p>
                </div>
                <DateTimeBadge value={c.updatedAt} column className="hidden sm:flex" />
              </Link>
            </li>
          ))}
        </ul>
      )}

      <Pager page={page} totalPages={data?.totalPages} onChange={setPage} />
    </div>
  );
}
