// Open blood requests.
// Feature: Blood Donors.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import Emoji from '@/components/ui/Emoji';
import OptionCards from '@/components/ui/OptionCards';
import { optionsOf } from '@/features/rescue/utils/rescueFormat';
import { useAuth } from '@/lib/AuthContext';
import {
  BLOOD_DISCLAIMER,
  BLOOD_SPECIES,
  OFFER_STATUS,
  URGENCY,
  bloodTypeLabel } from '@/features/rescue/utils/rescueFormat';
import { Disclaimer, EmptyState, ErrorBanner, FieldError, ModuleHeader, Pager } from '@/components/ui/CareUi';
import { Chip, Modal, SuccessBanner } from '@/features/rescue/components/RescueUi';
import Spinner from '@/components/ui/Spinner';
import DateTimeBadge from '@/components/ui/DateTimeBadge';

const PAGE_SIZE = 10;

export default function BloodBoardPage() {
  const { isVolunteer } = useAuth();
  const [filters, setFilters] = useState({ species: '', city: '', urgency: '' });
  const [applied, setApplied] = useState(filters);
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);
  const [responding, setResponding] = useState(null);
  const [notice, setNotice] = useState('');

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    const params = new URLSearchParams({ page: String(page), size: String(PAGE_SIZE) });
    if (applied.species) params.set('species', applied.species);
    if (applied.city.trim()) params.set('city', applied.city.trim());
    if (applied.urgency) params.set('urgency', applied.urgency);
    api(`/api/blood/board?${params}`)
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
  }, [applied, page, reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);
  const items = data?.items || [];

  return (
    <div className="space-y-6">
      <ModuleHeader
        icon="drop-of-blood"
        tone="red"
        title="Open blood requests"
        subtitle="Pets that need blood right now, most urgent first."
      >
        {!isVolunteer && (
          <>
            <Link href="/blood/donate" className="btn-outline">
              My donor pets
            </Link>
            <Link href="/blood/requests/new" className="btn-primary">
              <Emoji name="plus" size={20} decorative /> Ask for blood
            </Link>
          </>
        )}
      </ModuleHeader>

      <Disclaimer>{BLOOD_DISCLAIMER}</Disclaimer>
      {isVolunteer && (
        <p className="rounded-lg bg-info-50 px-3 py-2 text-sm text-info-700">
          As a volunteer you can share these requests with donors you know. Only registered donor pets can respond here.
        </p>
      )}

      <form
        onSubmit={(e) => {
          e.preventDefault();
          setPage(0);
          setApplied({ ...filters });
        }}
        className="card grid gap-4 p-5 lg:grid-cols-2"
      >
        <OptionCards
          legend="Which animal?"
          options={[{ value: '', label: 'All', icon: 'paw' }, ...BLOOD_SPECIES]}
          value={filters.species}
          onChange={(species) => setFilters((f) => ({ ...f, species }))}
          columns={3}
          compact
        />
        <OptionCards
          legend="How urgent?"
          options={[{ value: '', label: 'All' }, ...optionsOf(URGENCY).map((u) => ({ ...u, hint: undefined }))]}
          value={filters.urgency}
          onChange={(urgency) => setFilters((f) => ({ ...f, urgency }))}
          columns={4}
          compact
        />
        <div className="flex flex-wrap items-end gap-3 lg:col-span-2">
          <div className="min-w-[12rem] flex-1">
            <label className="label" htmlFor="bb-city">
              City
            </label>
            <input id="bb-city" className="input" value={filters.city} onChange={(e) => setFilters((f) => ({ ...f, city: e.target.value }))} placeholder="Dhaka" maxLength={80} />
          </div>
          <button type="submit" className="btn-primary">
            <Emoji name="search" size={20} decorative /> Show requests
          </button>
        </div>
      </form>

      <SuccessBanner message={notice} />
      <ErrorBanner message={error} onRetry={reload} />

      {loading && !data ? (
        <Spinner />
      ) : items.length === 0 && !error ? (
        <EmptyState emoji="drop-of-blood" title="No open requests right now">
          When someone needs blood for their pet, it shows up here.
        </EmptyState>
      ) : (
        <ul className={`space-y-3 ${loading ? 'opacity-60' : ''}`}>
          {items.map((r) => (
            <li key={r.id} className="card space-y-2 p-4">
              <div className="flex flex-wrap items-center gap-2">
                <Chip meta={URGENCY} value={r.urgency} />
                <p className="font-bold text-slate-900">
                  {r.species === 'DOG' ? <><Emoji name="dog" decorative /> Dog</> : <><Emoji name="cat" decorative /> Cat</>} needs {bloodTypeLabel(r.bloodTypeNeeded)}
                </p>
                <span className="text-sm text-slate-600">· posted <DateTimeBadge value={r.createdAt} variant="text" /></span>
              </div>
              <p className="text-sm text-slate-600">
                <Emoji name="hospital" decorative /> {r.clinicName} · {[r.area, r.city].filter(Boolean).join(', ')} · {r.unitsNeeded} unit(s) · needed by{' '}
                <strong><DateTimeBadge value={r.neededBy} variant="text" /></strong>
              </p>
              {r.note && <p className="text-sm text-slate-600">“{r.note}”</p>}
              <p className="text-sm text-slate-600">
                Asked by {r.requesterFirstName} · {r.responseCount} donor offer(s) so far
              </p>
              {r.myResponses.length > 0 && (
                <div className="flex flex-wrap gap-2 text-sm">
                  {r.myResponses.map((x) => (
                    <span key={x.id} className="flex items-center gap-1">
                      {x.petName}: <Chip meta={OFFER_STATUS} value={x.status} />
                    </span>
                  ))}
                  {r.contactPhone && (
                    <span className="text-brand-800">
                      Contact: <strong>{r.contactPhone}</strong>
                    </span>
                  )}
                </div>
              )}
              {r.mine ? (
                <Link href="/blood/requests" className="text-btn">
                  This is your request · manage it
                </Link>
              ) : (
                !isVolunteer && (
                  <button type="button" className="btn-primary" onClick={() => setResponding(r)}>
                    Respond as a donor
                  </button>
                )
              )}
            </li>
          ))}
        </ul>
      )}
      <Pager page={page} totalPages={data?.totalPages} onChange={setPage} />

      {responding && (
        <RespondDialog
          request={responding}
          onClose={() => setResponding(null)}
          onDone={() => {
            setResponding(null);
            setNotice('Thank you! The requester has been notified of your offer.');
            reload();
          }}
        />
      )}
    </div>
  );
}

function RespondDialog({ request, onClose, onDone }) {
  const [donors, setDonors] = useState(null);
  const [loadError, setLoadError] = useState('');
  const [donorProfileId, setDonorProfileId] = useState('');
  const [message, setMessage] = useState('');
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [sending, setSending] = useState(false);

  useEffect(() => {
    let cancelled = false;
    api('/api/blood/donors/mine')
      .then((list) => {
        if (cancelled) return;
        const same = (list || []).filter((d) => d.species === request.species);
        setDonors(same);
        const first = same.find((d) => d.availableNow) || same[0];
        if (first) setDonorProfileId(String(first.id));
      })
      .catch((e) => !cancelled && setLoadError(e.message));
    return () => {
      cancelled = true;
    };
  }, [request.species]);

  async function send(e) {
    e.preventDefault();
    setSending(true);
    setError('');
    setFieldErrors({});
    try {
      await api(`/api/blood/requests/${request.id}/respond`, {
        method: 'POST',
        body: { donorProfileId: Number(donorProfileId), message },
      });
      onDone();
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
      setSending(false);
    }
  }

  return (
    <Modal title="Offer blood" onClose={onClose}>
      {loadError ? (
        <ErrorBanner message={loadError} />
      ) : donors === null ? (
        <Spinner />
      ) : donors.length === 0 ? (
        <div className="space-y-3 text-sm text-slate-600">
          <p>You have no registered {request.species === 'DOG' ? 'dog' : 'cat'} donors yet.</p>
          <Link href="/blood/donate" className="btn-primary">
            Register a donor pet
          </Link>
        </div>
      ) : (
        <form onSubmit={send} className="space-y-3">
          <OptionCards
            legend="Which pet can donate?"
            options={donors.map((d) => ({
              value: String(d.id),
              label: d.petName,
              hint: `${bloodTypeLabel(d.bloodType)}${d.availableNow ? '' : ', not available now'}`,
              icon: d.species === 'CAT' ? 'cat' : 'dog',
            }))}
            value={String(donorProfileId)}
            onChange={setDonorProfileId}
            columns={2}
            error={fieldErrors.donorProfileId}
          />
          <div>
            <label className="label" htmlFor="bb-message">
              Message (optional)
            </label>
            <textarea id="bb-message" className="input" rows={2} value={message} onChange={(e) => setMessage(e.target.value)} maxLength={200} placeholder="We can come to the clinic this afternoon." />
            <FieldError errors={fieldErrors} name="message" />
          </div>
          <p className="text-sm text-slate-600">
            If the requester accepts, you will see their contact phone. A vet checks every donor before a transfusion.
          </p>
          <ErrorBanner message={error} />
          <div className="flex justify-end gap-2">
            <button type="button" className="btn-outline" onClick={onClose}>
              Cancel
            </button>
            <button type="submit" className="btn-primary" disabled={sending || !donorProfileId}>
              {sending ? 'Sending...' : 'Send offer'}
            </button>
          </div>
        </form>
      )}
    </Modal>
  );
}
