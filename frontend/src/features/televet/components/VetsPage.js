// Find a vet.
// Feature: Tele-Vet.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import ModuleTiles from '@/components/ModuleTiles';
import { useAuth } from '@/lib/AuthContext';
import { VET_DISCLAIMER, formatFee } from '@/lib/careFormat';
import { Disclaimer, EmptyState, ErrorBanner, ModuleHeader, Pager, Stars, VerifiedBadge } from '@/components/ui/CareUi';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';

const PAGE_SIZE = 12;

export default function VetDirectoryPage() {
  const { isVet } = useAuth();
  const [q, setQ] = useState('');
  const [specialization, setSpecialization] = useState('');
  const [availableOnly, setAvailableOnly] = useState(false);
  const [applied, setApplied] = useState({ q: '', specialization: '', availableOnly: false });
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    const params = new URLSearchParams({ page: String(page), size: String(PAGE_SIZE) });
    if (applied.q) params.set('q', applied.q);
    if (applied.specialization) params.set('specialization', applied.specialization);
    if (applied.availableOnly) params.set('availableOnly', 'true');
    api(`/api/vets?${params}`)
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
  }, [applied, page, reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  function search(e) {
    e.preventDefault();
    setPage(0);
    setApplied({ q: q.trim(), specialization: specialization.trim(), availableOnly });
  }

  function toggleAvailable(checked) {
    setAvailableOnly(checked);
    setPage(0);
    setApplied((a) => ({ ...a, availableOnly: checked }));
  }

  const items = data?.items || [];

  return (
    <div className="space-y-6">
      <ModuleHeader
        icon="stethoscope"
        tone="blue"
        title="Ask a vet"
        subtitle="Choose a vet, tell them what is wrong and chat online."
      >
        {!isVet && (
          <Link href="/consultations" className="btn-outline">
            My consultations
          </Link>
        )}
      </ModuleHeader>

      <ModuleTiles of="vets" />

      <Disclaimer>{VET_DISCLAIMER}</Disclaimer>

      <form onSubmit={search} className="card flex flex-wrap items-end gap-3 p-4">
        <div className="min-w-[12rem] flex-1">
          <label className="label" htmlFor="vet-q">
            Search
          </label>
          <input
            id="vet-q"
            className="input"
            value={q}
            onChange={(e) => setQ(e.target.value)}
            placeholder="Name, clinic or specialization"
            maxLength={100}
          />
        </div>
        <div className="min-w-[10rem]">
          <label className="label" htmlFor="vet-spec">
            Specialization
          </label>
          <input
            id="vet-spec"
            className="input"
            value={specialization}
            onChange={(e) => setSpecialization(e.target.value)}
            placeholder="e.g. Dermatology"
            maxLength={80}
          />
        </div>
        <label className="flex items-center gap-2 pb-2.5 text-sm text-slate-700">
          <input
            type="checkbox"
            className="h-4 w-4 accent-brand-700"
            checked={availableOnly}
            onChange={(e) => toggleAvailable(e.target.checked)}
          />
          Available now only
        </label>
        <button type="submit" className="btn-primary">
          <Emoji name="search" size={20} decorative /> Find a vet
        </button>
      </form>

      <ErrorBanner message={error} onRetry={reload} />

      {loading && !data ? (
        <Spinner />
      ) : items.length === 0 && !error ? (
        <EmptyState emoji="stethoscope" title="No vets found">
          Try another search or turn off &ldquo;Available now only&rdquo;.
        </EmptyState>
      ) : (
        <div className={`auto-grid ${loading ? 'opacity-60' : ''}`}>
          {items.map((v) => (
            <Link
              key={v.userId}
              href={`/vets/${v.userId}`}
              className="card flex flex-col gap-2 p-4 transition hover:-translate-y-0.5 hover:shadow-lg"
            >
              <div className="flex items-start justify-between gap-2">
                <div className="flex items-center gap-3">
                  <span className="flex h-11 w-11 items-center justify-center rounded-full bg-brand-100 text-lg font-bold text-brand-800">
                    {v.fullName?.trim()?.[0]?.toUpperCase() || '?'}
                  </span>
                  <div>
                    <h3 className="font-bold text-brand-900">{v.fullName}</h3>
                    <p className="text-sm text-slate-600">{v.clinicName}</p>
                  </div>
                </div>
                <VerifiedBadge verified={v.verified} />
              </div>
              <p className="text-sm text-slate-700">{v.specialization || 'General practice'}</p>
              <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-sm text-slate-600">
                <span>{v.experienceYears != null ? `${v.experienceYears} yrs experience` : 'Experience not listed'}</span>
                <span>{formatFee(v.consultationFee)}</span>
                {v.languages && <span><Emoji name="speaking" decorative /> {v.languages}</span>}
              </div>
              <div className="mt-auto flex items-center justify-between pt-1">
                <Stars value={v.averageRating} count={v.ratingCount} />
                {v.available ? (
                  <span className="badge bg-mint-100 text-brand-800">Available</span>
                ) : (
                  <span className="badge bg-slate-100 text-slate-600">Away</span>
                )}
              </div>
            </Link>
          ))}
        </div>
      )}

      <Pager page={page} totalPages={data?.totalPages} onChange={setPage} />
    </div>
  );
}
