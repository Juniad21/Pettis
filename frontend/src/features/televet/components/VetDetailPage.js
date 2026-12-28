// One vet and the form to ask for a consultation.
// Feature: Tele-Vet.
// FLOW: GET /api/vets/{id} shows the vet. "Send my question" -> POST /api/consultations -> ConsultationService.create
//       -> table consultations -> opens the new consultation.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams, useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import { VET_DISCLAIMER, formatFee, localDateTimeNow } from '@/lib/careFormat';
import { Disclaimer, EmptyState, ErrorBanner, FieldError, Stars, VerifiedBadge } from '@/components/ui/CareUi';
import Spinner from '@/components/ui/Spinner';
import Button from '@/components/ui/Button';
import OptionCards from '@/components/ui/OptionCards';
import { speciesEmoji } from '@/lib/media';
import DateTimeBadge from '@/components/ui/DateTimeBadge';

export default function VetProfilePage() {
  const { id } = useParams();
  const router = useRouter();
  const { isVet } = useAuth();
  const [vet, setVet] = useState(null);
  const [pets, setPets] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);
  // MODIFY: a new input needs a key here, a line in the body of submit, and the input in the form below
  const [form, setForm] = useState({ petId: '', concern: '', preferredTime: '' });
  const [fieldErrors, setFieldErrors] = useState({});
  const [formError, setFormError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    api(`/api/vets/${id}`)
      .then((v) => {
        if (cancelled) return;
        setVet(v);
        setError('');
      })
      .catch((e) => !cancelled && setError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [id, reloadKey]);

  // Vets cannot request consultations, so they do not need the pet list
  useEffect(() => {
    if (isVet) return;
    api('/api/pets')
      .then((list) => {
        setPets(list);
        if (list.length === 1) setForm((f) => ({ ...f, petId: String(list[0].id) }));
      })
      .catch(() => setPets([]));
  }, [isVet]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);
  const set = (key) => (e) => setForm((f) => ({ ...f, [key]: e.target.value }));

  async function submit(e) {
    e.preventDefault();
    setFieldErrors({});
    setFormError('');
    const errors = {};
    if (!form.petId) errors.petId = 'Please choose one of your pets';
    const concern = form.concern.trim();
    if (concern.length < 10) errors.concern = 'Describe the concern in at least 10 characters';
    if (concern.length > 1000) errors.concern = 'Concern must be at most 1000 characters';
    if (form.preferredTime && new Date(form.preferredTime) <= new Date()) {
      errors.preferredTime = 'Preferred time must be in the future';
    }
    if (Object.keys(errors).length) {
      setFieldErrors(errors);
      return;
    }
    setSubmitting(true);
    try {
      // The names in body must be the same as in CreateConsultationRequest (ConsultationDtos.java)
      const created = await api('/api/consultations', {
        method: 'POST',
        body: {
          vetId: Number(id),
          petId: Number(form.petId),
          concern,
          preferredTime: form.preferredTime ? new Date(form.preferredTime).toISOString() : null,
        },
      });
      router.push(`/consultations/${created.id}`);
    } catch (err) {
      setFormError(err.message);
      setFieldErrors(err.fieldErrors || {});
      setSubmitting(false);
    }
  }

  if (loading && !vet) return <Spinner />;
  if (error && !vet) {
    return (
      <div className="space-y-4">
        <ErrorBanner message={error} onRetry={reload} />
      </div>
    );
  }

  return (
    <div className="space-y-6">
      <div className="grid gap-6 lg:grid-cols-3">
        <section className="card space-y-4 p-6 lg:col-span-2">
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div className="flex items-center gap-4">
              <span className="flex h-16 w-16 items-center justify-center rounded-full bg-brand-100 text-2xl font-bold text-brand-800">
                {vet.fullName?.trim()?.[0]?.toUpperCase() || '?'}
              </span>
              <div>
                <h1 className="text-2xl font-extrabold text-brand-900">{vet.fullName}</h1>
                <p className="text-sm text-slate-600">{vet.clinicName}</p>
                <div className="mt-1">
                  <Stars value={vet.averageRating} count={vet.ratingCount} />
                </div>
              </div>
            </div>
            <div className="flex flex-col items-end gap-1">
              <VerifiedBadge verified={vet.verified} />
              {vet.available ? (
                <span className="badge bg-mint-100 text-brand-800">Taking consultations</span>
              ) : (
                <span className="badge bg-slate-100 text-slate-600">Not available right now</span>
              )}
            </div>
          </div>

          <dl className="grid gap-3 text-sm sm:grid-cols-2">
            <Info label="Specialization" value={vet.specialization || 'General practice'} />
            <Info label="Experience" value={vet.experienceYears != null ? `${vet.experienceYears} years` : 'Not listed'} />
            <Info label="Consultation fee" value={formatFee(vet.consultationFee)} hint="Paid directly to the vet; Pettis takes no payments." />
            <Info label="Languages" value={vet.languages || 'Not listed'} />
            <Info label="License number" value={vet.licenseNumber} />
          </dl>

          {vet.bio && (
            <div>
              <h2 className="text-sm font-bold text-brand-900">About</h2>
              <p className="mt-1 whitespace-pre-line text-sm text-slate-600">{vet.bio}</p>
            </div>
          )}

          <div>
            <h2 className="text-sm font-bold text-brand-900">Recent reviews</h2>
            {vet.recentReviews.length === 0 ? (
              <p className="mt-1 text-sm text-slate-600">No reviews yet.</p>
            ) : (
              <ul className="mt-2 space-y-3">
                {vet.recentReviews.map((r, i) => (
                  <li key={i} className="rounded-lg bg-slate-50 p-3">
                    <div className="flex items-center justify-between gap-2">
                      <Stars value={r.stars} />
                      <span className="text-sm text-slate-600">
                        {r.reviewerName} · <DateTimeBadge value={r.createdAt} variant="text" dateOnly />
                      </span>
                    </div>
                    {r.review && <p className="mt-1 text-sm text-slate-700">{r.review}</p>}
                  </li>
                ))}
              </ul>
            )}
          </div>
        </section>

        <aside className="space-y-4">
          {isVet ? (
            <div className="card p-5 text-sm text-slate-600">
              Consultations are requested by pet owner accounts. Manage your own profile on{' '}
              <Link href="/vet/profile" className="font-semibold text-brand-700 hover:underline">
                My Profile
              </Link>
              .
            </div>
          ) : pets !== null && pets.length === 0 ? (
            <EmptyState emoji="dog" title="Add a pet first">
              A consultation is always about one of your pets.{' '}
              <Link href="/pets/new" className="font-semibold text-brand-700 hover:underline">
                Add a pet
              </Link>
            </EmptyState>
          ) : (
            <form onSubmit={submit} className="card space-y-4 p-5" noValidate>
              <h2 className="section-title">Ask this vet</h2>
              {!vet.available && (
                <p className="rounded-lg bg-slate-100 px-3 py-2 text-sm text-slate-600">
                  This vet is not taking new consultations right now.
                </p>
              )}
              <OptionCards
                legend="Which pet is it about?"
                options={(pets || []).map((p) => ({ value: String(p.id), label: p.name, hint: p.species, icon: speciesEmoji(p.species) }))}
                value={form.petId}
                onChange={(value) => set('petId')({ target: { value } })}
                columns={2}
                compact
                error={fieldErrors.petId}
              />
              <div>
                <label className="label" htmlFor="c-concern">
                  What is wrong?
                </label>
                <textarea
                  id="c-concern"
                  className="input min-h-[8rem]"
                  value={form.concern}
                  onChange={set('concern')}
                  maxLength={1000}
                  placeholder="Symptoms, since when, what you have tried..."
                />
                <div className="flex justify-between">
                  <FieldError errors={fieldErrors} name="concern" />
                  <span className="ml-auto mt-1 text-sm text-slate-600">{form.concern.length}/1000</span>
                </div>
              </div>
              <div>
                <label className="label" htmlFor="c-time">
                  Preferred time (optional)
                </label>
                <input
                  id="c-time"
                  type="datetime-local"
                  className="input"
                  value={form.preferredTime}
                  min={localDateTimeNow()}
                  onChange={set('preferredTime')}
                />
                <FieldError errors={fieldErrors} name="preferredTime" />
              </div>
              {/* MODIFY: new input, for example a checkbox. Start with urgent: false, send urgent: form.urgent
                  <label className="flex items-center gap-2">
                    <input type="checkbox" checked={form.urgent} onChange={(e) => setForm((f) => ({ ...f, urgent: e.target.checked }))} />
                    This is urgent
                  </label> */}
              <FieldError errors={fieldErrors} name="vetId" />
              {formError && !Object.keys(fieldErrors).length && (
                <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{formError}</p>
              )}
              <Button type="submit" variant="info" icon="stethoscope" full loading={submitting} disabled={!vet.available}>
                Send my question
              </Button>
            </form>
          )}
          <Disclaimer>{VET_DISCLAIMER}</Disclaimer>
        </aside>
      </div>
    </div>
  );
}

function Info({ label, value, hint }) {
  return (
    <div className="rounded-lg bg-slate-50 p-3">
      <dt className="text-xs font-semibold uppercase tracking-wide text-slate-600">{label}</dt>
      <dd className="mt-0.5 font-medium text-slate-800">{value}</dd>
      {hint && <dd className="mt-0.5 text-sm text-slate-600">{hint}</dd>}
    </div>
  );
}
