// One ride request.
// Feature: Pet Transport.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams } from 'next/navigation';
import { api } from '@/lib/api';
import { TRANSPORT_SAFETY, TRANSPORT_STATUS, formatPrice, vehicleLabel } from '@/features/bookings/utils/serviceFormat';
import { Disclaimer, EmptyState, ErrorBanner, Stars, StatusChip } from '@/components/ui/CareUi';
import PetAvatar from '@/components/ui/PetAvatar';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import { confirmAction } from '@/components/ui/Modal';
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import MapView from '@/components/ui/MapView';

export default function TransportDetailPage() {
  const { id } = useParams();
  const [t, setT] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [notFound, setNotFound] = useState(false);
  const [actionError, setActionError] = useState('');
  const [busy, setBusy] = useState(false);
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    api(`/api/transport/${id}`)
      .then((res) => {
        if (cancelled) return;
        setT(res);
        setError('');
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
  }, [id, reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  async function act(path, question) {
    if (!(await confirmAction(question))) return;
    setBusy(true);
    setActionError('');
    try {
      setT(await api(`/api/transport/${id}/${path}`, { method: 'PATCH' }));
    } catch (e) {
      setActionError(e.message);
    } finally {
      setBusy(false);
    }
  }

  if (loading && !t) return <Spinner />;
  if (notFound) {
    return (
      <EmptyState emoji="search-right" title="Transport request not found">
        <Link href="/transport" className="btn-outline">
          Back to pet transport
        </Link>
      </EmptyState>
    );
  }
  if (!t) return <ErrorBanner message={error || 'Could not load this request'} onRetry={reload} />;

  const isOwner = t.myRole === 'OWNER';

  return (
    <div className="space-y-6">
      <Link
        href={isOwner ? '/transport' : '/provider/transport'}
        className="back-link"
      >
        ← {isOwner ? 'My transport requests' : 'Transport board'}
      </Link>

      <div className="card space-y-4 p-5">
        <div className="flex flex-wrap items-center gap-3">
          <PetAvatar name={t.pet.name} photoUrl={t.pet.photoUrl} size="h-14 w-14" />
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <h1 className="text-2xl font-extrabold text-brand-900">Transport for {t.pet.name}</h1>
              <StatusChip meta={TRANSPORT_STATUS} value={t.status} />
            </div>
            <p className="text-sm text-slate-600">
              {[t.pet.species, t.pet.breed].filter(Boolean).join(' · ')}
              {t.petWeightKg != null && <> · {t.petWeightKg} kg</>}
              {!isOwner && <> · Owner: {t.ownerName}</>}
            </p>
          </div>
        </div>

        <dl className="grid gap-3 text-sm sm:grid-cols-2">
          <Item label="Pickup">{t.pickupAddress}</Item>
          <Item label="Destination">{t.destinationAddress}</Item>
          <Item label="Pickup time"><DateTimeBadge value={t.pickupTime} variant="text" /></Item>
          <Item label="Vehicle">{vehicleLabel(t.vehiclePreference)}</Item>
          <Item label="Carrier">{t.needsCarrier ? 'Provider brings a carrier' : 'Owner has a carrier'}</Item>
          <Item label="Owner rides along">{t.ownerRidesAlong ? 'Yes' : 'No'}</Item>
          <Item label="Budget">{t.budgetAmount != null ? formatPrice(t.budgetAmount) : 'Not given'}</Item>
          {t.contactPhone && <Item label="Owner phone"><Emoji name="phone" decorative /> {t.contactPhone}</Item>}
        </dl>
        {t.specialNeeds && (
          <p className="rounded-lg bg-sun-50 px-3 py-2 text-sm text-sun-700">
            <span className="font-semibold">Special needs:</span> {t.specialNeeds}
          </p>
        )}
        <div className="grid gap-4 md:grid-cols-2">
          <MapView lat={t.pickupLat} lng={t.pickupLng} address={t.pickupAddress} label="Pickup" />
          <MapView lat={t.destinationLat} lng={t.destinationLng} address={t.destinationAddress} label="Destination" />
        </div>
      </div>

      <div className="card space-y-2 p-5">
        <h2 className="text-lg font-bold text-brand-900">Provider</h2>
        {t.acceptedBy ? (
          <>
            <p className="font-semibold text-slate-800">{t.acceptedBy.businessName}</p>
            <Stars value={t.acceptedBy.averageRating} count={t.acceptedBy.ratingCount} />
            <p className="text-sm text-slate-600">
              {t.acceptedBy.city}
              {t.acceptedBy.phone && <> · <Emoji name="phone" decorative /> {t.acceptedBy.phone}</>}
            </p>
            <p className="text-sm text-slate-800">
              Quoted price: <span className="font-bold">{formatPrice(t.quotedPrice)}</span>
            </p>
            {t.providerNote && <p className="rounded-lg bg-slate-50 px-3 py-2 text-sm text-slate-700">“{t.providerNote}”</p>}
          </>
        ) : (
          <p className="text-sm text-slate-600">
            {t.status === 'REQUESTED'
              ? 'Waiting for a transport provider to accept. You will get a notification.'
              : 'No provider accepted this request.'}
          </p>
        )}
      </div>

      {isOwner && <Disclaimer>{TRANSPORT_SAFETY}</Disclaimer>}

      {actionError && <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{actionError}</p>}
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

function Item({ label, children }) {
  return (
    <div>
      <dt className="text-xs font-semibold uppercase text-slate-600">{label}</dt>
      <dd className="text-slate-800">{children}</dd>
    </div>
  );
}
