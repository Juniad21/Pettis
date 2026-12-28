// One pet that needs a home.
// Feature: Pet Adoption.
// FLOW: GET /api/adoption/listings/{id} -> page. The buttons send PATCH or DELETE; the answer is put back into the state.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams, useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import {
  ADOPTION_NOTICE,
  GENDERS,
  LISTING_STATUS,
  REQUEST_STATUS,
  SIZES,
  ageMonthsLabel,
  labelOf,
  speciesMeta,
} from '@/lib/careFormat';
import { Disclaimer, ErrorBanner, FieldError, StatusChip } from '@/components/ui/CareUi';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import { confirmAction } from '@/components/ui/Modal';
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import SafeImage from '@/components/ui/SafeImage';

export default function AdoptionDetailPage() {
  const { id } = useParams();
  const router = useRouter();
  const [listing, setListing] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [actionError, setActionError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);
  const [photo, setPhoto] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    api(`/api/adoption/listings/${id}`)
      .then((l) => {
        if (cancelled) return;
        setListing(l);
        setError('');
      })
      .catch((e) => !cancelled && setError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [id, reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  // MODIFY: the function of a new button copies this one: call api(...), then setListing(answer) or reload()
  async function withdraw() {
    if (!(await confirmAction('Withdraw this listing? Pending requests will be declined.'))) return;
    setActionError('');
    try {
      setListing(await api(`/api/adoption/listings/${id}/withdraw`, { method: 'PATCH' }));
    } catch (e) {
      setActionError(e.message);
    }
  }

  async function remove() {
    if (!(await confirmAction('Delete this listing permanently?'))) return;
    setActionError('');
    try {
      await api(`/api/adoption/listings/${id}`, { method: 'DELETE' });
      router.push('/adoption/mine');
    } catch (e) {
      setActionError(e.message);
    }
  }

  if (loading && !listing) return <Spinner />;
  if (error && !listing) {
    return (
      <div className="space-y-4">
        <ErrorBanner message={error} onRetry={reload} />
      </div>
    );
  }

  const l = listing;
  const photos = l.photoUrls || [];
  const current = photos[Math.min(photo, photos.length - 1)];
  const meta = speciesMeta(l.species);

  return (
    <div className="space-y-6">
      <div className="grid gap-6 lg:grid-cols-5">
        <section className="space-y-3 lg:col-span-3">
          <div className="card overflow-hidden">
            {current ? (
              <SafeImage src={current} alt={`${l.name}, photo ${photo + 1}`} className="aspect-[4/3] w-full" fallbackEmoji="home" />
            ) : (
              <div className="flex aspect-[4/3] w-full items-center justify-center bg-mint-100 text-8xl" aria-hidden="true">
                <Emoji name={meta.icon} decorative />
              </div>
            )}
          </div>
          {photos.length > 1 && (
            <div className="flex gap-2 overflow-x-auto">
              {photos.map((u, i) => (
                <button
                  key={u}
                  type="button"
                  onClick={() => setPhoto(i)}
                  aria-label={`Show photo ${i + 1}`}
                  className={`h-16 w-16 shrink-0 overflow-hidden rounded-lg ring-2 ${i === photo ? 'ring-brand-600' : 'ring-transparent'}`}
                >
                  <SafeImage src={u} alt="" className="h-full w-full" fallbackEmoji="home" />
                </button>
              ))}
            </div>
          )}
        </section>

        <section className="card space-y-4 p-6 lg:col-span-2">
          <div className="flex flex-wrap items-center gap-2">
            <h1 className="text-4xl font-extrabold text-brand-900">{l.name}</h1>
            <StatusChip meta={LISTING_STATUS} value={l.status} />
          </div>
          <p className="text-sm text-slate-600">
            Listed by {l.mine ? 'you' : l.posterName} · <DateTimeBadge value={l.createdAt} variant="text" />
          </p>
          <dl className="grid grid-cols-2 gap-2 text-sm">
            <Fact label="Species" value={<><Emoji name={meta.icon} decorative /> {meta.label}</>} />
            <Fact label="Breed" value={l.breed || 'Unknown'} />
            {/* MODIFY: show a new field:  <Fact label="Colour" value={l.color || 'Unknown'} /> */}
            <Fact label="Age" value={ageMonthsLabel(l.ageMonths)} />
            <Fact label="Gender" value={labelOf(GENDERS, l.gender) || 'Unknown'} />
            <Fact label="Size" value={labelOf(SIZES, l.size) || 'Not specified'} />
            <Fact label="Location" value={[l.area, l.city].filter(Boolean).join(', ')} />
            <Fact label="Vaccinated" value={l.vaccinated ? 'Yes' : 'No'} />
            <Fact label="Neutered" value={l.neutered ? 'Yes' : 'No'} />
          </dl>
          {l.posterPhone ? (
            <a href={`tel:${l.posterPhone}`} className="btn-accent btn-lg w-full">
              <Emoji name="phone" decorative /> {l.mine ? `Your phone: ${l.posterPhone}` : `Call ${l.posterName}: ${l.posterPhone}`}
            </a>
          ) : (
            !l.mine &&
            l.myRequest?.status === 'ACCEPTED' && (
              <p className="rounded-lg bg-slate-50 px-3 py-2 text-sm text-slate-600">
                The poster has no phone number on file. Use the notification to stay in touch.
              </p>
            )
          )}
          {l.mine && (
            <div className="flex flex-wrap gap-2">
              {l.status !== 'ADOPTED' && (
                <Link href={`/adoption/${l.id}/edit`} className="btn-outline">
                  Edit
                </Link>
              )}
              {(l.status === 'AVAILABLE' || l.status === 'PENDING') && (
                <button type="button" className="btn-outline" onClick={withdraw}>
                  Withdraw
                </button>
              )}
              {/* MODIFY: new button for the poster. Outside this block everyone sees it:
                  <button type="button" className="btn-outline" onClick={() => window.print()}>Print</button> */}
              <button type="button" className="btn-outline !text-danger-700" onClick={remove}>
                Delete
              </button>
            </div>
          )}
          {actionError && <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{actionError}</p>}
        </section>
      </div>

      <div className="grid gap-6 lg:grid-cols-5">
        <section className="card space-y-4 p-6 lg:col-span-3">
          <div>
            <h2 className="font-bold text-brand-900">About {l.name}</h2>
            <p className="mt-1 whitespace-pre-line text-sm text-slate-700">{l.description}</p>
          </div>
          {l.reason && (
            <div>
              <h2 className="font-bold text-brand-900">Why they need a new home</h2>
              <p className="mt-1 text-sm text-slate-700">{l.reason}</p>
            </div>
          )}
          <Disclaimer>
            <strong>Responsible adoption:</strong> {ADOPTION_NOTICE.join(' ')}
          </Disclaimer>
        </section>

        <div className="space-y-6 lg:col-span-2">
          {l.mine ? (
            <RequestInbox listing={l} onChanged={reload} />
          ) : l.myRequest ? (
            <MyRequest request={l.myRequest} onChanged={reload} />
          ) : (
            <RequestForm listing={l} onSent={reload} />
          )}
        </div>
      </div>
    </div>
  );
}

function Fact({ label, value }) {
  return (
    <div className="rounded-lg bg-slate-50 px-3 py-2">
      <dt className="text-xs font-semibold uppercase tracking-wide text-slate-600">{label}</dt>
      <dd className="font-medium text-slate-800">{value}</dd>
    </div>
  );
}

// Shown to people who can adopt: POST /api/adoption/listings/{id}/requests
function RequestForm({ listing, onSent }) {
  const [message, setMessage] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  if (listing.status !== 'AVAILABLE') {
    return (
      <section className="card p-5 text-sm text-slate-600">
        {listing.status === 'ADOPTED'
          ? `${listing.name} has already found a home.`
          : 'This listing is not taking adoption requests right now.'}
      </section>
    );
  }

  async function submit(e) {
    e.preventDefault();
    const text = message.trim();
    if (text.length < 10) {
      setFieldErrors({ message: 'Tell the poster about yourself in at least 10 characters' });
      return;
    }
    setBusy(true);
    setError('');
    setFieldErrors({});
    try {
      await api(`/api/adoption/listings/${listing.id}/requests`, { method: 'POST', body: { message: text } });
      onSent();
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
      setBusy(false);
    }
  }

  return (
    <form onSubmit={submit} className="card space-y-3 p-5" noValidate>
      <h2 className="font-bold text-brand-900">Send adoption request</h2>
      <p className="text-sm text-slate-600">
        Introduce yourself: your home, experience with pets, and why {listing.name} would be happy with you.
      </p>
      <textarea
        className="input min-h-[7rem]"
        maxLength={500}
        value={message}
        onChange={(e) => setMessage(e.target.value)}
        aria-label="Message to the poster"
      />
      <div className="flex justify-between">
        <FieldError errors={fieldErrors} name="message" />
        <span className="ml-auto mt-1 text-sm text-slate-600">{message.length}/500</span>
      </div>
      {error && !Object.keys(fieldErrors).length && (
        <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>
      )}
      <button type="submit" className="btn-primary w-full" disabled={busy}>
        {busy ? 'Sending...' : 'Send request'}
      </button>
    </form>
  );
}

function MyRequest({ request, onChanged }) {
  const [error, setError] = useState('');

  async function cancel() {
    if (!(await confirmAction('Cancel your adoption request?'))) return;
    try {
      await api(`/api/adoption/requests/${request.id}/cancel`, { method: 'PATCH' });
      onChanged();
    } catch (e) {
      setError(e.message);
    }
  }

  return (
    <section className="card space-y-3 p-5">
      <div className="flex items-center justify-between">
        <h2 className="font-bold text-brand-900">Your request</h2>
        <StatusChip meta={REQUEST_STATUS} value={request.status} />
      </div>
      <p className="whitespace-pre-line text-sm text-slate-700">{request.message}</p>
      <p className="text-sm text-slate-600">Sent <DateTimeBadge value={request.createdAt} variant="text" /></p>
      {request.status === 'ACCEPTED' && (
        <p className="rounded-lg bg-mint-100 px-3 py-2 text-sm text-brand-800">
          Accepted! Contact the poster using the phone number above and arrange to meet in a public place.
        </p>
      )}
      {request.status === 'PENDING' && (
        <button type="button" className="btn-outline" onClick={cancel}>
          Cancel request
        </button>
      )}
      {error && <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>}
    </section>
  );
}

// Shown to the poster: the list of requests with Accept and Decline
function RequestInbox({ listing, onChanged }) {
  const [requests, setRequests] = useState(null);
  const [error, setError] = useState('');
  const [busyId, setBusyId] = useState(null);

  const load = useCallback(() => {
    api(`/api/adoption/listings/${listing.id}/requests`)
      .then((list) => {
        setRequests(list);
        setError('');
      })
      .catch((e) => setError(e.message));
  }, [listing.id]);

  useEffect(() => {
    load();
  }, [load, listing.status]);

  async function act(r, action) {
    if (action === 'accept' && !(await confirmAction(`Accept ${r.requesterName}? ${listing.name} will be marked adopted and other pending requests declined.`))) {
      return;
    }
    setBusyId(r.id);
    setError('');
    try {
      await api(`/api/adoption/requests/${r.id}/${action}`, { method: 'PATCH' });
      onChanged();
      load();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusyId(null);
    }
  }

  return (
    <section className="card space-y-3 p-5">
      <h2 className="font-bold text-brand-900">Adoption requests</h2>
      {error && <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>}
      {requests === null ? (
        <p className="text-sm text-slate-600">Loading requests...</p>
      ) : requests.length === 0 ? (
        <p className="text-sm text-slate-600">No requests yet. You will get a notification when someone asks.</p>
      ) : (
        <ul className="space-y-3">
          {requests.map((r) => (
            <li key={r.id} className="rounded-lg border border-slate-100 p-3">
              <div className="flex items-center justify-between gap-2">
                <span className="font-semibold text-slate-800">{r.requesterName}</span>
                <StatusChip meta={REQUEST_STATUS} value={r.status} />
              </div>
              <p className="mt-1 whitespace-pre-line text-sm text-slate-700">{r.message}</p>
              <p className="mt-1 text-sm text-slate-600"><DateTimeBadge value={r.createdAt} variant="text" /></p>
              {r.status === 'PENDING' && (listing.status === 'AVAILABLE' || listing.status === 'PENDING') && (
                <div className="mt-2 flex gap-2">
                  <button type="button" className="btn-primary" disabled={busyId === r.id} onClick={() => act(r, 'accept')}>
                    Accept
                  </button>
                  <button type="button" className="btn-outline" disabled={busyId === r.id} onClick={() => act(r, 'decline')}>
                    Decline
                  </button>
                </div>
              )}
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
