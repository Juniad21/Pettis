// Shows if reminder emails are working.
// Feature: Vaccinations and reminders.
'use client';

import { useState } from 'react';
import { api } from '@/lib/api';
import { providerName } from '@/features/vaccinations/utils/vaccineFormat';
import Emoji from '@/components/ui/Emoji';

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
      <h2 className="text-lg font-extrabold text-brand-900">Stay one step ahead</h2>
      <p className="text-sm text-slate-600">We email you before each vaccine is due.</p>

      {!status ? (
        <p className="mt-3 text-sm text-slate-600">Checking email service...</p>
      ) : status.configured ? (
        <div className="mt-3 flex items-center gap-3 rounded-xl border border-brand-100 bg-mint-100 p-3">
          <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-brand-700 text-white"><Emoji name="mail" decorative /></span>
          <div className="min-w-0">
            <p className="text-sm font-bold text-brand-900">Reminder emails are on</p>
            <p className="truncate text-sm text-brand-700">
              Sent with {providerName(status.provider)}{status.senderEmail ? ` from ${status.senderEmail}` : ''}
            </p>
          </div>
        </div>
      ) : (
        <div className="mt-3 flex items-start gap-3 rounded-xl border border-sun-200 bg-sun-50 p-3">
          <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-sun-200 text-sun-600"><Emoji name="warning" decorative /></span>
          <div>
            <p className="text-sm font-bold text-sun-700">Emails are off for now</p>
            <p className="text-sm text-slate-600">
              Your records are saved and you still get reminders here on the site. To send emails, the site owner has to set{' '}
              <code className="font-semibold">MAIL_HOST</code>, <code className="font-semibold">MAIL_USERNAME</code> and{' '}
              <code className="font-semibold">MAIL_PASSWORD</code> on the server.
            </p>
          </div>
        </div>
      )}

      {status?.configured && (
        <div className="mt-3">
          <button onClick={runNow} disabled={running} className="btn-outline w-full">
            {running ? 'Checking...' : 'Run reminder check now'}
          </button>
          {result && (
            <p className={`mt-2 text-sm font-medium ${result.ok ? 'text-brand-700' : 'text-danger-700'}`}>
              {result.message}
            </p>
          )}
        </div>
      )}
    </section>
  );
}
