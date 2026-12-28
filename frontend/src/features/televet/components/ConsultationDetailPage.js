// One consultation with chat and rating.
// Feature: Tele-Vet.
// FLOW: GET /api/consultations/{id} -> page. The parts are ConsultationChat, VetActionsPanel and RatingBox (below).
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams } from 'next/navigation';
import { api } from '@/lib/api';
import { CONSULTATION_STATUS, VET_DISCLAIMER } from '@/lib/careFormat';
import { Disclaimer, ErrorBanner, FieldError, Stars, StatusChip, VerifiedBadge } from '@/components/ui/CareUi';
import ConsultationChat from '@/features/televet/components/ConsultationChat';
import VetActionsPanel, { PetHealthFile } from '@/features/televet/components/VetActionsPanel';
import PetAvatar from '@/components/ui/PetAvatar';
import Spinner from '@/components/ui/Spinner';
import Button from '@/components/ui/Button';
import StarPicker from '@/components/ui/StarPicker';
import Emoji from '@/components/ui/Emoji';
import { confirmAction } from '@/components/ui/Modal';
import DateTimeBadge from '@/components/ui/DateTimeBadge';

export default function ConsultationDetailPage() {
  const { id } = useParams();
  const [c, setC] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [actionError, setActionError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    api(`/api/consultations/${id}`)
      .then((res) => {
        if (cancelled) return;
        setC(res);
        setError('');
      })
      .catch((e) => !cancelled && setError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [id, reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  // MODIFY: the function of a new button copies this one. The PATCH returns the changed consultation, setC shows it.
  //   async function reopen() {
  //     try {
  //       setC(await api(`/api/consultations/${id}/reopen`, { method: 'PATCH' }));
  //     } catch (e) {
  //       setActionError(e.message);
  //     }
  //   }
  async function cancel() {
    if (!(await confirmAction('Cancel this consultation?'))) return;
    setActionError('');
    try {
      setC(await api(`/api/consultations/${id}/cancel`, { method: 'PATCH' }));
    } catch (e) {
      setActionError(e.message);
    }
  }

  if (loading && !c) return <Spinner />;
  if (error && !c) {
    return (
      <div className="space-y-4">
        <ErrorBanner message={error} onRetry={reload} />
      </div>
    );
  }

  const isOwner = c.myRole === 'OWNER';
  const isVetSide = c.myRole === 'VET';
  const chatOpen = c.status === 'ACCEPTED';

  return (
    <div className="space-y-6">
      <Disclaimer>{VET_DISCLAIMER}</Disclaimer>

      <section className="card space-y-4 p-6">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div className="flex items-center gap-4">
            <PetAvatar photoUrl={c.pet.photoUrl} species={c.pet.species} name={c.pet.name} size="h-16 w-16" />
            <div>
              <div className="flex flex-wrap items-center gap-2">
                <h1 className="text-2xl font-extrabold text-brand-900">Consultation about {c.pet.name}</h1>
                <StatusChip meta={CONSULTATION_STATUS} value={c.status} />
              </div>
              <p className="text-sm text-slate-600">
                {c.pet.species}
                {c.pet.breed ? ` · ${c.pet.breed}` : ''} · {c.pet.ageYears} yr · Requested <DateTimeBadge value={c.createdAt} variant="text" />
              </p>
            </div>
          </div>
          {c.meetingLink && (c.status === 'ACCEPTED' || c.status === 'COMPLETED') && (
            <a href={c.meetingLink} target="_blank" rel="noopener noreferrer" className="btn-primary">
              <Emoji name="video" decorative /> Join video call
            </a>
          )}
        </div>

        <div className="grid gap-3 text-sm sm:grid-cols-2">
          <div className="rounded-lg bg-slate-50 p-3">
            <p className="text-xs font-semibold uppercase tracking-wide text-slate-600">Vet</p>
            <p className="font-medium text-slate-800">
              {isOwner ? (
                <Link href={`/vets/${c.vet.id}`} className="hover:underline">
                  {c.vet.fullName}
                </Link>
              ) : (
                c.vet.fullName
              )}{' '}
              <VerifiedBadge verified={c.vet.verified} />
            </p>
            <p className="text-sm text-slate-600">
              {[c.vet.clinicName, c.vet.specialization].filter(Boolean).join(' · ')}
            </p>
          </div>
          <div className="rounded-lg bg-slate-50 p-3">
            <p className="text-xs font-semibold uppercase tracking-wide text-slate-600">Pet owner</p>
            <p className="font-medium text-slate-800">{c.owner.fullName}</p>
            {c.preferredTime && <p className="text-sm text-slate-600">Preferred time: <DateTimeBadge value={c.preferredTime} variant="text" /></p>}
          </div>
        </div>

        <div>
          <h2 className="text-sm font-bold text-brand-900">Concern</h2>
          <p className="mt-1 whitespace-pre-line text-sm text-slate-700">{c.concern}</p>
        </div>

        {c.status === 'DECLINED' && (
          <div className="rounded-lg bg-danger-50 p-3 text-sm text-danger-800">
            <p className="font-semibold">The vet declined this consultation.</p>
            {c.vetNote && <p className="mt-1">{c.vetNote}</p>}
          </div>
        )}

        {c.status === 'COMPLETED' && (
          <div className="rounded-lg border border-info-100 bg-info-50 p-4 text-sm">
            <h2 className="font-bold text-info-700">Vet&rsquo;s advice</h2>
            <p className="mt-1 whitespace-pre-line text-slate-800">{c.advice}</p>
            <p className="mt-2 text-sm text-slate-600">
              Completed <DateTimeBadge value={c.completedAt} variant="text" />
              {c.followUpDate && <> · Follow-up on <DateTimeBadge value={c.followUpDate} variant="text" dateOnly /></>}
            </p>
          </div>
        )}

        {c.status === 'REQUESTED' && isOwner && (
          <p className="rounded-lg bg-sun-50 px-3 py-2 text-sm text-sun-700">
            Waiting for the vet to accept. You will get a notification.
          </p>
        )}

        {/* MODIFY: new button. The condition says who sees it and when:
            {isVetSide && c.status === 'COMPLETED' && (
              <button type="button" className="btn-outline" onClick={reopen}>Reopen</button>
            )} */}
        {isOwner && (c.status === 'REQUESTED' || c.status === 'ACCEPTED') && (
          <button type="button" className="btn-outline" onClick={cancel}>
            Cancel consultation
          </button>
        )}
        {actionError && <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{actionError}</p>}
      </section>

      <div className="grid gap-6 lg:grid-cols-5">
        <div className="space-y-6 lg:col-span-3">
          {c.status !== 'REQUESTED' && c.status !== 'DECLINED' ? (
            <ConsultationChat consultationId={c.id} open={chatOpen} />
          ) : (
            <div className="card p-5 text-sm text-slate-600">
              {c.status === 'REQUESTED' ? 'The chat opens once the vet accepts.' : 'This consultation has no chat.'}
            </div>
          )}
        </div>
        <div className="space-y-6 lg:col-span-2">
          {isVetSide && <VetActionsPanel key={`${c.status}-${c.updatedAt}`} consultation={c} onChanged={setC} />}
          {isVetSide && (c.status === 'ACCEPTED' || c.status === 'COMPLETED') && <PetHealthFile consultationId={c.id} />}
          {isOwner && c.status === 'COMPLETED' && <RatingBox consultation={c} onRated={setC} />}
          {isVetSide && c.rating && <RatingBox consultation={c} />}
        </div>
      </div>
    </div>
  );
}

// Stars and review of the owner: POST /api/consultations/{id}/rating
function RatingBox({ consultation, onRated }) {
  const c = consultation;
  const [stars, setStars] = useState(0);
  const [review, setReview] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  if (c.rating) {
    return (
      <section className="card space-y-2 p-5">
        <h2 className="font-bold text-brand-900">{c.myRole === 'OWNER' ? 'Your rating' : 'Owner’s rating'}</h2>
        <Stars value={c.rating.stars} size="text-lg" />
        {c.rating.review && <p className="text-sm text-slate-700">{c.rating.review}</p>}
      </section>
    );
  }
  if (!c.canRate) return null;

  async function submit(e) {
    e.preventDefault();
    if (stars < 1) {
      setFieldErrors({ stars: 'Choose between 1 and 5 stars' });
      return;
    }
    setBusy(true);
    setError('');
    setFieldErrors({});
    try {
      onRated(
        await api(`/api/consultations/${c.id}/rating`, {
          method: 'POST',
          body: { stars, review: review.trim() || null },
        })
      );
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
      setBusy(false);
    }
  }

  return (
    <form onSubmit={submit} className="card space-y-3 p-5">
      <h2 className="font-bold text-brand-900">Rate this consultation</h2>
      <StarPicker value={stars} onChange={setStars} error={fieldErrors.stars} />
      <div>
        <label className="label" htmlFor="r-review">
          Review (optional)
        </label>
        <textarea
          id="r-review"
          className="input min-h-[5rem]"
          maxLength={500}
          value={review}
          onChange={(e) => setReview(e.target.value)}
          placeholder="How helpful was the advice?"
        />
        <FieldError errors={fieldErrors} name="review" />
      </div>
      {error && !Object.keys(fieldErrors).length && (
        <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>
      )}
      <Button type="submit" variant="accent" icon="star" loading={busy}>
        Send my rating
      </Button>
    </form>
  );
}
