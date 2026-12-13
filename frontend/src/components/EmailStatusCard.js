'use client';

import { useState } from 'react';
import { api } from '@/lib/api';
import { providerName } from '@/lib/vaccineFormat';

/** "Stay one step ahead" card: shows whether the external email API is ready (Figma 1.1). */
export default function EmailStatusCard({ status, onRan }) {
  const [running, setRunning] = useState(false);
  const [result, setResult] = useState(null);

  async function runNow() {
    setRunning(true);
    setResult(null);
    try {
      const res = await api('/api/vaccinations/reminders/run', { method: 'POST' });
      setResult({
        // res.message also carries the reason when a reminder could not be sent ("Last error: ...")
        ok: res.sent === res.checked,
        message:
          res.message ||
          (res.checked === 0 ? 'No reminders are due right now.' : `${res.sent} of ${res.checked} due reminder(s) emailed.`),
      });
      onRan?.();
    } catch (e) {
      setResult({ ok: false, message: e.message });
    } finally {
      setRunning(false);
    }
  }

  return (
    <section className="card p-5">
      <h2 className="text-lg font-extrabold text-slate-900">Stay one step ahead</h2>
      <p className="text-xs text-slate-500">We email you before each vaccine is due.</p>

      {!status ? (
        <p className="mt-3 text-xs text-slate-400">Checking email service...</p>
      ) : status.configured ? (
        <div className="mt-3 flex items-center gap-3 rounded-xl border border-brand-100 bg-brand-50 p-3">
          <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-brand-700 text-white">✉️</span>
          <div className="min-w-0">
            <p className="text-sm font-bold text-brand-900">{providerName(status.provider)} Email API Active</p>
            <p className="truncate text-[11px] text-brand-700">
              Automated notification ready{status.senderEmail ? ` • from ${status.senderEmail}` : ''}
            </p>
          </div>
        </div>
      ) : (
        <div className="mt-3 flex items-start gap-3 rounded-xl border border-sun-200 bg-sun-50 p-3">
          <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-sun-200 text-sun-600">⚠️</span>
          <div>
            <p className="text-sm font-bold text-sun-600">Email API not configured</p>
            <p className="text-[11px] text-slate-600">
              Set <code className="font-semibold">EMAIL_API_KEY</code> and{' '}
              <code className="font-semibold">EMAIL_SENDER_EMAIL</code> in <code>backend/.env</code>, then restart the
              backend. Records are still saved.
            </p>
          </div>
        </div>
      )}

      {status?.configured && (
        <div className="mt-3">
          <button onClick={runNow} disabled={running} className="btn-outline w-full text-xs">
            {running ? 'Checking...' : 'Run reminder check now'}
          </button>
          {result && (
            <p className={`mt-2 text-xs font-medium ${result.ok ? 'text-brand-700' : 'text-red-600'}`}>
              {result.message}
            </p>
          )}
        </div>
      )}
    </section>
  );
}
