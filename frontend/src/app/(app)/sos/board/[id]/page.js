'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams } from 'next/navigation';
import { api } from '@/lib/api';
import { formatDateTime, timeAgo } from '@/lib/format';
import {
  ASSISTANCE_META,
  BOARD_REFRESH_MS,
  OFFER_LIMITS,
  etaLabel,
  mapsLink,
  petLine,
  telHref,
  validateOfferForm,
} from '@/lib/sosFormat';
import { StatusBadge, UrgencyBadge } from '@/components/sos/SosBadges';
import FirstAidTip from '@/components/sos/FirstAidTip';
import OfferStatusBadge from '@/components/sos/OfferStatusBadge';
import Spinner from '@/components/Spinner';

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
    <form onSubmit={submit} noValidate className="space-y-3 rounded-xl border border-red-200 bg-red-50/40 p-3">
      {error && (
        <p role="alert" className="rounded-lg bg-red-50 px-3 py-2 text-xs text-red-700">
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
          <p id="offer-message-error" className="mt-1 text-[11px] text-red-600">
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
          <p id="offer-eta-error" className="mt-1 text-[11px] text-red-600">
            {fieldErrors.etaMinutes}
          </p>
        )}
      </div>
      <div className="flex gap-2">
        <button
          type="submit"
          disabled={saving}
          className="inline-flex flex-1 items-center justify-center rounded-lg bg-red-600 px-4 py-2.5 text-sm font-bold text-white transition hover:bg-red-700 disabled:opacity-60"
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
    if (!window.confirm('Withdraw your offer of help?')) return;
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
    <Link href="/sos/board" className="text-sm font-semibold text-brand-700 hover:underline">
      ← Back to the board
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
                  ✅ {r.ownerFirstName} accepted your help
                </h2>
                <p className="text-xs text-brand-100">
                  These details are shared only with you. Please keep them private.
                </p>
              </div>
              <dl className="grid gap-3 p-5 sm:grid-cols-2">
                <div className="sm:col-span-2">
                  <dt className="text-xs font-semibold text-slate-500">Exact address</dt>
                  <dd className="text-sm font-bold text-slate-900">{c.incidentAddress}</dd>
                  {c.landmark && <dd className="text-sm text-slate-600">Landmark: {c.landmark}</dd>}
                </div>
                <div>
                  <dt className="text-xs font-semibold text-slate-500">Contact</dt>
                  <dd className="text-sm text-slate-900">{c.contactName}</dd>
                  <dd>
                    <a href={telHref(c.contactPhone)} className="text-lg font-extrabold text-brand-700 hover:underline">
                      📞 {c.contactPhone}
                    </a>
                  </dd>
                </div>
                <div>
                  <dt className="text-xs font-semibold text-slate-500">Map</dt>
                  <dd>
                    <a
                      href={mapsLink(c)}
                      target="_blank"
                      rel="noreferrer"
                      className="btn-outline mt-1"
                    >
                      🗺️ {c.latitude != null ? 'Open the exact location' : 'Search the address'}
                    </a>
                  </dd>
                </div>
              </dl>
            </section>
          )}

          <section className="card overflow-hidden">
            <div className="flex flex-wrap items-start gap-3 border-t-4 border-red-600 p-5">
              <span aria-hidden className="flex h-12 w-12 items-center justify-center rounded-xl bg-red-50 text-2xl">
                {type.icon}
              </span>
              <div className="min-w-0 flex-1">
                <div className="flex flex-wrap items-center gap-1.5">
                  <UrgencyBadge urgency={r.urgency} />
                  <StatusBadge status={r.status} />
                  {r.helpOnTheWay && <span className="badge bg-brand-50 text-brand-700">Help on the way</span>}
                </div>
                <h1 className="mt-1 text-2xl font-extrabold text-slate-900">
                  {type.label} · {r.petName}
                </h1>
                <p className="text-xs text-slate-500">
                  Posted by {r.ownerFirstName} · {timeAgo(r.createdAt)} ({formatDateTime(r.createdAt)})
                </p>
              </div>
            </div>
            <dl className="divide-y divide-slate-100 px-5 pb-4">
              <div className="grid gap-0.5 py-2 sm:grid-cols-[140px_1fr] sm:gap-3">
                <dt className="text-xs font-semibold text-slate-500">What happened</dt>
                <dd className="whitespace-pre-line text-sm text-slate-800">{r.description}</dd>
              </div>
              <div className="grid gap-0.5 py-2 sm:grid-cols-[140px_1fr] sm:gap-3">
                <dt className="text-xs font-semibold text-slate-500">Pet</dt>
                <dd className="text-sm text-slate-800">
                  {r.petName} <span className="text-slate-500">({petLine(r)})</span>
                </dd>
              </div>
              <div className="grid gap-0.5 py-2 sm:grid-cols-[140px_1fr] sm:gap-3">
                <dt className="text-xs font-semibold text-slate-500">Area</dt>
                <dd className="text-sm text-slate-800">
                  {r.area}
                  {!c && (
                    <span className="block text-[11px] text-slate-400">
                      Approximate. The exact address is shared only with the helper the owner accepts.
                    </span>
                  )}
                </dd>
              </div>
              <div className="grid gap-0.5 py-2 sm:grid-cols-[140px_1fr] sm:gap-3">
                <dt className="text-xs font-semibold text-slate-500">Offers</dt>
                <dd className="text-sm text-slate-800">{r.offersCount}</dd>
              </div>
            </dl>
          </section>

          {detail.thankYouNote && (
            <section className="card border-l-4 border-l-brand-500 p-4">
              <h2 className="text-sm font-extrabold text-slate-900">💚 A note from {r.ownerFirstName}</h2>
              <p className="mt-1 text-sm text-slate-700">{detail.thankYouNote}</p>
            </section>
          )}

          <FirstAidTip tip={detail.firstAidTip} type={r.assistanceType} />
        </div>

        <aside className="space-y-4">
          <section className="card space-y-3 p-4" aria-labelledby="board-help-title">
            <h2 id="board-help-title" className="text-xs font-bold uppercase tracking-wide text-slate-400">
              Can you help?
            </h2>
            {error && (
              <p role="alert" className="rounded-lg bg-red-50 px-3 py-2 text-xs text-red-700">
                {error}
              </p>
            )}

            {mine && (
              <div className="rounded-xl bg-slate-50 p-3 text-sm">
                <p className="flex flex-wrap items-center gap-2 font-semibold text-slate-800">
                  Your offer <OfferStatusBadge status={mine.status} />
                </p>
                {mine.etaMinutes != null && <p className="text-xs text-slate-600">⏱ {etaLabel(mine.etaMinutes)}</p>}
                {mine.message && <p className="mt-1 text-xs text-slate-600">{mine.message}</p>}
                {mine.status === 'PENDING' && (
                  <p className="mt-2 text-[11px] text-slate-500">
                    {r.ownerFirstName} will see your first name and message. If they accept, the exact address and phone
                    number appear here. This page checks every 30 seconds.
                  </p>
                )}
                {mine.status === 'DECLINED' && (
                  <p className="mt-2 text-[11px] text-slate-500">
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
                <button
                  type="button"
                  onClick={() => setShowForm(true)}
                  className="inline-flex w-full items-center justify-center gap-2 rounded-lg bg-red-600 px-4 py-2.5 text-sm font-bold text-white shadow-sm transition hover:bg-red-700 focus:outline-none focus-visible:ring-2 focus-visible:ring-red-500/50"
                >
                  🙋 I can help
                </button>
              ))}

            {!detail.canOffer && !mine && (
              <p className="text-sm text-slate-500">
                {r.helpOnTheWay ? 'Someone is already on the way to help.' : 'This request is not taking offers right now.'}
              </p>
            )}
          </section>

          <section className="card space-y-2 p-4">
            <Link href="/nearby" className="btn-outline w-full">
              🏥 Find nearby vets
            </Link>
            <p className="text-[11px] text-slate-500">
              Offering help is voluntary. Stay safe, and do not give a pet any medicine unless a vet tells you to.
            </p>
          </section>
        </aside>
      </div>
    </div>
  );
}
