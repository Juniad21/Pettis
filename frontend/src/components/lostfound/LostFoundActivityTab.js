'use client';

import { useEffect, useState } from 'react';
import { api } from '@/lib/api';
import { formatDateTime, timeAgo } from '@/lib/format';
import { daysLabel, resolvedReasonLabel, telHref } from '@/lib/lostFoundFormat';
import { plainMapsLink } from '@/lib/lostFoundLinks';

const DAY_MS = 24 * 60 * 60 * 1000;

const ICONS = {
  SCAN: { icon: '📱', className: 'bg-brand-100 text-brand-800' },
  SIGHTING: { icon: '💬', className: 'bg-red-100 text-red-700' },
  REPORT_CREATED: { icon: '📝', className: 'bg-slate-100 text-slate-600' },
  FOUND: { icon: '🎉', className: 'bg-brand-600 text-white' },
};

/**
 * Owner-only timeline of a missing report: QR scans, finder messages, report created and found.
 * Opening it marks finder messages as seen (they show "New" this one time).
 */
export default function LostFoundActivityTab({ report }) {
  const [events, setEvents] = useState(null);
  const [error, setError] = useState('');
  const [running, setRunning] = useState(false);
  const [runMessage, setRunMessage] = useState('');
  const [runError, setRunError] = useState('');
  const petName = report.petName || 'your pet';
  const open = report.status === 'OPEN';

  useEffect(() => {
    let cancelled = false;
    setEvents(null);
    setError('');
    api(`/api/lost-found/reports/${report.id}/activity`)
      .then((list) => !cancelled && setEvents(list))
      .catch((e) => !cancelled && setError(e.message));
    return () => {
      cancelled = true;
    };
  }, [report.id, report.status]);

  async function sendReminder() {
    setRunning(true);
    setRunMessage('');
    setRunError('');
    try {
      const res = await api(`/api/lost-found/follow-up/run?reportId=${report.id}`, { method: 'POST' });
      setRunMessage(res.sent > 0 ? 'Reminder sent. Check your ntfy app.' : res.message);
    } catch (e) {
      setRunError(e.message);
    } finally {
      setRunning(false);
    }
  }

  if (error) return <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>;
  if (!events) return <p className="text-sm text-slate-500">Loading activity...</p>;

  const newest = events.reduce((max, e) => (e.at && (!max || e.at > max) ? e.at : max), null);
  const quietDays = newest ? Math.floor((Date.now() - new Date(newest).getTime()) / DAY_MS) : 0;
  const counts = events.reduce((c, e) => ({ ...c, [e.type]: (c[e.type] || 0) + 1 }), {});

  return (
    <div className="space-y-4">
      <p className="text-xs text-slate-500">
        {counts.SCAN || 0} QR {counts.SCAN === 1 ? 'scan' : 'scans'} · {counts.SIGHTING || 0} finder{' '}
        {counts.SIGHTING === 1 ? 'message' : 'messages'} since you reported {petName} missing.
      </p>

      {open && (
        <section className="rounded-2xl border border-sun-200 bg-sun-50 p-4">
          <h3 className="text-sm font-extrabold text-sun-600">
            {quietDays >= 1 ? `No activity for ${quietDays} ${quietDays === 1 ? 'day' : 'days'}` : 'Keep the search going'}
          </h3>
          <ul className="mt-2 list-disc space-y-1 pl-5 text-sm text-slate-700">
            <li>Share this report again in local groups and with neighbours.</li>
            <li>Call or visit nearby shelters and vets with a photo.</li>
            <li>Put up posters with a photo and your phone near where {petName} was last seen.</li>
            <li>Search at quiet times (dawn and dusk) and check the search conditions card.</li>
          </ul>
          <button
            type="button"
            onClick={sendReminder}
            disabled={running}
            className="btn-outline mt-3 min-h-[44px] w-full sm:w-auto"
          >
            {running ? 'Sending...' : '🔔 Send me a follow-up reminder now'}
          </button>
          {runMessage && <p className="mt-2 text-xs font-semibold text-brand-800">{runMessage}</p>}
          {runError && <p className="mt-2 text-xs font-semibold text-red-600">{runError}</p>}
        </section>
      )}

      <ol className="relative space-y-4 border-l-2 border-slate-100 pl-6">
        {events.map((e, i) => (
          <TimelineItem key={`${e.type}-${e.at}-${i}`} event={e} petName={petName} />
        ))}
      </ol>
    </div>
  );
}

function TimelineItem({ event: e, petName }) {
  const style = ICONS[e.type] || ICONS.REPORT_CREATED;
  const map = plainMapsLink(e.latitude, e.longitude);

  return (
    <li className="relative">
      <span
        className={`absolute -left-[37px] top-0 flex h-8 w-8 items-center justify-center rounded-full text-sm ring-4 ring-white ${style.className}`}
        aria-hidden="true"
      >
        {style.icon}
      </span>
      <div className="flex flex-wrap items-center gap-2">
        <p className="text-sm font-bold text-slate-800">{title(e, petName)}</p>
        {e.type === 'SIGHTING' && e.seenByOwner === false && <span className="badge bg-red-600 text-white">New</span>}
      </div>
      <p className="text-xs text-slate-500" title={formatDateTime(e.at)}>
        {timeAgo(e.at)} · {formatDateTime(e.at)}
      </p>

      {e.type === 'SIGHTING' && e.message && (
        <p className="mt-2 whitespace-pre-line break-words rounded-xl bg-slate-50 px-3 py-2 text-sm text-slate-800">
          {e.message}
        </p>
      )}
      {e.type === 'FOUND' && (e.reason || e.message) && (
        <p className="mt-1 break-words text-sm text-slate-700">
          {resolvedReasonLabel(e.reason)}
          {e.reason && e.message ? ' · ' : ''}
          {e.message}
        </p>
      )}
      {e.locationText && e.type !== 'FOUND' && <p className="mt-1 break-words text-xs text-slate-600">📍 {e.locationText}</p>}

      {(map || e.finderPhone || e.finderEmail) && (
        <div className="mt-2 flex flex-wrap gap-2">
          {e.finderPhone && (
            <a href={telHref(e.finderPhone)} className="btn-outline min-h-[44px] text-xs">
              📞 {e.finderPhone}
            </a>
          )}
          {e.finderEmail && (
            <a href={`mailto:${e.finderEmail}`} className="btn-outline min-h-[44px] break-all text-xs">
              ✉️ {e.finderEmail}
            </a>
          )}
          {map && (
            <a href={map} target="_blank" rel="noreferrer" className="btn-outline min-h-[44px] text-xs">
              🗺️ Open in Maps
            </a>
          )}
        </div>
      )}
    </li>
  );
}

function title(e, petName) {
  switch (e.type) {
    case 'SCAN':
      return e.latitude !== null && e.latitude !== undefined ? 'QR tag scanned · location shared' : 'QR tag scanned';
    case 'SIGHTING':
      return `Message from ${e.finderName || 'a finder'}`;
    case 'FOUND':
      return `${petName} was found ${daysLabel(e.daysMissing)}`.trim();
    default:
      return 'Missing report created';
  }
}
