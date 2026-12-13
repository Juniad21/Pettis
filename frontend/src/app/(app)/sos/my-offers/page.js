'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { ASSISTANCE_META, etaLabel } from '@/lib/sosFormat';
import { timeAgo } from '@/lib/format';
import { StatusBadge, UrgencyBadge } from '@/components/sos/SosBadges';
import OfferStatusBadge from '@/components/sos/OfferStatusBadge';
import Spinner from '@/components/Spinner';

export default function MyOffersPage() {
  const [items, setItems] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(null);

  const load = useCallback(
    () =>
      api('/api/sos/my-offers')
        .then((list) => {
          setItems(list);
          setError('');
        })
        .catch((e) => {
          setItems((prev) => prev || []);
          setError(e.message);
        }),
    []
  );

  useEffect(() => {
    load();
  }, [load]);

  async function withdraw(item) {
    if (!window.confirm(`Withdraw your offer to help ${item.request.petName}?`)) return;
    setBusy(item.offer.id);
    try {
      await api(`/api/sos/${item.request.id}/offers/${item.offer.id}`, { method: 'DELETE' });
      await load();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(null);
    }
  }

  return (
    <div className="space-y-6">
      <div>
        <span className="badge bg-red-50 text-red-700">Module 2 · Community</span>
        <h1 className="mt-2 text-3xl font-extrabold text-slate-900">My offers of help</h1>
        <p className="text-sm text-slate-500">Requests you offered to help with, and what the owners decided.</p>
      </div>

      {error && (
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">
          <span>{error}</span>
          <button type="button" onClick={load} className="font-semibold underline">
            Try again
          </button>
        </div>
      )}

      {items === null ? (
        <Spinner />
      ) : items.length === 0 ? (
        <div className="card flex flex-col items-center gap-3 px-4 py-12 text-center">
          <span className="text-5xl" aria-hidden>
            🙋
          </span>
          <h2 className="text-lg font-bold text-slate-800">You have not offered help yet</h2>
          <p className="max-w-sm text-sm text-slate-500">
            When a pet owner near you needs help, you can offer it from the Community board.
          </p>
          <Link href="/sos/board" className="btn-primary">
            Open the Community board
          </Link>
        </div>
      ) : (
        <ul className="space-y-3">
          {items.map((item) => {
            const r = item.request;
            const o = item.offer;
            const type = ASSISTANCE_META[r.assistanceType] || ASSISTANCE_META.OTHER;
            return (
              <li
                key={o.id}
                className={`card flex flex-wrap items-start gap-3 p-4 ${o.status === 'ACCEPTED' ? 'ring-2 ring-brand-500' : ''}`}
              >
                <span aria-hidden className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-red-50 text-xl">
                  {type.icon}
                </span>
                <div className="min-w-0 flex-1">
                  <div className="flex flex-wrap items-center gap-1.5">
                    <OfferStatusBadge status={o.status} />
                    <UrgencyBadge urgency={r.urgency} />
                    <StatusBadge status={r.status} />
                    <span className="ml-auto text-[11px] text-slate-400">offered {timeAgo(o.createdAt)}</span>
                  </div>
                  <h2 className="mt-1 font-bold text-slate-900">
                    {type.label} · {r.petName} <span className="font-normal text-slate-400">({r.species})</span>
                  </h2>
                  <p className="text-sm text-slate-500">
                    📍 {r.area} · {r.ownerFirstName}
                  </p>
                  {(o.message || o.etaMinutes != null) && (
                    <p className="mt-1 text-xs text-slate-500">
                      You said: {o.message || '(no message)'}
                      {o.etaMinutes != null ? ` · ${etaLabel(o.etaMinutes)}` : ''}
                    </p>
                  )}
                  {o.status === 'ACCEPTED' && r.status === 'ACKNOWLEDGED' && (
                    <p className="mt-1 text-xs font-semibold text-brand-700">
                      {r.ownerFirstName} is counting on you. Open the request for the address and phone number.
                    </p>
                  )}
                </div>
                <div className="flex w-full gap-2 sm:w-auto sm:flex-col">
                  <Link href={`/sos/board/${r.id}`} className="btn-outline flex-1">
                    Open
                  </Link>
                  {o.status === 'PENDING' && (
                    <button
                      type="button"
                      onClick={() => withdraw(item)}
                      disabled={busy !== null}
                      className="btn-outline flex-1 !text-slate-600"
                    >
                      {busy === o.id ? 'Withdrawing…' : 'Withdraw'}
                    </button>
                  )}
                </div>
              </li>
            );
          })}
        </ul>
      )}
    </div>
  );
}
