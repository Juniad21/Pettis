'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams, useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import { localDateTimeNow } from '@/lib/careFormat';
import { formatDuration, formatPrice, localToIso, providerTypeMeta } from '@/lib/serviceFormat';
import { EmptyState, ErrorBanner, FieldError, Stars } from '@/components/care/CareUi';
import Spinner from '@/components/Spinner';
import { timeAgo } from '@/lib/format';

export default function ProviderDetailPage() {
  const { id } = useParams();
  const router = useRouter();
  const { isProvider, isVet } = useAuth();
  const [provider, setProvider] = useState(null);
  const [pets, setPets] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [notFound, setNotFound] = useState(false);
  const [reloadKey, setReloadKey] = useState(0);

  const [form, setForm] = useState({ offeringId: '', petId: '', preferredTime: '', notes: '' });
  const [fieldErrors, setFieldErrors] = useState({});
  const [formError, setFormError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const canBook = !isProvider && !isVet;

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    Promise.all([api(`/api/services/providers/${id}`), canBook ? api('/api/pets') : Promise.resolve([])])
      .then(([p, myPets]) => {
        if (cancelled) return;
        setProvider(p);
        setPets(myPets || []);
        setError('');
        setForm((f) => ({
          ...f,
          offeringId: f.offeringId || (p.offerings?.[0]?.id ? String(p.offerings[0].id) : ''),
          petId: f.petId || (myPets?.[0]?.id ? String(myPets[0].id) : ''),
        }));
      })
      .catch((e) => {
        if (cancelled) return;
        if (e.status === 404) setNotFound(true);
        else setError(e.message);
      })
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [id, canBook, reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);
  const set = (key) => (e) => setForm((f) => ({ ...f, [key]: e.target.value }));

  async function book(e) {
    e.preventDefault();
    setFieldErrors({});
    setFormError('');
    setSubmitting(true);
    try {
      await api('/api/bookings', {
        method: 'POST',
        body: {
          providerId: Number(id),
          offeringId: form.offeringId ? Number(form.offeringId) : null,
          petId: form.petId ? Number(form.petId) : null,
          preferredTime: localToIso(form.preferredTime),
          notes: form.notes,
        },
      });
      router.push('/bookings');
    } catch (err) {
      setFormError(err.message);
      setFieldErrors(err.fieldErrors || {});
      setSubmitting(false);
    }
  }

  if (loading && !provider) return <Spinner />;
  if (notFound) {
    return (
      <EmptyState emoji="🔎" title="Provider not found">
        <Link href="/services" className="font-semibold text-brand-700 hover:underline">
          Back to services
        </Link>
      </EmptyState>
    );
  }
  if (!provider) return <ErrorBanner message={error || 'Could not load this provider'} onRetry={reload} />;

  const meta = providerTypeMeta(provider.type);
  const offerings = provider.offerings || [];
  const chosen = offerings.find((o) => String(o.id) === form.offeringId);

  return (
    <div className="space-y-6">
      <Link href="/services" className="text-sm font-semibold text-brand-700 hover:underline">
        ← All services
      </Link>

      <div className="card overflow-hidden">
        {provider.photoUrl ? (
          // eslint-disable-next-line @next/next/no-img-element
          <img src={provider.photoUrl} alt="" className="h-52 w-full object-cover" />
        ) : (
          <div className="flex h-40 w-full items-center justify-center bg-brand-50 text-6xl" aria-hidden="true">
            {meta.emoji}
          </div>
        )}
        <div className="space-y-2 p-5">
          <div className="flex flex-wrap items-center gap-2">
            <h1 className="text-2xl font-extrabold text-slate-900">{provider.businessName}</h1>
            <span className="badge bg-brand-50 text-brand-700">{meta.label}</span>
            {!provider.active && <span className="badge bg-slate-100 text-slate-500">Not taking bookings</span>}
          </div>
          <Stars value={provider.averageRating} count={provider.ratingCount} />
          {provider.description && <p className="text-sm text-slate-700">{provider.description}</p>}
          <div className="flex flex-wrap gap-x-4 gap-y-1 text-sm text-slate-600">
            <span>📍 {[provider.address, provider.area, provider.city].filter(Boolean).join(', ')}</span>
            {provider.openingHours && <span>🕒 {provider.openingHours}</span>}
            {provider.phone && <span>📞 {provider.phone}</span>}
          </div>
        </div>
      </div>

      <div className="grid gap-6 lg:grid-cols-5">
        <div className="space-y-6 lg:col-span-3">
          <section className="card p-5">
            <h2 className="text-lg font-bold text-slate-900">Services</h2>
            {offerings.length === 0 ? (
              <p className="mt-2 text-sm text-slate-500">This provider has not listed any services yet.</p>
            ) : (
              <ul className="mt-3 divide-y divide-slate-100">
                {offerings.map((o) => (
                  <li key={o.id} className="flex items-start justify-between gap-3 py-3">
                    <div>
                      <p className="font-semibold text-slate-800">{o.name}</p>
                      {o.description && <p className="text-sm text-slate-500">{o.description}</p>}
                      <p className="text-xs text-slate-400">{formatDuration(o.durationMinutes)}</p>
                    </div>
                    <span className="shrink-0 font-semibold text-slate-800">{formatPrice(o.price)}</span>
                  </li>
                ))}
              </ul>
            )}
          </section>

          <section className="card p-5">
            <h2 className="text-lg font-bold text-slate-900">Recent reviews</h2>
            {(provider.reviews || []).length === 0 ? (
              <p className="mt-2 text-sm text-slate-500">No reviews yet.</p>
            ) : (
              <ul className="mt-3 space-y-3">
                {provider.reviews.map((r, i) => (
                  <li key={i} className="rounded-lg bg-slate-50 p-3">
                    <div className="flex items-center justify-between">
                      <Stars value={r.stars} />
                      <span className="text-xs text-slate-400">{timeAgo(r.createdAt)}</span>
                    </div>
                    {r.comment && <p className="mt-1 text-sm text-slate-700">{r.comment}</p>}
                    <p className="mt-1 text-xs text-slate-500">— {r.ownerName}</p>
                  </li>
                ))}
              </ul>
            )}
          </section>
        </div>

        <aside className="lg:col-span-2">
          <form onSubmit={book} className="card space-y-4 p-5">
            <h2 className="text-lg font-bold text-slate-900">Request a booking</h2>
            {!canBook ? (
              <p className="text-sm text-slate-500">Only pet owner accounts can request bookings.</p>
            ) : !provider.active ? (
              <p className="text-sm text-slate-500">This provider is not taking bookings right now.</p>
            ) : offerings.length === 0 ? (
              <p className="text-sm text-slate-500">There is nothing to book yet.</p>
            ) : pets.length === 0 ? (
              <p className="text-sm text-slate-500">
                Add a pet first.{' '}
                <Link href="/pets/new" className="font-semibold text-brand-700 hover:underline">
                  Add a pet
                </Link>
              </p>
            ) : (
              <>
                <div>
                  <label className="label" htmlFor="bk-offering">
                    Service
                  </label>
                  <select id="bk-offering" className="input" value={form.offeringId} onChange={set('offeringId')}>
                    {offerings.map((o) => (
                      <option key={o.id} value={o.id}>
                        {o.name} · {formatPrice(o.price)}
                      </option>
                    ))}
                  </select>
                  {chosen && (
                    <p className="mt-1 text-[11px] text-slate-500">Takes about {formatDuration(chosen.durationMinutes)}</p>
                  )}
                  <FieldError errors={fieldErrors} name="offeringId" />
                </div>
                <div>
                  <label className="label" htmlFor="bk-pet">
                    Pet
                  </label>
                  <select id="bk-pet" className="input" value={form.petId} onChange={set('petId')}>
                    {pets.map((p) => (
                      <option key={p.id} value={p.id}>
                        {p.name} ({p.species})
                      </option>
                    ))}
                  </select>
                  <FieldError errors={fieldErrors} name="petId" />
                </div>
                <div>
                  <label className="label" htmlFor="bk-time">
                    Preferred date and time
                  </label>
                  <input
                    id="bk-time"
                    type="datetime-local"
                    className="input"
                    min={localDateTimeNow()}
                    value={form.preferredTime}
                    onChange={set('preferredTime')}
                    required
                  />
                  <FieldError errors={fieldErrors} name="preferredTime" />
                </div>
                <div>
                  <label className="label" htmlFor="bk-notes">
                    Notes (optional)
                  </label>
                  <textarea
                    id="bk-notes"
                    className="input min-h-[80px]"
                    value={form.notes}
                    onChange={set('notes')}
                    maxLength={500}
                    placeholder="Anything the provider should know"
                  />
                  <FieldError errors={fieldErrors} name="notes" />
                </div>
                {formError && Object.keys(fieldErrors).length === 0 && (
                  <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{formError}</p>
                )}
                <button type="submit" className="btn-primary w-full" disabled={submitting}>
                  {submitting ? 'Sending...' : 'Send booking request'}
                </button>
                <p className="text-[11px] text-slate-500">
                  The provider confirms the time or suggests another. Pettis takes no payments.
                </p>
              </>
            )}
          </form>
        </aside>
      </div>
    </div>
  );
}
