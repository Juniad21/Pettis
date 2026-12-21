// One emergency and the form to offer help.
// Feature: Emergency SOS.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams } from 'next/navigation';
import { api } from '@/lib/api';
import {
  ASSISTANCE_META,
  BOARD_REFRESH_MS,
  OFFER_LIMITS,
  etaLabel,
  petLine,
  telHref,
  validateOfferForm,
} from '@/features/sos/utils/sosFormat';
import { StatusBadge, UrgencyBadge } from '@/features/sos/components/SosBadges';
import FirstAidTip from '@/features/sos/components/FirstAidTip';
import OfferStatusBadge from '@/features/sos/components/OfferStatusBadge';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import Button from '@/components/ui/Button';
import MapView from '@/components/ui/MapView';
import { confirmAction } from '@/components/ui/Modal';
import DateTimeBadge from '@/components/ui/DateTimeBadge';

/** "I can help" form: optional message and ETA. */
function OfferForm({ sosId, onDone, onCancel }) {
  const [form, setForm] = useState({ message: '', etaMinutes: '' });
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  async function submit(e) {
    e.preventDefault();
    const problems = validateOfferForm(form);
    setFieldErrors(problems);
    if (Object.keys(problems).length) return;
    setSaving(true);
    setError('');
    try {
      await api(`/api/sos/${sosId}/offers`, {
        method: 'POST',
        body: { message: form.message, etaMinutes: form.etaMinutes === '' ? null : Number(form.etaMinutes) },
      });
      onDone();
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
      setSaving(false);
    }
  }

  return (
    <form onSubmit={submit} noValidate className="space-y-3 rounded-xl border border-danger-100 bg-danger-50 p-3">
      {error && (
        <p role="alert" className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">
          {error}
        </p>
      )}
      <div>
        <label htmlFor="offer-message" className="label">
          Message to the owner (optional)
        </label>
        <textarea
          id="offer-message"
          className="input min-h-[70px]"
          maxLength={OFFER_LIMITS.message}
          value={form.message}
          onChange={(e) => setForm((f) => ({ ...f, message: e.target.value }))}
          placeholder="e.g. I'm a vet nurse and have a car, I can drive you to the clinic."
          aria-invalid={Boolean(fieldErrors.message)}
          aria-describedby={fieldErrors.message ? 'offer-message-error' : undefined}
        />
        {fieldErrors.message && (
          <p id="offer-message-error" className="mt-1 text-sm text-danger-700">
            {fieldErrors.message}
          </p>
        )}
      </div>
      <div>
        <label htmlFor="offer-eta" className="label">
          How many minutes until you can be there? (optional)
        </label>
        <input
          id="offer-eta"
          type="number"
          inputMode="numeric"
          min={OFFER_LIMITS.etaMin}
          max={OFFER_LIMITS.etaMax}
          className="input !w-32"
          value={form.etaMinutes}
          onChange={(e) => setForm((f) => ({ ...f, etaMinutes: e.target.value }))}
          aria-invalid={Boolean(fieldErrors.etaMinutes)}
          aria-describedby={fieldErrors.etaMinutes ? 'offer-eta-error' : undefined}
        />
        {fieldErrors.etaMinutes && (
          <p id="offer-eta-error" className="mt-1 text-sm text-danger-700">
            {fieldErrors.etaMinutes}
          </p>
        )}
      </div>
      <div className="flex gap-2">
        <button
          type="submit"
          disabled={saving}
          className="btn-danger min-h-[56px] flex-1"
        >
          {saving ? 'Sending…' : 'Send offer'}
        </button>
        <button type="button" onClick={onCancel} className="btn-outline">
          Cancel
        </button>
      </div>
    </form>
  );
}

export default function SosBoardDetailPage() {
  const { id } = useParams();
  const [detail, setDetail] = useState(null);
  const [loadError, setLoadError] = useState('');
  const [error, setError] = useState('');
  const [showForm, setShowForm] = useState(false);
  const [busy, setBusy] = useState(false);

  const load = useCallback(
    () =>
      api(`/api/sos/board/${id}`)
        .then((d) => {
          setDetail(d);
          setLoadError('');
        })
        .catch((e) =>
          setLoadError(e.status === 404 ? 'This SOS request is no longer on the board, or it does not exist.' : e.message)
        ),
    [id]
  );

  useEffect(() => {
    load();
  }, [load]);

  // Keep checking while something can still change for this viewer (e.g. the owner accepting the offer)
  const live = detail && (detail.request.status === 'OPEN' || detail.request.status === 'ACKNOWLEDGED');
  useEffect(() => {
    if (!live) return undefined;
    const timer = setInterval(() => document.visibilityState === 'visible' && load(), BOARD_REFRESH_MS);
    return () => clearInterval(timer);
  }, [live, load]);

  async function withdraw() {
    if (!(await confirmAction('Withdraw your offer of help?'))) return;
    setBusy(true);
    setError('');
    try {
      await api(`/api/sos/${id}/offers/${detail.myOffer.id}`, { method: 'DELETE' });
      await load();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  const back = (
    <Link href="/sos/board" className="back-link">
      ← Back to the board
    </Link>
  );

  if (loadError) {
    return (
      <div className="space-y-4">
        {back}
        <div className="card flex flex-col items-center gap-3 p-10 text-center">
          <span className="text-5xl" aria-hidden>
            <Emoji name="search" decorative />
          </span>
          <p className="text-sm text-slate-600">{loadError}</p>
        </div>
      </div>
    );
  }
  if (!detail) return <Spinner />;

  const r = detail.request;
  const type = ASSISTANCE_META[r.assistanceType] || ASSISTANCE_META.OTHER;
  const mine = detail.myOffer;
  const c = detail.contact;

  if (detail.viewerRole === 'OWNER') {
    return (
      <div className="space-y-4">
        {back}
        <div className="card p-6 text-center">
          <p className="text-sm text-slate-600">This is your own request. Offers and contact details are on its page.</p>
          <Link href={`/sos/${r.id}`} className="btn-primary mt-3">
            Open my request
          </Link>
        </div>
      </div>
    );
  }

  return (
    <div className="space-y-4">
      {back}

      <div className="grid gap-5 lg:grid-cols-[1fr_340px]">
        <div className="min-w-0 space-y-4">
          {detail.viewerRole === 'RESPONDER' && c && (
            <section
              aria-labelledby="sos-contact-title"
              className="card overflow-hidden ring-2 ring-brand-500"
            >
              <div className="bg-brand-700 px-5 py-3 text-white">
                <h2 id="sos-contact-title" className="font-extrabold">
                  <Emoji name="check" decorative /> {r.ownerFirstName} accepted your help
                </h2>
                <p className="text-sm text-brand-100">
                  These details are shared only with you. Please keep them private.
                </p>
              </div>
              <dl className="grid gap-3 p-5 sm:grid-cols-2">
                <div className="sm:col-span-2">
                  <dt className="text-sm font-semibold text-slate-600">Exact address</dt>
                  <dd className="text-sm font-bold text-slate-900">{c.incidentAddress}</dd>
                  {c.landmark && <dd className="text-sm text-slate-600">Landmark: {c.landmark}</dd>}
                </div>
                <div>
                  <dt className="text-sm font-semibold text-slate-600">Contact</dt>
                  <dd className="text-sm text-slate-900">{c.contactName}</dd>
                  <dd>
                    <a href={telHref(c.contactPhone)} className="text-btn !text-lg !font-extrabold">
                      <Emoji name="phone" decorative /> {c.contactPhone}
                    </a>
                  </dd>
                </div>
                <div>
                  <dt className="text-sm font-semibold text-slate-600">Map</dt>
                  <dd className="mt-1">
                    <MapView lat={c.latitude} lng={c.longitude} address={c.incidentAddress} label="Where the pet is" />
                  </dd>
                </div>
              </dl>
            </section>
          )}

          <section className="card overflow-hidden">
            <div className="flex flex-wrap items-start gap-3 border-t-4 border-danger-600 p-5">
              <span aria-hidden className="flex h-12 w-12 items-center justify-center rounded-xl bg-danger-50 text-2xl">
                <Emoji name={type.icon} decorative />
              </span>
              <div className="min-w-0 flex-1">
                <div className="flex flex-wrap items-center gap-1.5">
                  <UrgencyBadge urgency={r.urgency} />
                  <StatusBadge status={r.status} />
                  {r.helpOnTheWay && <span className="badge bg-mint-100 text-brand-700">Help on the way</span>}
                </div>
                <h1 className="mt-1 text-2xl font-extrabold text-brand-900">
                  {type.label} · {r.petName}
                </h1>
                <p className="text-sm text-slate-600">
                  Posted by {r.ownerFirstName} · <DateTimeBadge value={r.createdAt} variant="text" />
                </p>
              </div>
            </div>
            <dl className="divide-y divide-slate-100 px-5 pb-4">
              <div className="grid gap-0.5 py-2 sm:grid-cols-[140px_1fr] sm:gap-3">
                <dt className="text-sm font-semibold text-slate-600">What happened</dt>
                <dd className="whitespace-pre-line text-sm text-slate-800">{r.description}</dd>
              </div>
              <div className="grid gap-0.5 py-2 sm:grid-cols-[140px_1fr] sm:gap-3">
                <dt className="text-sm font-semibold text-slate-600">Pet</dt>
                <dd className="text-sm text-slate-800">
                  {r.petName} <span className="text-slate-600">({petLine(r)})</span>
                </dd>
              </div>
              <div className="grid gap-0.5 py-2 sm:grid-cols-[140px_1fr] sm:gap-3">
                <dt className="text-sm font-semibold text-slate-600">Area</dt>
                <dd className="text-sm text-slate-800">
                  {r.area}
                  {!c && (
                    <span className="block text-sm text-slate-600">
                      Approximate. The exact address is shared only with the helper the owner accepts.
                    </span>
                  )}
                </dd>
              </div>
              <div className="grid gap-0.5 py-2 sm:grid-cols-[140px_1fr] sm:gap-3">
                <dt className="text-sm font-semibold text-slate-600">Offers</dt>
                <dd className="text-sm text-slate-800">{r.offersCount}</dd>
              </div>
            </dl>
          </section>

          {detail.thankYouNote && (
            <section className="card border-l-4 border-l-brand-500 p-4">
              <h2 className="text-sm font-extrabold text-brand-900"><Emoji name="heart-green" decorative /> A note from {r.ownerFirstName}</h2>
              <p className="mt-1 text-sm text-slate-700">{detail.thankYouNote}</p>
            </section>
          )}

          <FirstAidTip tip={detail.firstAidTip} type={r.assistanceType} />
        </div>

        <aside className="space-y-4">
          <section className="card space-y-3 p-4" aria-labelledby="board-help-title">
            <h2 id="board-help-title" className="text-xs font-bold uppercase tracking-wide text-slate-600">
              Can you help?
            </h2>
            {error && (
              <p role="alert" className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">
                {error}
              </p>
            )}

            {mine && (
              <div className="rounded-xl bg-slate-50 p-3 text-sm">
                <p className="flex flex-wrap items-center gap-2 font-semibold text-slate-800">
                  Your offer <OfferStatusBadge status={mine.status} />
                </p>
                {mine.etaMinutes != null && <p className="text-sm text-slate-600"><Emoji name="stopwatch" decorative /> {etaLabel(mine.etaMinutes)}</p>}
                {mine.message && <p className="mt-1 text-sm text-slate-600">{mine.message}</p>}
                {mine.status === 'PENDING' && (
                  <p className="mt-2 text-sm text-slate-600">
                    {r.ownerFirstName} will see your first name and message. If they accept, the exact address and phone
                    number appear here. This page checks every 30 seconds.
                  </p>
                )}
                {mine.status === 'DECLINED' && (
                  <p className="mt-2 text-sm text-slate-600">
                    {r.helpOnTheWay ? 'The owner accepted another helper. Thank you for offering!' : 'This request was closed.'}
                  </p>
                )}
              </div>
            )}

            {mine?.status === 'PENDING' && (
              <button type="button" onClick={withdraw} disabled={busy} className="btn-outline w-full">
                {busy ? 'Withdrawing…' : 'Withdraw my offer'}
              </button>
            )}

            {detail.canOffer &&
              (showForm ? (
                <OfferForm
                  sosId={r.id}
                  onCancel={() => setShowForm(false)}
                  onDone={() => {
                    setShowForm(false);
                    load();
                  }}
                />
              ) : (
                <Button variant="danger" icon="raised-hand" full onClick={() => setShowForm(true)}>
                  I can help
                </Button>
              ))}

            {!detail.canOffer && !mine && (
              <p className="text-sm text-slate-600">
                {r.helpOnTheWay ? 'Someone is already on the way to help.' : 'This request is not taking offers right now.'}
              </p>
            )}
          </section>

          <section className="card space-y-2 p-4">
            <Link href="/nearby" className="btn-outline w-full">
              <Emoji name="hospital" decorative /> Find nearby vets
            </Link>
            <p className="text-sm text-slate-600">
              Offering help is voluntary. Stay safe, and do not give a pet any medicine unless a vet tells you to.
            </p>
          </section>
        </aside>
      </div>
    </div>
  );
}
