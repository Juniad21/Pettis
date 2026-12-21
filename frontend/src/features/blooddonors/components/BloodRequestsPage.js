// The user's blood requests and answers.
// Feature: Blood Donors.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import {
  BLOOD_DISCLAIMER,
  BLOOD_REQUEST_STATUS,
  OFFER_STATUS,
  URGENCY,
  bloodTypeLabel } from '@/features/rescue/utils/rescueFormat';
import { Disclaimer, EmptyState, ErrorBanner, ModuleHeader, Pager } from '@/components/ui/CareUi';
import { Chip, SuccessBanner } from '@/features/rescue/components/RescueUi';
import PetAvatar from '@/components/ui/PetAvatar';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import { confirmAction } from '@/components/ui/Modal';
import DateTimeBadge from '@/components/ui/DateTimeBadge';

const PAGE_SIZE = 10;

export default function MyBloodRequestsPage() {
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    api(`/api/blood/requests/mine?page=${page}&size=${PAGE_SIZE}`)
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
  }, [page, reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  async function act(path, message, confirmText) {
    if (confirmText && !(await confirmAction(confirmText))) return;
    setNotice('');
    setError('');
    try {
      await api(path, { method: 'PATCH' });
      setNotice(message);
      reload();
    } catch (e) {
      setError(e.message);
    }
  }

  const items = data?.items || [];

  return (
    <div className="space-y-6">
      <ModuleHeader icon="drop-of-blood" tone="red" title="My blood requests" subtitle="Follow donor offers and accept the ones that fit.">
        <Link href="/blood/requests/new" className="btn-primary">
          Ask for blood
        </Link>
        <Link href="/blood" className="btn-outline">
          Find donors
        </Link>
      </ModuleHeader>

      <Disclaimer>{BLOOD_DISCLAIMER}</Disclaimer>
      <SuccessBanner message={notice} />
      <ErrorBanner message={error} onRetry={reload} />

      {loading && !data ? (
        <Spinner />
      ) : items.length === 0 && !error ? (
        <EmptyState emoji="drop-of-blood" title="No blood requests yet">
          Post a request and the owners of compatible donors nearby are notified right away.
        </EmptyState>
      ) : (
        <ul className={`space-y-4 ${loading ? 'opacity-60' : ''}`}>
          {items.map((r) => (
            <li key={r.id} className="card space-y-3 p-4">
              <div className="flex flex-wrap items-center gap-2">
                <h2 className="text-lg font-bold text-brand-900">{r.clinicName}</h2>
                <Chip meta={URGENCY} value={r.urgency} />
                <Chip meta={BLOOD_REQUEST_STATUS} value={r.status} />
              </div>
              <p className="text-sm text-slate-600">
                {r.species === 'DOG' ? <><Emoji name="dog" decorative /> Dog</> : <><Emoji name="cat" decorative /> Cat</>} · {bloodTypeLabel(r.bloodTypeNeeded)} · {r.unitsNeeded} unit(s) ·{' '}
                {[r.area, r.city].filter(Boolean).join(', ')}
              </p>
              <p className="flex flex-wrap items-center gap-x-3 text-sm font-semibold text-slate-700">
                Needed by <DateTimeBadge value={r.neededBy} column />
              </p>
              {r.note && <p className="text-sm text-slate-600">“{r.note}”</p>}

              <div>
                <h3 className="mb-2 text-sm font-semibold text-slate-700">Donor responses ({r.responses.length})</h3>
                {r.responses.length === 0 ? (
                  <p className="text-sm text-slate-600">No responses yet. Donors have been notified.</p>
                ) : (
                  <ul className="space-y-2">
                    {r.responses.map((x) => (
                      <li key={x.id} className="flex flex-wrap items-center gap-3 rounded-xl bg-slate-50 p-3">
                        <PetAvatar photoUrl={x.photoUrl} species={x.species} name={x.petName} size="h-10 w-10" />
                        <div className="min-w-0 flex-1">
                          <p className="text-sm font-semibold text-slate-800">
                            {x.petName} · {bloodTypeLabel(x.bloodType)} · {x.weightKg} kg
                          </p>
                          <p className="text-sm text-slate-600">
                            {[x.donorArea, x.donorCity].filter(Boolean).join(', ')}
                            {x.invited && (x.confirmedByDonor ? ' · invited, confirmed' : ' · invited, waiting for the owner')}
                          </p>
                          {x.message && <p className="text-xs text-slate-600">“{x.message}”</p>}
                        </div>
                        <Chip meta={OFFER_STATUS} value={x.status} />
                        {r.status === 'OPEN' && x.status === 'OFFERED' && x.confirmedByDonor && (
                          <div className="flex gap-2">
                            <button
                              type="button"
                              className="btn-primary"
                              onClick={() =>
                                act(`/api/blood/responses/${x.id}/accept`,
                                  `You accepted ${x.petName}. The owner can now see your contact phone.`)
                              }
                            >
                              Accept
                            </button>
                            <button
                              type="button"
                              className="btn-outline"
                              onClick={() => act(`/api/blood/responses/${x.id}/decline`, 'Offer declined.')}
                            >
                              Decline
                            </button>
                          </div>
                        )}
                      </li>
                    ))}
                  </ul>
                )}
              </div>

              {r.status === 'OPEN' && (
                <div className="flex flex-wrap gap-2">
                  <button
                    type="button"
                    className="btn-primary"
                    onClick={() => act(`/api/blood/requests/${r.id}/fulfil`, 'Marked as fulfilled. We hope your pet recovers soon!',
                      'Mark this request as fulfilled?')}
                  >
                    Mark fulfilled
                  </button>
                  <button
                    type="button"
                    className="btn-outline text-danger-700"
                    onClick={() => act(`/api/blood/requests/${r.id}/cancel`, 'Request cancelled.', 'Cancel this request?')}
                  >
                    Cancel request
                  </button>
                </div>
              )}
            </li>
          ))}
        </ul>
      )}
      <Pager page={page} totalPages={data?.totalPages} onChange={setPage} />
    </div>
  );
}
