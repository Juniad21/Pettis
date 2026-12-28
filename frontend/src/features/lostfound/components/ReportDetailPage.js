// One report with matches and activity.
// Feature: Lost and Found.
// FLOW: three GET requests for one report: the report, the weather and the possible matches. The buttons below change it.
'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams, useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import Tabs from '@/components/ui/Tabs';
import PetAvatar from '@/components/ui/PetAvatar';
import Spinner from '@/components/ui/Spinner';
import MatchList from '@/features/lostfound/components/MatchList';
import WeatherAdviceCard from '@/features/lostfound/components/WeatherAdviceCard';
import LostFoundActivityTab from '@/features/lostfound/components/LostFoundActivityTab';
import LostFoundResolveDialog from '@/features/lostfound/components/LostFoundResolveDialog';
import {
  MAX_COMPARE,
  TYPE_BADGES,
  daysLabel,
  eventLabel,
  statusBadge,
  genderLabel,
  reportTitle,
  sizeLabel,
  telHref,
} from '@/features/lostfound/utils/lostFoundFormat';
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import Emoji from '@/components/ui/Emoji';
import MapView from '@/components/ui/MapView';
import { confirmAction } from '@/components/ui/Modal';
import SafeImage from '@/components/ui/SafeImage';

export default function PetReportPage() {
  const { id } = useParams();
  const router = useRouter();
  const [report, setReport] = useState(null);
  const [error, setError] = useState('');
  const [weather, setWeather] = useState(null);
  const [weatherLoading, setWeatherLoading] = useState(true);
  const [weatherError, setWeatherError] = useState('');
  const [matches, setMatches] = useState(null);
  const [matchesLoading, setMatchesLoading] = useState(true);
  const [matchesError, setMatchesError] = useState('');
  const [selected, setSelected] = useState([]);
  const [busy, setBusy] = useState(false);
  const [actionError, setActionError] = useState('');
  // QR + Lost & Found link: owner's Activity tab (open it with #activity, as the ntfy alert does) and found dialog
  const [tab, setTab] = useState('details');
  const [resolveOpen, setResolveOpen] = useState(false);

  useEffect(() => {
    if (typeof window !== 'undefined' && window.location.hash === '#activity') setTab('activity');
  }, [id]);

  useEffect(() => {
    let cancelled = false;
    setReport(null);
    setError('');
    setSelected([]);
    api(`/api/lost-found/reports/${id}`)
      .then((r) => !cancelled && setReport(r))
      .catch((e) => !cancelled && setError(e.message));

    // Weather and matches load on their own: a slow or failed call never blocks the report
    setWeatherLoading(true);
    setWeatherError('');
    api(`/api/lost-found/reports/${id}/weather`)
      .then((w) => !cancelled && setWeather(w))
      .catch((e) => !cancelled && setWeatherError(e.status === 404 ? '' : 'Weather is not available right now.'))
      .finally(() => !cancelled && setWeatherLoading(false));

    setMatchesLoading(true);
    setMatchesError('');
    api(`/api/lost-found/reports/${id}/matches`)
      .then((m) => !cancelled && setMatches(m))
      .catch((e) => !cancelled && setMatchesError(e.message))
      .finally(() => !cancelled && setMatchesLoading(false));
    return () => {
      cancelled = true;
    };
  }, [id]);

  // Close or reopen the report. MODIFY: the function of a new button copies this one: api(...), then setReport(answer).
  async function setResolved(resolved, extra = {}) {
    setBusy(true);
    setActionError('');
    try {
      setReport(await api(`/api/lost-found/reports/${id}/resolved`, { method: 'PATCH', body: { resolved, ...extra } }));
    } catch (e) {
      setActionError(e.message);
    } finally {
      setBusy(false);
    }
  }

  /** From the "How was <pet> found?" dialog. Errors are shown in the dialog. */
  async function markFound({ reason, note }) {
    const updated = await api(`/api/lost-found/reports/${id}/resolved`, {
      method: 'PATCH',
      body: { resolved: true, reason, note },
    });
    setReport(updated);
    setResolveOpen(false);
  }

  async function handleDelete() {
    if (!(await confirmAction(`Delete the report for ${reportTitle(report)}? This cannot be undone.`))) return;
    setBusy(true);
    setActionError('');
    try {
      await api(`/api/lost-found/reports/${id}`, { method: 'DELETE' });
      router.push('/lost-found');
    } catch (e) {
      setActionError(e.message);
      setBusy(false);
    }
  }

  function toggleSelected(otherId) {
    setSelected((s) =>
      s.includes(otherId) ? s.filter((x) => x !== otherId) : s.length >= MAX_COMPARE - 1 ? s : [...s, otherId],
    );
  }

  if (error) {
    return (
      <div className="space-y-4">
        <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>
      </div>
    );
  }
  if (!report) return <Spinner />;

  const badge = TYPE_BADGES[report.type];
  const resolved = report.status === 'RESOLVED';
  const status = statusBadge(report);
  const isMissing = report.type === 'MISSING';
  const showTabs = report.isMine && isMissing;
  const title = reportTitle(report);

  return (
    <div className="space-y-5">
      <div className="grid gap-5 lg:grid-cols-[1fr_340px]">
        <div className="min-w-0 space-y-5">
          {showTabs && (
            <Tabs
              value={tab}
              onChange={setTab}
              tabs={[
                { value: 'details', label: 'Details', icon: 'page' },
                { value: 'activity', label: 'Activity', icon: 'bell' },
              ]}
            />
          )}
          {showTabs && tab === 'activity' ? (
            <section className="card p-4 sm:p-6">
              <LostFoundActivityTab report={report} />
            </section>
          ) : (
          <>
          <article className="card overflow-hidden">
            {report.photoUrl ? (
              <SafeImage src={report.photoUrl} alt={title} className="h-72 w-full sm:h-96" fallbackEmoji="search" />
            ) : (
              <div className="flex h-56 w-full flex-col items-center justify-center gap-2 bg-mint-100">
                <PetAvatar species={report.species} name={title} size="h-24 w-24" />
                <p className="text-sm text-slate-600">No photo yet</p>
              </div>
            )}

            <div className="space-y-4 p-4 sm:p-6">
              <div className="flex flex-wrap items-center gap-2">
                {badge && <span className={`badge ${badge.className}`}>{badge.label}</span>}
                {status && <span className={`badge ${status.className}`}>{status.label}</span>}
                {report.isMine && <span className="badge bg-mint-100 text-brand-700">Your report</span>}
              </div>
              <div>
                <h1 className="break-words text-2xl font-extrabold text-brand-900 sm:text-3xl">{title}</h1>
                <p className="text-sm text-slate-600">
                  {eventLabel(report)} · <Emoji name="pin" decorative /> {report.locationText}
                </p>
              </div>

              {resolved && isMissing && (
                <div className="rounded-xl border border-brand-200 bg-mint-100 px-3 py-3 text-sm text-brand-800">
                  <p className="font-extrabold">
                    <Emoji name="party" decorative /> {title} was found {daysLabel(report.daysMissing)}
                    {report.resolvedAt && <> (<DateTimeBadge value={report.resolvedAt} variant="text" />)</>}.
                  </p>
                  {report.resolvedNote && <p className="mt-1 break-words">{report.resolvedNote}</p>}
                </div>
              )}
              {resolved && !isMissing && (
                <p className="rounded-lg bg-mint-100 px-3 py-2 text-sm text-brand-800">
                  <Emoji name="party" decorative /> Back home{report.resolvedAt && <> since <DateTimeBadge value={report.resolvedAt} variant="text" /></>}.
                </p>
              )}

              <dl className="grid grid-cols-2 gap-2 text-sm sm:grid-cols-3">
                <Detail label="Species" value={report.species} />
                <Detail label="Breed" value={report.breed} />
                <Detail label="Color" value={report.color} />
                <Detail label="Size" value={sizeLabel(report.sizeLabel)} />
                {/* MODIFY: show a new field:  <Detail label="Reward" value={report.reward} /> */}
                <Detail label="Gender" value={genderLabel(report.gender)} />
                <Detail
                  label="Approx. age"
                  value={
                    report.approxAgeYears === null || report.approxAgeYears === undefined
                      ? ''
                      : `${report.approxAgeYears} ${report.approxAgeYears === 1 ? 'year' : 'years'}`
                  }
                />
                <Detail label={report.type === 'FOUND' ? 'Date found' : 'Last seen'} value={<DateTimeBadge value={report.eventDate} dateOnly />} />
                <Detail label="Reported by" value={report.reporterName} />
                <Detail label="Posted" value={<DateTimeBadge value={report.createdAt} />} />
              </dl>

              <div>
                <h2 className="text-sm font-extrabold text-brand-900">Description</h2>
                <p className="mt-1 whitespace-pre-line break-words text-sm text-slate-700">{report.description}</p>
              </div>
              {report.distinguishingMarks && (
                <div>
                  <h2 className="text-sm font-extrabold text-brand-900">Distinguishing marks</h2>
                  <p className="mt-1 break-words text-sm text-slate-700">{report.distinguishingMarks}</p>
                </div>
              )}

              <MapView
                lat={report.latitude}
                lng={report.longitude}
                address={report.locationText}
                label={report.type === 'FOUND' ? 'Found here' : 'Last seen here'}
              />

              {report.isMine && (
                <div className="flex flex-wrap items-center gap-2 border-t border-slate-100 pt-4">
                  <button
                    type="button"
                    onClick={() => (isMissing && !resolved ? setResolveOpen(true) : setResolved(!resolved))}
                    disabled={busy}
                    className="btn-primary"
                  >
                    {isMissing ? (resolved ? 'Reopen' : <><Emoji name="party" decorative /> Mark as found</>) : resolved ? 'Reopen report' : <><Emoji name="party" decorative /> Mark as reunited</>}
                  </button>
                  {/* MODIFY: new button for the owner of the report:
                      <button type="button" className="btn-outline" onClick={() => window.print()}>Print poster</button> */}
                  <Link href={`/lost-found/${report.id}/edit`} className="btn-outline">
                    Edit
                  </Link>
                  <button
                    type="button"
                    onClick={handleDelete}
                    disabled={busy}
                    className="btn-outline !text-danger-700 hover:!bg-danger-50 sm:ml-auto"
                  >
                    Delete
                  </button>
                  {actionError && (
                    <p className="basis-full rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{actionError}</p>
                  )}
                </div>
              )}
            </div>
          </article>

          <MatchList
            matches={matches}
            loading={matchesLoading}
            error={matchesError}
            type={report.type}
            selected={selected}
            onToggle={toggleSelected}
            canSelectMore={selected.length < MAX_COMPARE - 1}
          />
          {selected.length > 0 && (
            <div className="flex flex-wrap items-center gap-3">
              <Link href={`/lost-found/compare?ids=${[report.id, ...selected].join(',')}`} className="btn-primary">
                Compare ({selected.length + 1})
              </Link>
              <button type="button" onClick={() => setSelected([])} className="btn-outline">
                Clear
              </button>
              <span className="text-sm text-slate-600">This report plus up to {MAX_COMPARE - 1} matches.</span>
            </div>
          )}
          </>
          )}
        </div>

        <aside className="h-fit space-y-4">
          <section className="card p-5">
            <h2 className="text-base font-extrabold text-brand-900">Contact</h2>
            <p className="text-sm text-slate-600">
              {report.type === 'FOUND' ? 'Think this is your pet? Reach the finder.' : 'Seen this pet? Let the owner know.'}
            </p>
            <p className="mt-3 text-sm font-bold text-slate-800">{report.contactName}</p>
            <div className="mt-3 flex flex-col gap-2">
              <a href={telHref(report.contactPhone)} className="btn-accent btn-lg">
                <Emoji name="phone" decorative /> Call {report.contactPhone}
              </a>
              {report.contactEmail && (
                <a href={`mailto:${report.contactEmail}`} className="btn-outline break-all">
                  <Emoji name="mail" decorative /> {report.contactEmail}
                </a>
              )}
            </div>
            <p className="mt-3 text-sm text-slate-600">
              Meet in a public place and ask for proof of ownership (photos, vet records) before handing a pet over.
            </p>
          </section>

          <WeatherAdviceCard advice={weather} loading={weatherLoading} error={weatherError} />
        </aside>
      </div>

      {resolveOpen && (
        <LostFoundResolveDialog petName={title} onConfirm={markFound} onClose={() => setResolveOpen(false)} />
      )}
    </div>
  );
}

function Detail({ label, value }) {
  return (
    <div className="rounded-lg bg-slate-50 p-2">
      <dt className="text-xs font-bold uppercase tracking-wide text-slate-600">{label}</dt>
      <dd className="break-words font-bold text-slate-700">{value || 'Unknown'}</dd>
    </div>
  );
}
