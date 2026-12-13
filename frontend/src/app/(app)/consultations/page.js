'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import { timeAgo } from '@/lib/format';
import { CONSULTATION_STATUS, CONSULTATION_TABS, VET_DISCLAIMER, formatDate } from '@/lib/careFormat';
import { Disclaimer, EmptyState, ErrorBanner, ModuleHeader, Pager, StatusChip } from '@/components/care/CareUi';
import PetAvatar from '@/components/PetAvatar';
import Spinner from '@/components/Spinner';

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
        badge="Module 3 · Tele-Vet"
        title="Consultations"
        subtitle={isVet ? 'Requests from pet owners addressed to you.' : 'Your questions to vets and their answers.'}
      >
        {!isVet && (
          <Link href="/vets" className="btn-primary">
            + Find a vet
          </Link>
        )}
      </ModuleHeader>

      <Disclaimer>{VET_DISCLAIMER}</Disclaimer>

      <div className="flex flex-wrap gap-2" role="tablist">
        {CONSULTATION_TABS.map((t) => (
          <button
            key={t}
            type="button"
            role="tab"
            aria-selected={tab === t}
            onClick={() => {
              setTab(t);
              setPage(0);
            }}
            className={`rounded-full px-3 py-1.5 text-sm font-semibold transition ${
              tab === t ? 'bg-brand-700 text-white' : 'bg-white text-slate-600 ring-1 ring-slate-200 hover:bg-slate-50'
            }`}
          >
            {t === 'ALL' ? 'All' : CONSULTATION_STATUS[t].label}
          </button>
        ))}
      </div>

      <ErrorBanner message={error} onRetry={reload} />

      {loading && !data ? (
        <Spinner />
      ) : items.length === 0 && !error ? (
        <EmptyState emoji="🩺" title="No consultations here">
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
                    <h3 className="font-bold text-slate-900">{c.petName}</h3>
                    <StatusChip meta={CONSULTATION_STATUS} value={c.status} />
                    {c.unreadCount > 0 && (
                      <span className="badge bg-red-600 text-white">{c.unreadCount} new</span>
                    )}
                  </div>
                  <p className="text-xs text-slate-500">
                    {isVet ? 'Owner' : 'Vet'}: {c.otherName}
                    {c.preferredTime && <> · Preferred {formatDate(c.preferredTime)}</>}
                  </p>
                  <p className="mt-1 line-clamp-2 text-sm text-slate-700">{c.concern}</p>
                </div>
                <span className="shrink-0 text-xs text-slate-400">{timeAgo(c.updatedAt)}</span>
              </Link>
            </li>
          ))}
        </ul>
      )}

      <Pager page={page} totalPages={data?.totalPages} onChange={setPage} />
    </div>
  );
}
