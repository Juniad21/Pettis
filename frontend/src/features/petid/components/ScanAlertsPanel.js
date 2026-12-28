// The latest scans of the owner's tags.
// Feature: Smart Pet ID and scan alerts.
'use client';

import DateTimeBadge from '@/components/ui/DateTimeBadge';
import Emoji from '@/components/ui/Emoji';
import { MapLink } from '@/components/ui/MapView';

const STATUS = {
  NEW: { label: 'New', style: 'bg-accent-600 text-white' },
  SEEN: { label: 'Seen', style: 'bg-sun-100 text-sun-700' },
  RESOLVED: { label: 'Resolved', style: 'bg-slate-100 text-slate-700' },
};

/** The latest scans of the owner's tags, newest first. */
export default function ScanAlertsPanel({ alerts, onStatus }) {
  return (
    <section className="card p-5">
      <h2 className="section-title flex items-center gap-2">
        <Emoji name="bell" size={22} decorative />
        Recent scans
      </h2>
      <p className="mb-4 text-sm text-slate-600">You see a scan here the moment someone scans a tag.</p>

      {alerts.length === 0 ? (
        <div className="rounded-2xl bg-mint-50 p-6 text-center text-base text-slate-700">
          <Emoji name="camera" size={36} decorative />
          <p className="mt-2">No scans yet. Scan a QR code with your phone to try it.</p>
        </div>
      ) : (
        <ul className="space-y-3">
          {alerts.map((a) => {
            const status = STATUS[a.status] || { label: a.status, style: 'bg-slate-100 text-slate-700' };
            const placed = a.latitude != null && a.longitude != null;
            return (
              <li key={a.id} className="rounded-2xl border border-slate-200 p-4">
                <div className="flex items-start justify-between gap-2">
                  <p className="font-bold text-slate-900">{a.petName}&apos;s tag was scanned</p>
                  <span className={`badge ${status.style}`}>{status.label}</span>
                </div>
                <div className="mt-2">
                  <DateTimeBadge value={a.scannedAt} />
                </div>
                <p className="mt-2 text-sm text-slate-600">
                  {a.notified ? 'Alert sent to you.' : 'Shown here only. The phone alert could not be delivered.'}
                  {!placed && ' No location was shared.'}
                </p>
                <div className="mt-3 flex flex-wrap gap-2">
                  {placed && (
                    <MapLink lat={a.latitude} lng={a.longitude}>
                      See the place
                    </MapLink>
                  )}
                  {a.status === 'NEW' && (
                    <button type="button" onClick={() => onStatus(a, 'SEEN')} className="btn-outline">
                      Mark as seen
                    </button>
                  )}
                  {/* MODIFY: a new status button copies the one above. onStatus is handleStatus in DashboardPage.js. */}
                  {a.status !== 'RESOLVED' && (
                    <button type="button" onClick={() => onStatus(a, 'RESOLVED')} className="btn-outline">
                      Resolve
                    </button>
                  )}
                </div>
              </li>
            );
          })}
        </ul>
      )}
    </section>
  );
}
