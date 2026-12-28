// Scans and sightings of a lost pet.
// Feature: Lost and Found.
// FLOW: GET /api/lost-found/reports/{id}/activity -> LostFoundScanLinkService.activity -> scans and messages, newest first.
'use client';

import { useEffect, useState } from 'react';
import { api } from '@/lib/api';

import { daysLabel, resolvedReasonLabel, telHref } from '@/features/lostfound/utils/lostFoundFormat';

import Emoji from '@/components/ui/Emoji';
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import { MapLink } from '@/components/ui/MapView';
import { hasCoords } from '@/lib/maps';

const DAY_MS = 24 * 60 * 60 * 1000;

const ICONS = {
  SCAN: { icon: 'mobile', className: 'bg-brand-100 text-brand-800' },
  SIGHTING: { icon: 'chat', className: 'bg-danger-100 text-danger-700' },
  REPORT_CREATED: { icon: 'note', className: 'bg-slate-100 text-slate-600' },
  FOUND: { icon: 'party', className: 'bg-brand-600 text-white' },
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
      setRunMessage(res.sent > 0 ? 'Reminder sent. Check your phone.' : res.message);
    } catch (e) {
      setRunError(e.message);
    } finally {
      setRunning(false);
    }
  }

  if (error) return <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>;
  if (!events) return <p className="text-sm text-slate-600">Loading activity...</p>;

  const newest = events.reduce((max, e) => (e.at && (!max || e.at > max) ? e.at : max), null);
  const quietDays = newest ? Math.floor((Date.now() - new Date(newest).getTime()) / DAY_MS) : 0;
  const counts = events.reduce((c, e) => ({ ...c, [e.type]: (c[e.type] || 0) + 1 }), {});

  return (
    <div className="space-y-4">
      <p className="text-sm text-slate-600">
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
            {running ? 'Sending...' : <><Emoji name="bell" decorative /> Send me a follow-up reminder now</>}
          </button>
          {runMessage && <p className="mt-2 text-sm font-semibold text-brand-800">{runMessage}</p>}
          {runError && <p className="mt-2 text-sm font-semibold text-danger-700">{runError}</p>}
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
  const map = hasCoords(e.latitude, e.longitude);

  return (
    <li className="relative">
      <span
        className={`absolute -left-[37px] top-0 flex h-8 w-8 items-center justify-center rounded-full text-sm ring-4 ring-white ${style.className}`}
        aria-hidden="true"
      >
        <Emoji name={style.icon} decorative />
      </span>
      <div className="flex flex-wrap items-center gap-2">
        <p className="text-sm font-bold text-slate-800">{title(e, petName)}</p>
        {e.type === 'SIGHTING' && e.seenByOwner === false && <span className="badge bg-danger-600 text-white">New</span>}
      </div>
      <DateTimeBadge value={e.at} className="mt-0.5" />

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
      {e.locationText && e.type !== 'FOUND' && <p className="mt-1 break-words text-sm text-slate-600"><Emoji name="pin" decorative /> {e.locationText}</p>}

      {(map || e.finderPhone || e.finderEmail) && (
        <div className="mt-2 flex flex-wrap gap-2">
          {e.finderPhone && (
            <a href={telHref(e.finderPhone)} className="btn-outline min-h-[44px]">
              <Emoji name="phone" decorative /> {e.finderPhone}
            </a>
          )}
          {e.finderEmail && (
            <a href={`mailto:${e.finderEmail}`} className="btn-outline min-h-[44px] break-all">
              <Emoji name="mail" decorative /> {e.finderEmail}
            </a>
          )}
          {map && <MapLink lat={e.latitude} lng={e.longitude} />}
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
