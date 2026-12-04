'use client';

import { formatDateTime } from '@/lib/format';

const STATUS_STYLE = {
  NEW: 'bg-brand-700 text-white',
  SEEN: 'bg-sun-200 text-sun-600',
  RESOLVED: 'bg-slate-100 text-slate-500',
};

export default function ScanAlertsPanel({ alerts, onStatus }) {
  return (
    <section className="card p-4">
      <h2 className="text-base font-extrabold text-slate-900">Recent Scan Alerts</h2>
      <p className="mb-3 text-xs text-slate-500">Logged the moment a QR tag is scanned.</p>

      {alerts.length === 0 ? (
        <div className="rounded-xl bg-slate-50 p-6 text-center text-sm text-slate-500">
          No scans yet. Open a pet&apos;s public page from your phone to see an alert appear here.
        </div>
      ) : (
        <ul className="space-y-2">
          {alerts.map((a) => (
            <li key={a.id} className="rounded-xl border border-slate-100 p-3">
              <div className="flex items-start justify-between gap-2">
                <div>
                  <p className="text-sm font-bold text-slate-800">{a.petName}&apos;s tag was scanned</p>
                  <p className="text-xs text-slate-500">{formatDateTime(a.scannedAt)}</p>
                  <p className="mt-0.5 text-[11px] text-slate-400">
                    {a.notified ? '🔔 Owner notified via ntfy' : 'Notification not delivered'}
                  </p>
                </div>
                <span className={`badge ${STATUS_STYLE[a.status]}`}>{a.status}</span>
              </div>

              <div className="mt-2 flex flex-wrap items-center gap-2 text-xs">
                {a.latitude != null && a.longitude != null ? (
                  <a
                    href={`https://www.google.com/maps?q=${a.latitude},${a.longitude}`}
                    target="_blank"
                    rel="noreferrer"
                    className="font-semibold text-brand-700 underline"
                  >
                    📍 View shared location
                  </a>
                ) : (
                  <span className="text-slate-400">Location not shared</span>
                )}
                <span className="ml-auto flex gap-1">
                  {a.status === 'NEW' && (
                    <button onClick={() => onStatus(a, 'SEEN')} className="btn-outline !px-2 !py-1 text-[11px]">
                      Mark seen
                    </button>
                  )}
                  {a.status !== 'RESOLVED' && (
                    <button onClick={() => onStatus(a, 'RESOLVED')} className="btn-outline !px-2 !py-1 text-[11px]">
                      Resolve
                    </button>
                  )}
                </span>
              </div>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
