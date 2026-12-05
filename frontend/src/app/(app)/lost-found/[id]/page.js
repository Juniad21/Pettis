'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams, useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import PetAvatar from '@/components/PetAvatar';
import Spinner from '@/components/Spinner';
import MatchList from '@/components/lostfound/MatchList';
import WeatherAdviceCard from '@/components/lostfound/WeatherAdviceCard';
import LostFoundActivityTab from '@/components/lostfound/LostFoundActivityTab';
import LostFoundResolveDialog from '@/components/lostfound/LostFoundResolveDialog';
import {
  MAX_COMPARE,
  TYPE_BADGES,
  daysLabel,
  eventLabel,
  statusBadge,
  formatDate,
  genderLabel,
  mapsUrl,
  reportTitle,
  sizeLabel,
  telHref,
} from '@/lib/lostFoundFormat';
import { formatDateTime } from '@/lib/format';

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
    if (!window.confirm(`Delete the report for ${reportTitle(report)}? This cannot be undone.`)) return;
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
        <BackLink />
        <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>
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
  const map = mapsUrl(report.latitude, report.longitude);

  return (
    <div className="space-y-5">
      <BackLink />

      <div className="grid gap-5 lg:grid-cols-[1fr_340px]">
        <div className="min-w-0 space-y-5">
          {showTabs && (
            <div className="flex gap-1 rounded-xl bg-white p-1 shadow-card ring-1 ring-black/5" role="tablist">
              {[
                { key: 'details', label: 'Details' },
                { key: 'activity', label: 'Activity' },
              ].map((t) => (
                <button
                  key={t.key}
                  type="button"
                  role="tab"
                  aria-selected={tab === t.key}
                  onClick={() => setTab(t.key)}
                  className={`min-h-[44px] flex-1 rounded-lg px-3 text-sm font-semibold transition ${
                    tab === t.key ? 'bg-brand-700 text-white' : 'text-slate-600 hover:bg-slate-100'
                  }`}
                >
                  {t.label}
                </button>
              ))}
            </div>
          )}
          {showTabs && tab === 'activity' ? (
            <section className="card p-4 sm:p-6">
              <LostFoundActivityTab report={report} />
            </section>
          ) : (
          <>
          <article className="card overflow-hidden">
            {report.photoUrl ? (
              // eslint-disable-next-line @next/next/no-img-element
              <img src={report.photoUrl} alt={title} className="max-h-[420px] w-full bg-slate-100 object-cover" />
            ) : (
              <div className="flex h-56 w-full flex-col items-center justify-center gap-2 bg-brand-50">
                <PetAvatar species={report.species} name={title} size="h-24 w-24" />
                <p className="text-xs text-slate-500">No photo yet</p>
              </div>
            )}

            <div className="space-y-4 p-4 sm:p-6">
              <div className="flex flex-wrap items-center gap-2">
                {badge && <span className={`badge ${badge.className}`}>{badge.label}</span>}
                {status && <span className={`badge ${status.className}`}>{status.label}</span>}
                {report.isMine && <span className="badge bg-brand-50 text-brand-700">Your report</span>}
              </div>
              <div>
                <h1 className="break-words text-2xl font-extrabold text-slate-900 sm:text-3xl">{title}</h1>
                <p className="text-sm text-slate-500">
                  {eventLabel(report)} · 📍 {report.locationText}
                </p>
              </div>

              {resolved && isMissing && (
                <div className="rounded-xl border border-brand-200 bg-brand-50 px-3 py-3 text-sm text-brand-800">
                  <p className="font-extrabold">
                    🎉 {title} was found {daysLabel(report.daysMissing)}
                    {report.resolvedAt ? ` (${formatDateTime(report.resolvedAt)})` : ''}.
                  </p>
                  {report.resolvedNote && <p className="mt-1 break-words">{report.resolvedNote}</p>}
                </div>
              )}
              {resolved && !isMissing && (
                <p className="rounded-lg bg-brand-50 px-3 py-2 text-sm text-brand-800">
                  🎉 Marked as reunited{report.resolvedAt ? ` on ${formatDateTime(report.resolvedAt)}` : ''}.
                </p>
              )}

              <dl className="grid grid-cols-2 gap-2 text-xs sm:grid-cols-3">
                <Detail label="Species" value={report.species} />
                <Detail label="Breed" value={report.breed} />
                <Detail label="Color" value={report.color} />
                <Detail label="Size" value={sizeLabel(report.sizeLabel)} />
                <Detail label="Gender" value={genderLabel(report.gender)} />
                <Detail
                  label="Approx. age"
                  value={
                    report.approxAgeYears === null || report.approxAgeYears === undefined
                      ? ''
                      : `${report.approxAgeYears} ${report.approxAgeYears === 1 ? 'year' : 'years'}`
                  }
                />
                <Detail label={report.type === 'FOUND' ? 'Date found' : 'Last seen'} value={formatDate(report.eventDate)} />
                <Detail label="Reported by" value={report.reporterName} />
                <Detail label="Posted" value={formatDateTime(report.createdAt)} />
              </dl>

              <div>
                <h2 className="text-sm font-extrabold text-slate-800">Description</h2>
                <p className="mt-1 whitespace-pre-line break-words text-sm text-slate-700">{report.description}</p>
              </div>
              {report.distinguishingMarks && (
                <div>
                  <h2 className="text-sm font-extrabold text-slate-800">Distinguishing marks</h2>
                  <p className="mt-1 break-words text-sm text-slate-700">{report.distinguishingMarks}</p>
                </div>
              )}

              {map && (
                <a href={map} target="_blank" rel="noreferrer" className="btn-outline">
                  🗺️ Open in Maps
                </a>
              )}

              {report.isMine && (
                <div className="flex flex-wrap items-center gap-2 border-t border-slate-100 pt-4">
                  <button
                    type="button"
                    onClick={() => (isMissing && !resolved ? setResolveOpen(true) : setResolved(!resolved))}
                    disabled={busy}
                    className="btn-primary"
                  >
                    {isMissing ? (resolved ? 'Reopen' : '🎉 Mark as found') : resolved ? 'Reopen report' : '🎉 Mark as reunited'}
                  </button>
                  <Link href={`/lost-found/${report.id}/edit`} className="btn-outline">
                    Edit
                  </Link>
                  <button
                    type="button"
                    onClick={handleDelete}
                    disabled={busy}
                    className="btn-outline !text-red-600 hover:!bg-red-50 sm:ml-auto"
                  >
                    Delete
                  </button>
                  {actionError && (
                    <p className="basis-full rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{actionError}</p>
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
              <span className="text-xs text-slate-500">This report plus up to {MAX_COMPARE - 1} matches.</span>
            </div>
          )}
          </>
          )}
        </div>

        <aside className="h-fit space-y-4">
          <section className="card p-5">
            <h2 className="text-base font-extrabold text-slate-900">Contact</h2>
            <p className="text-xs text-slate-500">
              {report.type === 'FOUND' ? 'Think this is your pet? Reach the finder.' : 'Seen this pet? Let the owner know.'}
            </p>
            <p className="mt-3 text-sm font-bold text-slate-800">{report.contactName}</p>
            <div className="mt-3 flex flex-col gap-2">
              <a href={telHref(report.contactPhone)} className="btn-primary">
                📞 Call {report.contactPhone}
              </a>
              {report.contactEmail && (
                <a href={`mailto:${report.contactEmail}`} className="btn-outline break-all">
                  ✉️ {report.contactEmail}
                </a>
              )}
            </div>
            <p className="mt-3 text-[11px] text-slate-400">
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

function BackLink() {
  return (
    <Link href="/lost-found" className="text-sm font-semibold text-brand-700 hover:underline">
      ← Back to Lost &amp; Found
    </Link>
  );
}

function Detail({ label, value }) {
  return (
    <div className="rounded-lg bg-slate-50 p-2">
      <dt className="text-[10px] font-bold uppercase tracking-wide text-slate-400">{label}</dt>
      <dd className="break-words font-bold text-slate-700">{value || 'Unknown'}</dd>
    </div>
  );
}
