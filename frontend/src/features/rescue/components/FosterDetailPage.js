// One foster request with its offers.
// Feature: Volunteers, Rescue and Foster.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams } from 'next/navigation';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import { FOSTER_STATUS, OFFER_STATUS } from '@/features/rescue/utils/rescueFormat';
import { ErrorBanner, FieldError } from '@/components/ui/CareUi';
import { Chip, SuccessBanner } from '@/features/rescue/components/RescueUi';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import { confirmAction } from '@/components/ui/Modal';
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import WithTips from '@/components/ui/WithTips';

export default function FosterDetailPage() {
  const { id } = useParams();
  const { isVolunteer } = useAuth();
  const [f, setFoster] = useState(null);
  const [profile, setProfile] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    api(`/api/foster/requests/${id}`)
      .then((res) => {
        if (cancelled) return;
        setFoster(res);
        setError('');
      })
      .catch((e) => !cancelled && setError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [id, reloadKey]);

  useEffect(() => {
    if (!isVolunteer) return undefined;
    let cancelled = false;
    api('/api/volunteer/profile')
      .then((p) => !cancelled && setProfile(p))
      .catch(() => {});
    return () => {
      cancelled = true;
    };
  }, [isVolunteer]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  async function act(path, message, confirmText) {
    if (confirmText && !(await confirmAction(confirmText))) return;
    setError('');
    setNotice('');
    try {
      await api(path, { method: 'PATCH' });
      setNotice(message);
    } catch (e) {
      setError(e.message);
    } finally {
      reload();
    }
  }

  if (loading && !f) return <Spinner />;
  if (!f) {
    return (
      <div className="space-y-3">
        <ErrorBanner message={error || 'Foster request not found'} onRetry={reload} />
        <Link href="/foster" className="back-link">
          ← Foster board
        </Link>
      </div>
    );
  }

  const myOffer = f.offers.find((o) => o.mine);
  const canOffer = isVolunteer && profile?.canFoster && !f.mine && f.status === 'OPEN' && !myOffer;

  return (
    <WithTips topic="foster">
      <Link href="/foster" className="back-link">
        ← Foster board
      </Link>

      <div className="card space-y-3 p-5">
        <div className="flex flex-wrap items-center gap-2">
          <Chip meta={FOSTER_STATUS} value={f.status} />
          <span className="badge bg-slate-100 text-slate-600">{f.species}</span>
          <span className="badge bg-slate-100 text-slate-600">~{f.estimatedDays} day(s)</span>
        </div>
        <h1 className="text-2xl font-extrabold text-brand-900">
          {f.species} needs a foster home in {f.city}
        </h1>
        <p className="whitespace-pre-line text-slate-700">{f.animalDescription}</p>
        {f.careNeeded && (
          <p className="text-sm text-slate-600">
            <strong>Care needed:</strong> {f.careNeeded}
          </p>
        )}
        <p className="text-xs text-slate-600">
          <Emoji name="pin" decorative /> {[f.area, f.city].filter(Boolean).join(', ')} · posted by {f.mine ? 'you' : f.posterFirstName} · <DateTimeBadge value={f.createdAt} variant="text" />
          {f.matchedVolunteerName ? ` · matched with ${f.matchedWithMe ? 'you' : f.matchedVolunteerName}` : ''}
        </p>
        {f.matchedWithMe && f.posterPhone && (
          <p className="rounded-lg bg-mint-100 px-3 py-2 text-sm text-brand-800">
            You are fostering this animal. Contact {f.posterFirstName} on{' '}
            <a href={`tel:${f.posterPhone}`} className="font-semibold underline">
              {f.posterPhone}
            </a>
            .
          </p>
        )}

        <SuccessBanner message={notice} />
        <ErrorBanner message={error} />

        <div className="flex flex-wrap gap-2">
          {f.status === 'MATCHED' && (f.mine || f.matchedWithMe) && (
            <button type="button" className="btn-primary" onClick={() => act(`/api/foster/requests/${f.id}/complete`, 'Foster care marked as completed. Thank you!', 'Mark the foster care as completed?')}>
              <Emoji name="check" decorative /> Mark completed
            </button>
          )}
          {f.mine && (f.status === 'OPEN' || f.status === 'MATCHED') && (
            <button type="button" className="btn-outline text-danger-700" onClick={() => act(`/api/foster/requests/${f.id}/cancel`, 'Foster request cancelled.', 'Cancel this foster request?')}>
              Cancel request
            </button>
          )}
        </div>
      </div>

      {canOffer && (
        <OfferForm
          requestId={f.id}
          onSent={() => {
            setNotice('Offer sent. The poster has been notified.');
            reload();
          }}
        />
      )}
      {isVolunteer && profile && !profile.canFoster && !f.mine && f.status === 'OPEN' && (
        <p className="rounded-lg bg-slate-50 px-3 py-2 text-sm text-slate-600">
          Turn on &quot;I can foster&quot; in your{' '}
          <Link href="/volunteer/dashboard" className="font-semibold text-brand-700 hover:underline">
            volunteer profile
          </Link>{' '}
          to offer a foster home.
        </p>
      )}

      <section className="card space-y-3 p-5">
        <h2 className="text-lg font-bold text-brand-900">{f.mine ? `Offers (${f.offers.length})` : 'Offers'}</h2>
        {!f.mine && !myOffer ? (
          <p className="text-sm text-slate-600">{f.offerCount} volunteer(s) have offered so far.</p>
        ) : f.offers.length === 0 ? (
          <p className="text-sm text-slate-600">No offers yet. Volunteers who can foster in {f.city} have been notified.</p>
        ) : (
          <ul className="space-y-2">
            {f.offers.map((o) => (
              <li key={o.id} className="flex flex-wrap items-center gap-3 rounded-xl bg-slate-50 p-3">
                <div className="min-w-0 flex-1">
                  <p className="text-sm font-semibold text-slate-800">
                    {o.mine ? 'Your offer' : o.volunteerName}
                    {o.volunteerCity ? ` · ${o.volunteerCity}` : ''}
                  </p>
                  <p className="text-sm text-slate-600">
                    {o.fostersCompleted} foster(s) completed · room for {o.fosterCapacity} · <DateTimeBadge value={o.createdAt} variant="text" />
                  </p>
                  {o.message && <p className="text-xs text-slate-600">“{o.message}”</p>}
                  {o.volunteerPhone && (
                    <p className="text-xs text-brand-800">
                      Phone:{' '}
                      <a href={`tel:${o.volunteerPhone}`} className="font-semibold underline">
                        {o.volunteerPhone}
                      </a>
                    </p>
                  )}
                </div>
                <Chip meta={OFFER_STATUS} value={o.status} />
                {f.mine && f.status === 'OPEN' && o.status === 'OFFERED' && (
                  <div className="flex gap-2">
                    <button type="button" className="btn-primary" onClick={() => act(`/api/foster/offers/${o.id}/accept`, `You accepted ${o.volunteerName}'s offer.`)}>
                      Accept
                    </button>
                    <button type="button" className="btn-outline" onClick={() => act(`/api/foster/offers/${o.id}/decline`, 'Offer declined.')}>
                      Decline
                    </button>
                  </div>
                )}
                {o.mine && (o.status === 'OFFERED' || o.status === 'ACCEPTED') && f.status !== 'COMPLETED' && (
                  <button type="button" className="btn-outline" onClick={() => act(`/api/foster/offers/${o.id}/withdraw`, 'Your offer was withdrawn.', 'Withdraw your offer?')}>
                    Withdraw
                  </button>
                )}
              </li>
            ))}
          </ul>
        )}
      </section>
    </WithTips>
  );
}

function OfferForm({ requestId, onSent }) {
  const [message, setMessage] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [sending, setSending] = useState(false);

  async function submit(e) {
    e.preventDefault();
    setSending(true);
    setError('');
    setFieldErrors({});
    try {
      await api(`/api/foster/requests/${requestId}/offer`, { method: 'POST', body: { message } });
      setMessage('');
      onSent();
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
    } finally {
      setSending(false);
    }
  }

  return (
    <form onSubmit={submit} className="card space-y-3 p-5">
      <h2 className="text-lg font-bold text-brand-900">Offer to foster</h2>
      <textarea className="input" rows={2} value={message} onChange={(e) => setMessage(e.target.value)} maxLength={200} placeholder="I have a quiet spare room and can pick the animal up tomorrow." />
      <FieldError errors={fieldErrors} name="message" />
      <ErrorBanner message={error} />
      <div className="flex justify-end">
        <button type="submit" className="btn-primary" disabled={sending}>
          {sending ? 'Sending...' : 'Offer to foster'}
        </button>
      </div>
    </form>
  );
}
