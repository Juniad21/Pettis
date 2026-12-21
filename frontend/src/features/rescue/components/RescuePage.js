// Report a stray and choose what volunteers may see.
// Feature: Volunteers, Rescue and Foster.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import ModuleTiles from '@/components/ModuleTiles';
import Button from '@/components/ui/Button';
import Field from '@/components/ui/Field';
import { mapHref } from '@/lib/maps';
import { MapLink } from '@/components/ui/MapView';
import OptionCards from '@/components/ui/OptionCards';
import PhotoPicker from '@/components/ui/PhotoPicker';
import {
  ANIMAL_OPTIONS,
  CONDITIONS,
  RESCUE_SOURCE,
  RESCUE_STATUS,
  optionsOf,
  resolutionLabel,
} from '@/features/rescue/utils/rescueFormat';
import { EmptyState, ErrorBanner, FieldError, ModuleHeader, Pager } from '@/components/ui/CareUi';
import { Chip, LocationButton, SuccessBanner, Tabs, Timeline } from '@/features/rescue/components/RescueUi';
import PetAvatar from '@/components/ui/PetAvatar';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import SafeImage from '@/components/ui/SafeImage';

const TABS = [
  { value: 'report', label: 'Report an animal', icon: 'megaphone' },
  { value: 'reports', label: 'My reports', icon: 'clipboard' },
  { value: 'privacy', label: 'Privacy', icon: 'lock' },
];

export default function RescueHubPage() {
  const [tab, setTab] = useState('report');
  const [focusCase, setFocusCase] = useState(null);

  // ?tab=reports|privacy and ?case=<id> come from notification links
  useEffect(() => {
    const params = new URLSearchParams(window.location.search);
    const caseId = params.get('case');
    if (caseId) {
      setFocusCase(Number(caseId));
      setTab('reports');
    } else if (params.get('tab') && TABS.some((t) => t.value === params.get('tab'))) {
      setTab(params.get('tab'));
    }
  }, []);

  return (
    <div className="space-y-6">
      <ModuleHeader
        icon="ambulance"
        tone="red"
        title="Rescue and foster"
        subtitle="Tell volunteers about an animal that needs help, then follow the rescue here."
      >
        <Link href="/foster" className="btn-outline">
          <Emoji name="house" decorative /> Foster board
        </Link>
        <Link href="/blood" className="btn-outline">
          <Emoji name="drop-of-blood" decorative /> Blood donors
        </Link>
      </ModuleHeader>

      <ModuleTiles of="rescue" />

      <Tabs tabs={TABS} value={tab} onChange={setTab} />

      {tab === 'report' && <StrayForm onReported={() => setTab('reports')} />}
      {tab === 'reports' && <MyReports focusCase={focusCase} />}
      {tab === 'privacy' && <PrivacyTab />}
    </div>
  );
}

function StrayForm({ onReported }) {
  const [form, setForm] = useState({ species: 'Dog', description: '', condition: 'HIGH', address: '', latitude: null, longitude: null });
  const [photo, setPhoto] = useState(null);
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);
  const [done, setDone] = useState('');

  const set = (key) => (e) => setForm((f) => ({ ...f, [key]: e.target.value }));

  async function submit(e) {
    e.preventDefault();
    setSaving(true);
    setError('');
    setDone('');
    setFieldErrors({});
    const fd = new FormData();
    fd.append('species', form.species);
    fd.append('description', form.description);
    fd.append('condition', form.condition);
    fd.append('address', form.address);
    if (form.latitude !== null) {
      fd.append('latitude', String(form.latitude));
      fd.append('longitude', String(form.longitude));
    }
    if (photo) fd.append('photo', photo);
    try {
      await api('/api/rescue/stray', { method: 'POST', body: fd });
      setDone('Thank you! Nearby volunteers have been notified. Follow the case under My Reports.');
      setForm({ species: 'Dog', description: '', condition: 'HIGH', address: '', latitude: null, longitude: null });
      setPhoto(null);
      setTimeout(onReported, 1200);
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
    } finally {
      setSaving(false);
    }
  }

  return (
    <form onSubmit={submit} className="card space-y-5 p-5 sm:p-6">
      <div>
        <h2 className="section-title">Report a stray or hurt animal</h2>
        <p className="text-slate-600">
          Volunteers near the place you describe are told at once. If the animal may die, call a vet right away too.
        </p>
      </div>
      <OptionCards
        legend="What animal is it?"
        options={ANIMAL_OPTIONS}
        value={form.species}
        onChange={(species) => setForm((f) => ({ ...f, species }))}
        columns={5}
        error={fieldErrors.species}
      />
      <OptionCards
        legend="How is the animal?"
        options={optionsOf(CONDITIONS)}
        value={form.condition}
        onChange={(condition) => setForm((f) => ({ ...f, condition }))}
        columns={2}
        error={fieldErrors.condition}
      />
      <Field label="What did you see?" required error={fieldErrors.description}>
        <textarea className="input" rows={3} value={form.description} onChange={set('description')} minLength={10} maxLength={800} placeholder="A small dog with a hurt leg, hiding under a parked car..." />
      </Field>
      <Field label="Address or landmark" required error={fieldErrors.address}>
        <input className="input" value={form.address} onChange={set('address')} maxLength={250} placeholder="Near the mosque, Road 7, Mirpur 10, Dhaka" />
      </Field>
      <LocationButton
        located={form.latitude !== null}
        label="Add my exact location"
        onLocated={({ lat, lng }) => setForm((f) => ({ ...f, latitude: lat, longitude: lng }))}
      />
      <FieldError errors={fieldErrors} name="latitude" />
      <PhotoPicker key={photo ? 'chosen' : 'empty'} label="Photo (optional)" onFile={setPhoto} onRemove={() => setPhoto(null)} error={fieldErrors.photo} fallbackEmoji="paw" />
      <SuccessBanner message={done} />
      <ErrorBanner message={error} />
      <Button type="submit" variant="danger" icon="megaphone" full loading={saving}>
        Tell volunteers now
      </Button>
    </form>
  );
}

function MyReports({ focusCase }) {
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    api(`/api/rescue/cases/mine?page=${page}&size=10`)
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
  }, [page, reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);
  const items = data?.items || [];

  if (loading && !data) return <Spinner />;

  return (
    <div className="space-y-3">
      <ErrorBanner message={error} onRetry={reload} />
      {items.length === 0 && !error ? (
        <EmptyState emoji="paw" title="No rescue cases yet">
          Strays you report, and rescues of your pets or your SOS requests, appear here with their timeline.
        </EmptyState>
      ) : (
        <ul className={`space-y-4 ${loading ? 'opacity-60' : ''}`}>
          {items.map((c) => (
            <li key={c.id} className={`card space-y-3 p-5 ${focusCase === c.id ? 'ring-2 ring-brand-500' : ''}`}>
              <div className="flex flex-wrap items-center gap-2">
                <Chip meta={RESCUE_STATUS} value={c.status} />
                <Chip meta={CONDITIONS} value={c.condition} />
                <span className="badge bg-slate-100 text-slate-600">
                  <Emoji name={RESCUE_SOURCE[c.source]?.icon} decorative /> {RESCUE_SOURCE[c.source]?.label}
                </span>
                {c.resolution && <span className="badge bg-info-50 text-info-700">{resolutionLabel(c.resolution)}</span>}
              </div>
              <div className="flex gap-3">
                {c.photoUrl && (
                  <SafeImage src={c.photoUrl} alt="" className="h-20 w-20 shrink-0 rounded-2xl" fallbackEmoji="paw" />
                )}
                <div className="space-y-1">
                  <DateTimeBadge value={c.createdAt} column />
                  <p className="font-semibold text-slate-900">
                    {c.petName ? `${c.petName} (${c.species})` : c.species} · {c.address}
                  </p>
                  <p className="text-sm text-slate-600">{c.description}</p>
                  <p className="text-xs text-slate-600">
                    {c.reportedByMe ? 'Reported by you' : `Opened by ${c.reporterFirstName}`}
                    {c.latitude !== null && c.latitude !== undefined && (
                      <>
                        {' · '}
                        <MapLink lat={c.latitude} lng={c.longitude} className="text-btn">
                          Open map
                        </MapLink>
                      </>
                    )}
                  </p>
                </div>
              </div>
              {c.claimedByName && (
                <p className="rounded-lg bg-mint-100 px-3 py-2 text-sm text-brand-800">
                  Volunteer {c.claimedByName} is handling this case
                  {c.volunteerPhone ? (
                    <>
                      {' · '}
                      <a href={`tel:${c.volunteerPhone}`} className="font-semibold underline">
                        {c.volunteerPhone}
                      </a>
                    </>
                  ) : null}
                </p>
              )}
              <Timeline updates={c.updates} />
            </li>
          ))}
        </ul>
      )}
      <Pager page={page} totalPages={data?.totalPages} onChange={setPage} />
    </div>
  );
}

function PrivacyTab() {
  const [consents, setConsents] = useState(null);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [page, setPage] = useState(0);
  const [log, setLog] = useState(null);
  const [logError, setLogError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let cancelled = false;
    api('/api/rescue/consents')
      .then((res) => !cancelled && setConsents(res || []))
      .catch((e) => !cancelled && setError(e.message));
    return () => {
      cancelled = true;
    };
  }, [reloadKey]);

  useEffect(() => {
    let cancelled = false;
    api(`/api/rescue/access-log?page=${page}&size=10`)
      .then((res) => {
        if (cancelled) return;
        setLog(res);
        setLogError('');
      })
      .catch((e) => !cancelled && setLogError(e.message));
    return () => {
      cancelled = true;
    };
  }, [page]);

  async function toggle(c, share) {
    setError('');
    setNotice('');
    try {
      const updated = await api(`/api/rescue/consents/${c.petId}`, { method: 'PATCH', body: { share } });
      setConsents((list) => list.map((x) => (x.petId === c.petId ? updated : x)));
      setNotice(share ? `Volunteers who scan ${c.petName}'s tag will see a medical summary.` : `${c.petName}'s medical details are private again.`);
    } catch (e) {
      setError(e.message);
    }
  }

  return (
    <div className="space-y-6">
      <section className="card space-y-3 p-5">
        <h2 className="text-lg font-bold text-brand-900">Share medical details with rescue volunteers</h2>
        <p className="text-sm text-slate-600">
          When a volunteer account scans your pet&apos;s tag, they always see the same public details as anyone who
          scans it. If you turn sharing on, they also see allergies, the last five health records and vaccination status,
          which can help in an emergency. Your email is never shown, and every scan is logged below.
        </p>
        <SuccessBanner message={notice} />
        <ErrorBanner message={error} onRetry={() => setReloadKey((k) => k + 1)} />
        {consents === null && !error ? (
          <Spinner />
        ) : consents && consents.length === 0 ? (
          <p className="text-sm text-slate-600">
            You have no pets yet.{' '}
            <Link href="/dashboard" className="font-semibold text-brand-700 hover:underline">
              Add a pet
            </Link>
          </p>
        ) : (
          <ul className="divide-y divide-slate-100">
            {(consents || []).map((c) => (
              <li key={c.petId} className="flex items-center gap-3 py-3">
                <PetAvatar photoUrl={c.photoUrl} species={c.species} name={c.petName} size="h-10 w-10" />
                <div className="min-w-0 flex-1">
                  <p className="font-semibold text-slate-800">{c.petName}</p>
                  <p className="text-sm text-slate-600">Tag {c.tagCode}</p>
                </div>
                <label className="flex items-center gap-2 text-sm text-slate-700">
                  <input
                    type="checkbox"
                    role="switch"
                    aria-checked={c.shareMedicalWithVolunteers}
                    checked={c.shareMedicalWithVolunteers}
                    onChange={(e) => toggle(c, e.target.checked)}
                    className="h-5 w-5 accent-brand-700"
                  />
                  {c.shareMedicalWithVolunteers ? 'Sharing' : 'Private'}
                </label>
              </li>
            ))}
          </ul>
        )}
      </section>

      <section className="card space-y-3 p-5">
        <h2 className="text-lg font-bold text-brand-900">Volunteer scan history</h2>
        <ErrorBanner message={logError} />
        {log === null && !logError ? (
          <Spinner />
        ) : !log || log.items.length === 0 ? (
          <p className="text-sm text-slate-600">No volunteer has scanned your pets&apos; tags yet.</p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead className="text-xs uppercase text-slate-600">
                <tr>
                  <th className="py-2 pr-3">When</th>
                  <th className="py-2 pr-3">Pet</th>
                  <th className="py-2 pr-3">Volunteer</th>
                  <th className="py-2 pr-3">Medical shown</th>
                  <th className="py-2">Near</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {log.items.map((l) => (
                  <tr key={l.id}>
                    <td className="py-2 pr-3 text-slate-600"><DateTimeBadge value={l.createdAt} column /></td>
                    <td className="py-2 pr-3 font-semibold text-slate-800">{l.petName}</td>
                    <td className="py-2 pr-3 text-slate-700">{l.volunteerName}</td>
                    <td className="py-2 pr-3">{l.medicalShown ? 'Yes' : 'No'}</td>
                    <td className="py-2">
                      {l.latitude !== null && l.latitude !== undefined ? (
                        <a href={mapHref(l.latitude, l.longitude)} target="_blank" rel="noreferrer" className="text-btn">
                          Map
                        </a>
                      ) : (
                        <span className="text-slate-600">Not shared</span>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        <Pager page={page} totalPages={log?.totalPages} onChange={setPage} />
      </section>
    </div>
  );
}
