// Help offers on a request.
// Feature: Emergency SOS.
'use client';

import { useState } from 'react';
import { api } from '@/lib/api';
import { etaLabel } from '@/features/sos/utils/sosFormat';
import OfferStatusBadge from '@/features/sos/components/OfferStatusBadge';
import Emoji from '@/components/ui/Emoji';
import { confirmAction } from '@/components/ui/Modal';
import DateTimeBadge from '@/components/ui/DateTimeBadge';

/**
 * The owner's "Offers" section: every helper who offered (first name, message, ETA) with an Accept button while
 * the request has no responder. onChanged(updatedRequest) gets the owner's view after accepting.
 */
export default function SosOffersPanel({ sos, onChanged, onRefresh, refreshing }) {
  const [busy, setBusy] = useState(null);
  const [error, setError] = useState('');
  const offers = sos.offers || [];
  const closed = sos.status === 'RESOLVED' || sos.status === 'CANCELLED';

  async function accept(offer) {
    const ok = (await confirmAction(`Accept ${offer.helperFirstName}'s offer?\n\n${offer.helperFirstName} will see your exact address, landmark and phone number. Other offers will be declined.`));
    if (!ok) return;
    setBusy(offer.id);
    setError('');
    try {
      onChanged(await api(`/api/sos/${sos.id}/offers/${offer.id}/accept`, { method: 'POST' }));
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(null);
    }
  }

  return (
    <section className="card p-5" aria-labelledby="sos-offers-title">
      <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
        <h2 id="sos-offers-title" className="text-lg font-extrabold text-brand-900">
          Offers of help
          <span className="ml-2 text-sm font-semibold text-slate-600">{offers.length}</span>
        </h2>
        {!closed && (
          <button type="button" onClick={onRefresh} disabled={refreshing} className="btn-outline">
            <Emoji name="repeat" size={18} decorative /> {refreshing ? 'Looking…' : 'Look again'}
          </button>
        )}
      </div>

      {error && (
        <p role="alert" className="mb-3 rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">
          {error}
        </p>
      )}

      {offers.length === 0 ? (
        <p className="rounded-xl border-2 border-dashed border-slate-200 px-4 py-6 text-center text-sm text-slate-600">
          {closed
            ? 'Nobody offered help on this request.'
            : sos.status === 'OPEN'
              ? 'No offers yet. Other Pettis users can see this request on the Community board and offer to help. This page checks for new offers every 30 seconds.'
              : 'No offers. New offers are only possible while a request is open.'}
        </p>
      ) : (
        <ul className="space-y-2">
          {offers.map((o) => (
            <li
              key={o.id}
              className={`flex flex-wrap items-start gap-3 rounded-xl border p-3 ${
                o.status === 'ACCEPTED' ? 'border-brand-300 bg-mint-100' : 'border-slate-200'
              }`}
            >
              <span
                aria-hidden
                className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-brand-100 text-sm font-bold text-brand-800"
              >
                {o.helperFirstName?.[0]?.toUpperCase() || '?'}
              </span>
              <div className="min-w-0 flex-1">
                <p className="flex flex-wrap items-center gap-2 text-sm font-bold text-slate-900">
                  {o.helperFirstName}
                  <OfferStatusBadge status={o.status} />
                  <span className="text-sm font-normal text-slate-600"><DateTimeBadge value={o.createdAt} variant="text" /></span>
                </p>
                {o.etaMinutes != null && <p className="text-sm font-semibold text-slate-600"><Emoji name="stopwatch" decorative /> {etaLabel(o.etaMinutes)}</p>}
                {o.message && <p className="mt-1 whitespace-pre-line text-sm text-slate-600">{o.message}</p>}
              </div>
              {o.status === 'PENDING' && sos.canAcceptOffers && (
                <button
                  type="button"
                  onClick={() => accept(o)}
                  disabled={busy !== null}
                  className="btn-primary"
                  aria-label={`Accept ${o.helperFirstName}'s offer`}
                >
                  <Emoji name="handshake" size={20} decorative /> {busy === o.id ? 'Accepting…' : 'Accept this help'}
                </button>
              )}
            </li>
          ))}
        </ul>
      )}
      {sos.canAcceptOffers && offers.some((o) => o.status === 'PENDING') && (
        <p className="mt-3 text-sm text-slate-600">
          Only the helper you accept sees your exact address and phone number.
        </p>
      )}
    </section>
  );
}
