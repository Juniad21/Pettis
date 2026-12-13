'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams, useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import { formatDateTime } from '@/lib/format';
import {
  ASSISTANCE_META,
  BOARD_REFRESH_MS,
  LIMITS,
  OFFER_LIMITS,
  STATUS_ACTIONS,
  etaLabel,
  mapsLink,
  petLine,
} from '@/lib/sosFormat';
import { StatusBadge, UrgencyBadge } from '@/components/sos/SosBadges';
import FirstAidTip from '@/components/sos/FirstAidTip';
import SosMap from '@/components/sos/SosMap';
import SosOffersPanel from '@/components/sos/SosOffersPanel';
import PetAvatar from '@/components/PetAvatar';
import Spinner from '@/components/Spinner';

function Row({ label, children }) {
  return (
    <div className="grid gap-0.5 py-2 sm:grid-cols-[140px_1fr] sm:gap-3">
      <dt className="text-xs font-semibold text-slate-500">{label}</dt>
      <dd className="break-words text-sm text-slate-800">{children}</dd>
    </div>
  );
}

const CONFIRM = {
  RESOLVED: 'Mark this SOS request as resolved? It cannot be reopened.',
  CANCELLED: 'Cancel this SOS request? It cannot be reopened.',
};

export default function SosDetailsPage() {
  const { id } = useParams();
  const router = useRouter();
  const [sos, setSos] = useState(null);
  const [loadError, setLoadError] = useState('');
  const [note, setNote] = useState('');
  const [busy, setBusy] = useState('');
  const [error, setError] = useState('');
  const [refreshing, setRefreshing] = useState(false);
  const [thanks, setThanks] = useState('');
  const [thanksSaving, setThanksSaving] = useState(false);
  const [thanksMessage, setThanksMessage] = useState('');

  useEffect(() => {
    api(`/api/sos/${id}`)
      .then((s) => {
        setSos(s);
        setNote(s.responderNote || '');
        setThanks(s.thankYouNote || '');
      })
      .catch((e) => setLoadError(e.status === 404 ? 'This SOS request was not found.' : e.message));
  }, [id]);

  /** Fetches new offers without touching the note being typed. */
  const refresh = useCallback(async () => {
    setRefreshing(true);
    try {
      setSos(await api(`/api/sos/${id}`));
    } catch {
      // keep what is on screen; the next refresh tries again
    } finally {
      setRefreshing(false);
    }
  }, [id]);

  // While offers can still arrive or be accepted, check for new ones every 30 seconds
  const waiting = sos?.canAcceptOffers;
  useEffect(() => {
    if (!waiting) return undefined;
    const timer = setInterval(() => document.visibilityState === 'visible' && refresh(), BOARD_REFRESH_MS);
    return () => clearInterval(timer);
  }, [waiting, refresh]);

  async function saveThanks(e) {
    e.preventDefault();
    setThanksSaving(true);
    setThanksMessage('');
    try {
      const updated = await api(`/api/sos/${id}/thank-you`, { method: 'PATCH', body: { note: thanks } });
      setSos(updated);
      setThanks(updated.thankYouNote || '');
      setThanksMessage('Saved.');
    } catch (err) {
      setThanksMessage(err.message);
    } finally {
      setThanksSaving(false);
    }
  }

  async function changeStatus(status) {
    if (CONFIRM[status] && !window.confirm(CONFIRM[status])) return;
    setBusy(status);
    setError('');
    try {
      const updated = await api(`/api/sos/${id}/status`, {
        method: 'PATCH',
        body: { status, responderNote: note },
      });
      setSos(updated);
      setNote(updated.responderNote || '');
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy('');
    }
  }

  async function handleDelete() {
    if (!window.confirm('Delete this SOS request from your history? This cannot be undone.')) return;
    setBusy('DELETE');
    setError('');
    try {
      await api(`/api/sos/${id}`, { method: 'DELETE' });
      router.push('/sos');
    } catch (e) {
      setError(e.message);
      setBusy('');
    }
  }

  const back = (
    <Link href="/sos" className="text-sm font-semibold text-brand-700 hover:underline">
      ← Back to SOS requests
    </Link>
  );

  if (loadError) {
    return (
      <div className="space-y-4">
        {back}
        <div className="card flex flex-col items-center gap-3 p-10 text-center">
          <span className="text-5xl" aria-hidden>
            🔍
          </span>
          <p className="text-sm text-slate-600">{loadError}</p>
        </div>
      </div>
    );
  }
  if (!sos) return <Spinner />;

  const type = ASSISTANCE_META[sos.assistanceType] || ASSISTANCE_META.OTHER;
  const point = sos.latitude != null && sos.longitude != null ? { lat: sos.latitude, lng: sos.longitude } : null;
  const active = sos.allowedNextStatuses.length > 0;

  return (
    <div className="space-y-4">
      {back}

      <div className="grid gap-5 lg:grid-cols-[1fr_340px]">
        <div className="min-w-0 space-y-4">
          {sos.responderFirstName && (
            <section
              role="status"
              className="card flex flex-wrap items-start gap-3 border-l-4 border-l-brand-600 bg-brand-50/50 p-4"
            >
              <span aria-hidden className="text-2xl">
                {sos.status === 'RESOLVED' ? '💚' : '🚗'}
              </span>
              <div className="min-w-0 flex-1">
                <p className="font-extrabold text-slate-900">
                  {sos.status === 'ACKNOWLEDGED'
                    ? `Help is on the way from ${sos.responderFirstName}`
                    : `${sos.responderFirstName} responded to this request`}
                </p>
                {sos.acceptedOffer?.etaMinutes != null && (
                  <p className="text-xs font-semibold text-slate-600">⏱ {etaLabel(sos.acceptedOffer.etaMinutes)}</p>
                )}
                {sos.acceptedOffer?.message && (
                  <p className="mt-1 text-sm text-slate-700">&ldquo;{sos.acceptedOffer.message}&rdquo;</p>
                )}
                {sos.acceptedAt && (
                  <p className="mt-1 text-[11px] text-slate-500">
                    Accepted {formatDateTime(sos.acceptedAt)}. {sos.responderFirstName} can see your address and phone
                    number while the request is active.
                  </p>
                )}
              </div>
            </section>
          )}

          <section className="card overflow-hidden">
            <div className={`flex flex-wrap items-start gap-3 p-5 ${active ? 'border-t-4 border-red-600' : 'border-t-4 border-slate-200'}`}>
              <span aria-hidden className="flex h-12 w-12 items-center justify-center rounded-xl bg-red-50 text-2xl">
                {type.icon}
              </span>
              <div className="min-w-0 flex-1">
                <div className="flex flex-wrap items-center gap-1.5">
                  <UrgencyBadge urgency={sos.urgency} />
                  <StatusBadge status={sos.status} />
                </div>
                <h1 className="mt-1 text-2xl font-extrabold text-slate-900">{type.label}</h1>
                <p className="text-xs text-slate-500">
                  Sent {formatDateTime(sos.createdAt)}
                  {sos.updatedAt && sos.updatedAt !== sos.createdAt ? ` · updated ${formatDateTime(sos.updatedAt)}` : ''}
                  {sos.resolvedAt ? ` · resolved ${formatDateTime(sos.resolvedAt)}` : ''}
                </p>
              </div>
            </div>

            <dl className="divide-y divide-slate-100 px-5 pb-4">
              <Row label="What happened">
                <span className="whitespace-pre-line">{sos.description}</span>
              </Row>
              <Row label="Address">
                {sos.incidentAddress}
                {sos.publicArea && (
                  <span className="block text-[11px] text-slate-400">
                    The Community board shows only &ldquo;{sos.publicArea}&rdquo;.
                  </span>
                )}
              </Row>
              {sos.landmark && <Row label="Landmark">{sos.landmark}</Row>}
              <Row label="Coordinates">
                {point ? `${sos.latitude.toFixed(5)}, ${sos.longitude.toFixed(5)}` : 'Not given'}
                {' · '}
                <a href={mapsLink(sos)} target="_blank" rel="noreferrer" className="font-semibold text-brand-700 hover:underline">
                  Open in Google Maps
                </a>
              </Row>
              <Row label="Contact">
                {sos.contactName} ·{' '}
                <a href={`tel:${sos.contactPhone.replace(/[^0-9+]/g, '')}`} className="font-semibold text-brand-700 hover:underline">
                  {sos.contactPhone}
                </a>
              </Row>
              {sos.responderNote && <Row label="Note">{sos.responderNote}</Row>}
            </dl>

            {point && (
              <div className="px-5 pb-5">
                <SosMap point={point} className="h-56" label="Incident location" />
              </div>
            )}
          </section>

          <SosOffersPanel sos={sos} onChanged={setSos} onRefresh={refresh} refreshing={refreshing} />

          {sos.status === 'RESOLVED' && (
            <section className="card p-5" aria-labelledby="sos-thanks-title">
              <h2 id="sos-thanks-title" className="text-lg font-extrabold text-slate-900">
                💚 Thank-you note
              </h2>
              <p className="mb-3 text-xs text-slate-500">
                Optional. Shown on the request{sos.responderFirstName ? ` to ${sos.responderFirstName}` : ''}.
              </p>
              <form onSubmit={saveThanks} className="space-y-2">
                <label htmlFor="sos-thanks" className="sr-only">
                  Thank-you note
                </label>
                <textarea
                  id="sos-thanks"
                  className="input min-h-[70px]"
                  maxLength={OFFER_LIMITS.thankYou}
                  value={thanks}
                  onChange={(e) => setThanks(e.target.value)}
                  placeholder="e.g. Thank you so much, Luna is safe and recovering!"
                />
                <div className="flex items-center gap-3">
                  <button type="submit" disabled={thanksSaving} className="btn-primary">
                    {thanksSaving ? 'Saving…' : 'Save note'}
                  </button>
                  <span role="status" className="text-xs text-slate-500">
                    {thanksMessage}
                  </span>
                </div>
              </form>
            </section>
          )}

          <FirstAidTip tip={sos.firstAidTip} type={sos.assistanceType} />
        </div>

        <aside className="space-y-4">
          <section className="card p-4" aria-labelledby="sos-pet-title">
            <h2 id="sos-pet-title" className="mb-3 text-xs font-bold uppercase tracking-wide text-slate-400">
              Pet at the time of the SOS
            </h2>
            <div className="flex items-center gap-3">
              <PetAvatar photoUrl={sos.petPhotoUrl} species={sos.species} name={sos.petName} size="h-14 w-14" />
              <div>
                <p className="font-bold text-slate-900">{sos.petName}</p>
                <p className="text-xs text-slate-500">{petLine(sos)}</p>
              </div>
            </div>
          </section>

          <section className="card space-y-3 p-4" aria-labelledby="sos-actions-title">
            <h2 id="sos-actions-title" className="text-xs font-bold uppercase tracking-wide text-slate-400">
              Actions
            </h2>
            {error && (
              <p role="alert" className="rounded-lg bg-red-50 px-3 py-2 text-xs text-red-700">
                {error}
              </p>
            )}

            {active ? (
              <>
                <div>
                  <label className="label" htmlFor="sos-note">
                    Note (optional)
                  </label>
                  <textarea
                    id="sos-note"
                    className="input min-h-[70px]"
                    value={note}
                    onChange={(e) => setNote(e.target.value)}
                    maxLength={LIMITS.note}
                    placeholder="e.g. Vet at Dhaka Pet Care is expecting us"
                  />
                </div>
                <div className="flex flex-col gap-2">
                  {sos.allowedNextStatuses.map((st) => (
                    <button
                      key={st}
                      type="button"
                      disabled={Boolean(busy)}
                      onClick={() => changeStatus(st)}
                      className={`${STATUS_ACTIONS[st]?.className || 'btn-outline'} w-full`}
                    >
                      {busy === st ? 'Saving…' : STATUS_ACTIONS[st]?.label || st}
                    </button>
                  ))}
                </div>
              </>
            ) : (
              <p className="text-sm text-slate-500">
                This request is {sos.status.toLowerCase()} and can no longer change.
              </p>
            )}

            {sos.editable && (
              <Link href={`/sos/${sos.id}/edit`} className="btn-outline w-full">
                ✏️ Edit request
              </Link>
            )}
            {sos.deletable && (
              <button
                type="button"
                onClick={handleDelete}
                disabled={Boolean(busy)}
                className="btn-outline w-full !border-red-200 !text-red-700 hover:!bg-red-50"
              >
                {busy === 'DELETE' ? 'Deleting…' : 'Delete from history'}
              </button>
            )}
          </section>

          <section className="card space-y-2 p-4">
            <Link href="/nearby" className="btn-outline w-full">
              🏥 Find nearby vets
            </Link>
            <a href="tel:" className="btn-outline w-full">
              📞 Call
            </a>
            <p className="text-[11px] text-slate-500">This app does not replace calling a vet.</p>
          </section>
        </aside>
      </div>
    </div>
  );
}
