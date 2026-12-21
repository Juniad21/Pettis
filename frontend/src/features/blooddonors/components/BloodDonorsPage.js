// Find a blood donor for a pet.
// Feature: Blood Donors.
'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import ModuleTiles from '@/components/ModuleTiles';
import Field from '@/components/ui/Field';
import OptionCards from '@/components/ui/OptionCards';
import {
  BLOOD_DISCLAIMER,
  BLOOD_SPECIES,
  BLOOD_TYPES,
  URGENCY,
  bloodTypeLabel,
  distanceLabel,
  formatWhen,
} from '@/features/rescue/utils/rescueFormat';
import { Disclaimer, EmptyState, ErrorBanner, FieldError, ModuleHeader, Pager } from '@/components/ui/CareUi';
import { Chip, LocationButton, Modal, SuccessBanner } from '@/features/rescue/components/RescueUi';
import PetAvatar from '@/components/ui/PetAvatar';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';

const PAGE_SIZE = 12;

export default function BloodSearchPage() {
  const [filters, setFilters] = useState({
    species: 'DOG',
    bloodType: '',
    city: '',
    eligibleOnly: true,
    maxDistanceKm: '',
    lat: null,
    lng: null,
  });
  const [query, setQuery] = useState(null);
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [inviting, setInviting] = useState(null);
  const [notice, setNotice] = useState('');

  useEffect(() => {
    if (!query) return undefined;
    let cancelled = false;
    setLoading(true);
    const params = new URLSearchParams({ species: query.species, page: String(page), size: String(PAGE_SIZE) });
    if (query.bloodType) params.set('bloodType', query.bloodType);
    if (query.city.trim()) params.set('city', query.city.trim());
    if (query.eligibleOnly) params.set('eligibleOnly', 'true');
    if (query.lat !== null) {
      params.set('lat', String(query.lat));
      params.set('lng', String(query.lng));
      if (query.maxDistanceKm) params.set('maxDistanceKm', String(query.maxDistanceKm));
    }
    api(`/api/blood/donors/search?${params}`)
      .then((res) => {
        if (cancelled) return;
        setData(res);
        setError('');
        setFieldErrors({});
      })
      .catch((e) => {
        if (cancelled) return;
        setError(e.message);
        setFieldErrors(e.fieldErrors || {});
      })
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [query, page]);

  const set = (key) => (e) => {
    const value = e.target.type === 'checkbox' ? e.target.checked : e.target.value;
    setFilters((f) => ({ ...f, [key]: value, ...(key === 'species' ? { bloodType: '' } : {}) }));
  };

  function search(e) {
    e.preventDefault();
    setPage(0);
    setNotice('');
    setQuery({ ...filters });
  }

  const items = data?.items || [];

  return (
    <div className="space-y-6">
      <ModuleHeader
        icon="drop-of-blood"
        tone="red"
        title="Find a blood donor"
        subtitle="Choose the animal, the blood type and the city. We show the donors that match."
      >
        <Link href="/blood/requests/new" className="btn-danger btn-lg">
          <Emoji name="drop-of-blood" decorative /> Ask for blood
        </Link>
        <Link href="/blood/donate" className="btn-outline">
          Register my pet as a donor
        </Link>
      </ModuleHeader>

      <ModuleTiles of="blood" />

      <Disclaimer>{BLOOD_DISCLAIMER}</Disclaimer>

      <form onSubmit={search} className="card grid gap-5 p-5 sm:grid-cols-2">
        <OptionCards
          legend="Which animal needs blood?"
          options={BLOOD_SPECIES}
          value={filters.species}
          onChange={(value) => set('species')({ target: { value } })}
          columns={2}
          error={fieldErrors.species}
        />
        <OptionCards
          legend="Its blood type"
          options={[
            { value: '', label: 'Not known' },
            ...BLOOD_TYPES[filters.species].filter((t) => t.value !== 'UNKNOWN').map((t) => ({ ...t, icon: 'drop-of-blood' })),
          ]}
          value={filters.bloodType}
          onChange={(value) => set('bloodType')({ target: { value } })}
          columns={2}
          compact
          error={fieldErrors.bloodType}
        />
        <Field label="City" error={fieldErrors.city}>
          <input className="input" value={filters.city} onChange={set('city')} placeholder="Dhaka" maxLength={80} />
        </Field>
        <Field label="How far can they be? (km)" error={fieldErrors.maxDistanceKm} hint={filters.lat === null ? 'Share your location first to use this.' : undefined}>
          <input
            className="input"
            type="number"
            min={1}
            max={500}
            value={filters.maxDistanceKm}
            onChange={set('maxDistanceKm')}
            placeholder="25"
            disabled={filters.lat === null}
          />
        </Field>
        <div className="flex flex-wrap items-center gap-4 sm:col-span-2">
          <LocationButton
            located={filters.lat !== null}
            onLocated={({ lat, lng }) => setFilters((f) => ({ ...f, lat, lng }))}
          />
          <label className="flex items-center gap-2 text-sm text-slate-700">
            <input type="checkbox" checked={filters.eligibleOnly} onChange={set('eligibleOnly')} className="accent-brand-700" />
            Only donors who can give blood now
          </label>
          <button type="submit" className="btn-accent btn-lg ml-auto">
            <Emoji name="search" size={22} decorative /> Find donors
          </button>
        </div>
      </form>

      <SuccessBanner message={notice} />
      <ErrorBanner message={error} onRetry={query ? () => setQuery({ ...query }) : undefined} />

      {!query ? (
        <EmptyState emoji="drop-of-blood" title="Search for compatible donors">
          Choose the species and, if you know it, your pet&apos;s blood type. Only compatible, available donors are shown.
        </EmptyState>
      ) : loading && !data ? (
        <Spinner />
      ) : items.length === 0 && !error ? (
        <EmptyState emoji="search" title="No compatible donors found">
          Try another city, turn off &quot;eligible only&quot;, or post a blood request so donors can find you.
          <div className="mt-3">
            <Link href="/blood/requests/new" className="btn-primary">
              Post a blood request
            </Link>
          </div>
        </EmptyState>
      ) : (
        <>
          {data?.needsCrossMatch && (
            <p className="text-sm text-sun-700">
              The patient&apos;s blood type is unknown, so every donor of this species is listed. A vet cross-match is needed.
            </p>
          )}
          <ul className={`auto-grid ${loading ? 'opacity-60' : ''}`}>
            {items.map((d) => (
              <li key={d.id} className="card flex flex-col gap-3 p-4">
                <div className="flex items-center gap-3">
                  <PetAvatar photoUrl={d.photoUrl} species={d.species} name={d.petName} size="h-14 w-14" />
                  <div className="min-w-0">
                    <p className="truncate text-lg font-extrabold text-brand-900">{d.petName}</p>
                    <p className="text-sm text-slate-600">
                      {d.species === 'DOG' ? 'Dog' : 'Cat'} · {d.weightKg} kg · {d.ageYears} yr
                    </p>
                  </div>
                </div>
                <div className="flex flex-wrap gap-1.5">
                  <span className="badge bg-danger-50 text-danger-700">{bloodTypeLabel(d.bloodType)}</span>
                  {d.eligibility.eligible ? (
                    <span className="badge bg-mint-100 text-brand-800">Eligible</span>
                  ) : (
                    <span className="badge bg-slate-100 text-slate-600">Check eligibility</span>
                  )}
                  {d.needsCrossMatch && <span className="badge bg-sun-50 text-sun-700">Needs vet cross-match</span>}
                </div>
                <p className="text-sm text-slate-600">
                  <Emoji name="pin" decorative /> {[d.area, d.city].filter(Boolean).join(', ')}
                  {distanceLabel(d.distanceKm) && <span className="text-slate-600"> · {distanceLabel(d.distanceKm)}</span>}
                </p>
                {!d.eligibility.eligible && (
                  <ul className="list-disc pl-5 text-sm text-slate-600">
                    {d.eligibility.reasons.map((r) => (
                      <li key={r}>{r}</li>
                    ))}
                  </ul>
                )}
                <p className="text-sm text-slate-600">Owner: {d.ownerFirstName}</p>
                <button type="button" className="btn-primary mt-auto" onClick={() => setInviting(d)}>
                  Invite to donate
                </button>
              </li>
            ))}
          </ul>
          <Pager page={page} totalPages={data?.totalPages} onChange={setPage} />
        </>
      )}

      {inviting && (
        <InviteDialog
          donor={inviting}
          onClose={() => setInviting(null)}
          onDone={(msg) => {
            setInviting(null);
            setNotice(msg);
          }}
        />
      )}
    </div>
  );
}

function InviteDialog({ donor, onClose, onDone }) {
  const [requests, setRequests] = useState(null);
  const [loadError, setLoadError] = useState('');
  const [requestId, setRequestId] = useState('');
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [sending, setSending] = useState(false);

  useEffect(() => {
    let cancelled = false;
    api('/api/blood/requests/mine?size=50')
      .then((res) => {
        if (cancelled) return;
        const open = (res?.items || []).filter((r) => r.status === 'OPEN' && r.species === donor.species);
        setRequests(open);
        if (open[0]) setRequestId(String(open[0].id));
      })
      .catch((e) => !cancelled && setLoadError(e.message));
    return () => {
      cancelled = true;
    };
  }, [donor.species]);

  async function send(e) {
    e.preventDefault();
    setSending(true);
    setError('');
    setFieldErrors({});
    try {
      await api(`/api/blood/donors/${donor.id}/invite`, { method: 'POST', body: { requestId: Number(requestId) } });
      onDone(`Invitation sent. ${donor.petName}'s owner will be notified and can confirm.`);
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
      setSending(false);
    }
  }

  return (
    <Modal title={`Invite ${donor.petName}`} onClose={onClose}>
      {loadError ? (
        <ErrorBanner message={loadError} />
      ) : requests === null ? (
        <Spinner />
      ) : requests.length === 0 ? (
        <div className="space-y-3 text-sm text-slate-600">
          <p>You need an open blood request for a {donor.species === 'DOG' ? 'dog' : 'cat'} before you can invite donors.</p>
          <Link href="/blood/requests/new" className="btn-primary">
            Create a blood request
          </Link>
        </div>
      ) : (
        <form onSubmit={send} className="space-y-3">
          <OptionCards
            legend="Which request?"
            options={requests.map((r) => ({
              value: String(r.id),
              label: r.clinicName,
              hint: `${bloodTypeLabel(r.bloodTypeNeeded)}, needed by ${formatWhen(r.neededBy)}`,
              icon: 'hospital',
            }))}
            value={String(requestId)}
            onChange={setRequestId}
            columns={2}
            error={fieldErrors.requestId}
          />
          {requests.find((r) => String(r.id) === requestId) && (
            <Chip meta={URGENCY} value={requests.find((r) => String(r.id) === requestId).urgency} />
          )}
          <p className="text-sm text-slate-600">
            The owner sees your clinic, city and urgency. Your phone number is shared only if you accept their confirmed offer.
          </p>
          <ErrorBanner message={error} />
          <div className="flex justify-end gap-2">
            <button type="button" className="btn-outline" onClick={onClose}>
              Cancel
            </button>
            <button type="submit" className="btn-primary" disabled={sending || !requestId}>
              {sending ? 'Sending...' : 'Send invitation'}
            </button>
          </div>
        </form>
      )}
    </Modal>
  );
}
