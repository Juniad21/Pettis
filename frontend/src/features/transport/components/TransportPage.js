// Ask for a ride and see your rides.
// Feature: Pet Transport.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import ModuleTiles from '@/components/ModuleTiles';
import Button from '@/components/ui/Button';
import OptionCards from '@/components/ui/OptionCards';
import Tabs from '@/components/ui/Tabs';
import { speciesEmoji } from '@/lib/media';
import { useAuth } from '@/lib/AuthContext';
import { localDateTimeNow } from '@/lib/careFormat';
import {
  TRANSPORT_SAFETY,
  TRANSPORT_STATUS,
  TRANSPORT_TABS,
  VEHICLES,
  formatPrice,
  localToIso,
  numberOrNull } from '@/features/bookings/utils/serviceFormat';
import { Disclaimer, EmptyState, ErrorBanner, FieldError, ModuleHeader, Pager, StatusChip } from '@/components/ui/CareUi';
import PetAvatar from '@/components/ui/PetAvatar';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import { confirmAction } from '@/components/ui/Modal';
import DateTimeBadge from '@/components/ui/DateTimeBadge';

const PAGE_SIZE = 10;

const EMPTY_FORM = {
  petId: '',
  pickupAddress: '',
  pickupLat: null,
  pickupLng: null,
  destinationAddress: '',
  pickupTime: '',
  vehiclePreference: 'ANY',
  needsCarrier: false,
  ownerRidesAlong: false,
  petWeightKg: '',
  specialNeeds: '',
  budgetAmount: '',
  contactPhone: '',
};

export default function TransportPage() {
  const { user, isProvider } = useAuth();
  const [tab, setTab] = useState('ALL');
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    if (isProvider) {
      setLoading(false);
      return undefined;
    }
    let cancelled = false;
    setLoading(true);
    const params = new URLSearchParams({ page: String(page), size: String(PAGE_SIZE) });
    if (tab !== 'ALL') params.set('status', tab);
    api(`/api/transport/mine?${params}`)
      .then((res) => {
        if (cancelled) return;
        setData(res);
        setError('');
      })
      .catch((e) => !cancelled && setError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [isProvider, tab, page, reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  function replace(updated) {
    setData((d) => (d ? { ...d, items: d.items.map((t) => (t.id === updated.id ? updated : t)) } : d));
  }

  if (isProvider) {
    return (
      <EmptyState emoji="van" title="This page is for pet owners">
        <Link href="/provider/transport" className="btn-outline">
          Go to the transport board
        </Link>
      </EmptyState>
    );
  }

  const items = data?.items || [];

  return (
    <div className="space-y-6">
      <ModuleHeader
        icon="van"
        tone="blue"
        title="Pet transport"
        subtitle="Ask for a safe ride to the vet, the groomer, the airport or a new home."
      >
        <a href="#new-transport" className="btn-accent btn-lg">
          <Emoji name="van" decorative /> Ask for a ride
        </a>
      </ModuleHeader>

      <ModuleTiles of="transport" />

      <RequestForm defaultPhone={user?.phone || ''} onCreated={() => {
        setTab('ALL');
        setPage(0);
        reload();
      }} />

      <section className="space-y-4">
        <h2 className="text-xl font-bold text-brand-900">My requests</h2>
        <Tabs
          label="Show requests"
          tabs={TRANSPORT_TABS.map((t) => ({ value: t, label: t === 'ALL' ? 'All' : TRANSPORT_STATUS[t].label }))}
          value={tab}
          onChange={(t) => {
            setTab(t);
            setPage(0);
          }}
        />

        <ErrorBanner message={error} onRetry={reload} />

        {loading && !data ? (
          <Spinner />
        ) : items.length === 0 && !error ? (
          <EmptyState emoji="van" title="No transport requests yet">
            Fill in the form above and nearby transport providers will see your request.
          </EmptyState>
        ) : (
          <ul className={`space-y-3 ${loading ? 'opacity-60' : ''}`}>
            {items.map((t) => (
              <li key={t.id}>
                <RequestCard request={t} onChange={replace} />
              </li>
            ))}
          </ul>
        )}

        <Pager page={page} totalPages={data?.totalPages} onChange={setPage} />
      </section>
    </div>
  );
}

function RequestForm({ defaultPhone, onCreated }) {
  const [pets, setPets] = useState(null);
  const [petsError, setPetsError] = useState('');
  const [form, setForm] = useState({ ...EMPTY_FORM, contactPhone: defaultPhone });
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [locating, setLocating] = useState(false);

  useEffect(() => {
    let cancelled = false;
    api('/api/pets')
      .then((list) => {
        if (cancelled) return;
        setPets(list || []);
        setForm((f) => ({ ...f, petId: f.petId || (list?.[0]?.id ? String(list[0].id) : '') }));
      })
      .catch((e) => !cancelled && setPetsError(e.message));
    return () => {
      cancelled = true;
    };
  }, []);

  const set = (key) => (e) => {
    const value = e.target.type === 'checkbox' ? e.target.checked : e.target.value;
    setForm((f) => ({ ...f, [key]: value }));
  };

  function fillPickupFromLocation() {
    if (typeof navigator === 'undefined' || !navigator.geolocation) {
      setFieldErrors((fe) => ({ ...fe, pickupAddress: 'Your browser cannot share its location.' }));
      return;
    }
    setLocating(true);
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        const lat = Math.round(pos.coords.latitude * 1e5) / 1e5;
        const lng = Math.round(pos.coords.longitude * 1e5) / 1e5;
        setForm((f) => ({
          ...f,
          pickupLat: lat,
          pickupLng: lng,
          pickupAddress: f.pickupAddress || `My current location (${lat}, ${lng})`,
        }));
        setLocating(false);
      },
      () => {
        setFieldErrors((fe) => ({ ...fe, pickupAddress: 'Location permission was denied. Type the address instead.' }));
        setLocating(false);
      },
      { timeout: 10000 }
    );
  }

  async function submit(e) {
    e.preventDefault();
    setSubmitting(true);
    setError('');
    setSuccess('');
    setFieldErrors({});
    try {
      await api('/api/transport', {
        method: 'POST',
        body: {
          petId: form.petId ? Number(form.petId) : null,
          pickupAddress: form.pickupAddress,
          pickupLat: form.pickupLat,
          pickupLng: form.pickupLng,
          destinationAddress: form.destinationAddress,
          destinationLat: null,
          destinationLng: null,
          pickupTime: localToIso(form.pickupTime),
          vehiclePreference: form.vehiclePreference,
          needsCarrier: form.needsCarrier,
          ownerRidesAlong: form.ownerRidesAlong,
          petWeightKg: numberOrNull(form.petWeightKg),
          specialNeeds: form.specialNeeds,
          budgetAmount: numberOrNull(form.budgetAmount),
          contactPhone: form.contactPhone,
        },
      });
      setForm((f) => ({ ...EMPTY_FORM, petId: f.petId, contactPhone: f.contactPhone }));
      setSuccess('Request sent. Transport providers in your city can now see it.');
      onCreated();
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
    } finally {
      setSubmitting(false);
    }
  }

  if (pets === null && !petsError) {
    return (
      <div className="card p-5">
        <Spinner />
      </div>
    );
  }

  return (
    <form id="new-transport" onSubmit={submit} className="card scroll-mt-24 space-y-5 p-5 sm:p-6">
      <h2 className="section-title">Ask for a ride</h2>
      <Disclaimer>{TRANSPORT_SAFETY}</Disclaimer>
      {petsError && <ErrorBanner message={petsError} />}
      {pets && pets.length === 0 ? (
        <p className="text-sm text-slate-600">
          Add a pet first.{' '}
          <Link href="/pets/new" className="font-semibold text-brand-700 hover:underline">
            Add a pet
          </Link>
        </p>
      ) : (
        <>
          <OptionCards
            legend="Who is travelling?"
            options={(pets || []).map((p) => ({ value: String(p.id), label: p.name, hint: p.species, icon: speciesEmoji(p.species) }))}
            value={form.petId}
            onChange={(petId) => setForm((f) => ({ ...f, petId }))}
            columns={4}
            error={fieldErrors.petId}
          />
          <OptionCards
            legend="Which vehicle?"
            options={VEHICLES}
            value={form.vehiclePreference}
            onChange={(vehiclePreference) => setForm((f) => ({ ...f, vehiclePreference }))}
            columns={4}
            error={fieldErrors.vehiclePreference}
          />
          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label className="label" htmlFor="tr-time">
                Pickup date and time
              </label>
              <input
                id="tr-time"
                type="datetime-local"
                className="input"
                min={localDateTimeNow()}
                value={form.pickupTime}
                onChange={set('pickupTime')}
                required
              />
              <p className="hint">For example tomorrow at 9:00 AM.</p>
              <FieldError errors={fieldErrors} name="pickupTime" />
            </div>
          </div>

          <div>
            <div className="flex items-center justify-between gap-2">
              <label className="label" htmlFor="tr-pickup">
                Pickup address (include the city)
              </label>
              <button
                type="button"
                className="text-btn"
                onClick={fillPickupFromLocation}
                disabled={locating}
              >
                {locating ? 'Locating...' : <><Emoji name="pin" decorative /> Use my current location</>}
              </button>
            </div>
            <input
              id="tr-pickup"
              className="input"
              value={form.pickupAddress}
              onChange={set('pickupAddress')}
              maxLength={250}
              placeholder="House 12, Road 5, Dhanmondi, Dhaka"
              required
            />
            {form.pickupLat != null && (
              <p className="mt-1 text-sm text-slate-600">
                GPS point saved ({form.pickupLat}, {form.pickupLng}).{' '}
                <button
                  type="button"
                  className="font-semibold underline"
                  onClick={() => setForm((f) => ({ ...f, pickupLat: null, pickupLng: null }))}
                >
                  Remove
                </button>
              </p>
            )}
            <FieldError errors={fieldErrors} name="pickupAddress" />
            <FieldError errors={fieldErrors} name="pickupLat" />
          </div>

          <div>
            <label className="label" htmlFor="tr-dest">
              Destination address
            </label>
            <input
              id="tr-dest"
              className="input"
              value={form.destinationAddress}
              onChange={set('destinationAddress')}
              maxLength={250}
              placeholder="Banani Animal Hospital, Road 11, Banani, Dhaka"
              required
            />
            <FieldError errors={fieldErrors} name="destinationAddress" />
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label className="label" htmlFor="tr-weight">
                Pet weight (kg, optional)
              </label>
              <input
                id="tr-weight"
                className="input"
                type="number"
                min={0.1}
                max={120}
                step="0.1"
                value={form.petWeightKg}
                onChange={set('petWeightKg')}
              />
              <FieldError errors={fieldErrors} name="petWeightKg" />
            </div>
            <div>
              <label className="label" htmlFor="tr-budget">
                Budget (৳, optional)
              </label>
              <input
                id="tr-budget"
                className="input"
                type="number"
                min={0}
                step="0.01"
                value={form.budgetAmount}
                onChange={set('budgetAmount')}
              />
              <FieldError errors={fieldErrors} name="budgetAmount" />
            </div>
          </div>

          <OptionCards
            legend="Anything else?"
            options={[
              { value: 'needsCarrier', label: 'Please bring a carrier', hint: 'A cage or crate for the trip', icon: 'box' },
              { value: 'ownerRidesAlong', label: 'I will ride along', hint: 'You travel with your pet', icon: 'people' },
            ]}
            value={['needsCarrier', 'ownerRidesAlong'].filter((k) => form[k])}
            onChange={(list) =>
              setForm((f) => ({ ...f, needsCarrier: list.includes('needsCarrier'), ownerRidesAlong: list.includes('ownerRidesAlong') }))
            }
            columns={2}
            multiple
          />

          <div>
            <label className="label" htmlFor="tr-needs">
              Special needs (optional)
            </label>
            <textarea
              id="tr-needs"
              className="input min-h-[70px]"
              value={form.specialNeeds}
              onChange={set('specialNeeds')}
              maxLength={400}
              placeholder="e.g. Anxious in cars, sedated by the vet, recovering from surgery"
            />
            <FieldError errors={fieldErrors} name="specialNeeds" />
          </div>

          <div className="sm:max-w-xs">
            <label className="label" htmlFor="tr-phone">
              Contact phone
            </label>
            <input
              id="tr-phone"
              className="input"
              value={form.contactPhone}
              onChange={set('contactPhone')}
              minLength={6}
              maxLength={20}
              placeholder="01XXX-XXXXXX"
              required
            />
            <p className="mt-1 text-sm text-slate-600">Only the provider who accepts can see this number.</p>
            <FieldError errors={fieldErrors} name="contactPhone" />
          </div>

          {error && Object.keys(fieldErrors).length === 0 && (
            <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>
          )}
          {success && <p className="rounded-lg bg-mint-100 px-3 py-2 text-sm text-brand-800">{success}</p>}
          <Button type="submit" variant="accent" icon="van" full loading={submitting}>
            Send my request
          </Button>
        </>
      )}
    </form>
  );
}

function RequestCard({ request: t, onChange }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  async function act(path, question) {
    if (!(await confirmAction(question))) return;
    setBusy(true);
    setError('');
    try {
      onChange(await api(`/api/transport/${t.id}/${path}`, { method: 'PATCH' }));
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="card space-y-3 p-4">
      <Link href={`/transport/${t.id}`} className="flex items-start gap-4">
        <PetAvatar name={t.pet.name} photoUrl={t.pet.photoUrl} size="h-12 w-12" />
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-2">
            <h3 className="font-bold text-brand-900">{t.pet.name}</h3>
            <StatusChip meta={TRANSPORT_STATUS} value={t.status} />
          </div>
          <p className="text-sm text-slate-700">
            {t.pickupAddress} → {t.destinationAddress}
          </p>
          <p className="text-sm text-slate-600">Pickup <DateTimeBadge value={t.pickupTime} variant="text" /></p>
          {t.acceptedBy && (
            <p className="mt-1 text-sm text-brand-800">
              {t.acceptedBy.businessName} · {formatPrice(t.quotedPrice)}
              {t.acceptedBy.phone && <> · <Emoji name="phone" decorative /> {t.acceptedBy.phone}</>}
            </p>
          )}
        </div>
        <DateTimeBadge value={t.pickupTime} column className="hidden sm:flex" />
      </Link>
      {error && <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>}
      {(t.canCancel || t.canComplete) && (
        <div className="flex flex-wrap gap-2">
          {t.canComplete && (
            <button type="button" className="btn-primary" onClick={() => act('complete', 'Mark this trip as completed?')} disabled={busy}>
              Mark completed
            </button>
          )}
          {t.canCancel && (
            <button type="button" className="btn-outline" onClick={() => act('cancel', 'Cancel this transport request?')} disabled={busy}>
              Cancel request
            </button>
          )}
        </div>
      )}
    </div>
  );
}
