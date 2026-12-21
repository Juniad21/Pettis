// One provider with prices, reviews and booking form.
// Feature: Services and Bookings.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams, useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import { localDateTimeNow } from '@/lib/careFormat';
import { formatDuration, formatPrice, localToIso, providerTypeMeta } from '@/features/bookings/utils/serviceFormat';
import { EmptyState, ErrorBanner, FieldError, Stars } from '@/components/ui/CareUi';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import SafeImage from '@/components/ui/SafeImage';
import Button from '@/components/ui/Button';
import { MapLink } from '@/components/ui/MapView';
import OptionCards from '@/components/ui/OptionCards';
import { speciesEmoji } from '@/lib/media';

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
      <EmptyState emoji="search-right" title="Provider not found">
        <Link href="/services" className="btn-outline">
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
      <Link href="/services" className="back-link">
        ← All services
      </Link>

      <div className="card overflow-hidden">
        {provider.photoUrl ? (
          <SafeImage src={provider.photoUrl} alt="" className="h-52 w-full" fallbackEmoji="neighbourhood" />
        ) : (
          <div className="flex h-40 w-full items-center justify-center bg-mint-100 text-6xl" aria-hidden="true">
            <Emoji name={meta.icon} decorative />
          </div>
        )}
        <div className="space-y-2 p-5">
          <div className="flex flex-wrap items-center gap-2">
            <h1 className="text-2xl font-extrabold text-brand-900">{provider.businessName}</h1>
            <span className="badge bg-mint-100 text-brand-700">{meta.label}</span>
            {!provider.active && <span className="badge bg-slate-100 text-slate-600">Not taking bookings</span>}
          </div>
          <Stars value={provider.averageRating} count={provider.ratingCount} />
          {provider.description && <p className="text-sm text-slate-700">{provider.description}</p>}
          <div className="flex flex-wrap gap-x-4 gap-y-1 text-sm text-slate-600">
            <MapLink
              address={[provider.address, provider.area, provider.city].filter(Boolean).join(', ')}
              className="inline-flex items-center gap-1 font-semibold text-brand-700 hover:underline"
            >
              {[provider.address, provider.area, provider.city].filter(Boolean).join(', ')}
            </MapLink>
            {provider.openingHours && <span><Emoji name="clock" decorative /> {provider.openingHours}</span>}
            {provider.phone && (
              <a href={`tel:${provider.phone}`} className="text-btn">
                <Emoji name="phone" decorative /> {provider.phone}
              </a>
            )}
          </div>
        </div>
      </div>

      <div className="grid gap-6 lg:grid-cols-5">
        <div className="space-y-6 lg:col-span-3">
          <section className="card p-5">
            <h2 className="text-lg font-bold text-brand-900">Services</h2>
            {offerings.length === 0 ? (
              <p className="mt-2 text-sm text-slate-600">This provider has not listed any services yet.</p>
            ) : (
              <ul className="mt-3 divide-y divide-slate-100">
                {offerings.map((o) => (
                  <li key={o.id} className="flex items-start justify-between gap-3 py-3">
                    <div>
                      <p className="font-semibold text-slate-800">{o.name}</p>
                      {o.description && <p className="text-sm text-slate-600">{o.description}</p>}
                      <p className="text-sm text-slate-600">{formatDuration(o.durationMinutes)}</p>
                    </div>
                    <span className="shrink-0 font-semibold text-slate-800">{formatPrice(o.price)}</span>
                  </li>
                ))}
              </ul>
            )}
          </section>

          <section className="card p-5">
            <h2 className="text-lg font-bold text-brand-900">Recent reviews</h2>
            {(provider.reviews || []).length === 0 ? (
              <p className="mt-2 text-sm text-slate-600">No reviews yet.</p>
            ) : (
              <ul className="mt-3 space-y-3">
                {provider.reviews.map((r, i) => (
                  <li key={i} className="rounded-lg bg-slate-50 p-3">
                    <div className="flex items-center justify-between">
                      <Stars value={r.stars} />
                      <span className="text-sm text-slate-600"><DateTimeBadge value={r.createdAt} variant="text" /></span>
                    </div>
                    {r.comment && <p className="mt-1 text-sm text-slate-700">{r.comment}</p>}
                    <p className="mt-1 text-sm text-slate-600">— {r.ownerName}</p>
                  </li>
                ))}
              </ul>
            )}
          </section>
        </div>

        <aside className="lg:col-span-2">
          <form onSubmit={book} className="card space-y-4 p-5">
            <h2 className="text-lg font-bold text-brand-900">Request a booking</h2>
            {!canBook ? (
              <p className="text-sm text-slate-600">Only pet owner accounts can request bookings.</p>
            ) : !provider.active ? (
              <p className="text-sm text-slate-600">This provider is not taking bookings right now.</p>
            ) : offerings.length === 0 ? (
              <p className="text-sm text-slate-600">There is nothing to book yet.</p>
            ) : pets.length === 0 ? (
              <p className="text-sm text-slate-600">
                Add a pet first.{' '}
                <Link href="/pets/new" className="font-semibold text-brand-700 hover:underline">
                  Add a pet
                </Link>
              </p>
            ) : (
              <>
                <OptionCards
                  legend="1. Choose a service"
                  options={offerings.map((o) => ({
                    value: String(o.id),
                    label: o.name,
                    hint: `${formatPrice(o.price)}, about ${formatDuration(o.durationMinutes)}`,
                    icon: meta.icon,
                  }))}
                  value={form.offeringId}
                  onChange={(value) => set('offeringId')({ target: { value } })}
                  columns={2}
                  error={fieldErrors.offeringId}
                />
                <OptionCards
                  legend="2. Choose your pet"
                  options={pets.map((p) => ({ value: String(p.id), label: p.name, hint: p.species, icon: speciesEmoji(p.species) }))}
                  value={String(form.petId)}
                  onChange={(value) => set('petId')({ target: { value } })}
                  columns={2}
                  compact
                  error={fieldErrors.petId}
                />
                <div>
                  <label className="label" htmlFor="bk-time">
                    3. When would you like to come?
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
                  <p className="hint">For example tomorrow at 4:30 PM.</p>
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
                  <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{formError}</p>
                )}
                <Button type="submit" variant="accent" icon="calendar" full loading={submitting}>
                  {chosen ? `Book ${chosen.name}` : 'Send booking request'}
                </Button>
                <p className="text-sm text-slate-600">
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
