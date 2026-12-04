'use client';

import { useState } from 'react';
import { api } from '@/lib/api';

export default function NotificationCard({ user }) {
  const [sending, setSending] = useState(false);
  const [result, setResult] = useState(null);
  const [copied, setCopied] = useState(false);

  async function sendTest() {
    setSending(true);
    setResult(null);
    try {
      setResult(await api('/api/notifications/test', { method: 'POST' }));
    } catch (e) {
      setResult({ sent: false, message: e.message });
    } finally {
      setSending(false);
    }
  }

  async function copyTopic() {
    try {
      await navigator.clipboard.writeText(user.ntfyTopic);
      setCopied(true);
      setTimeout(() => setCopied(false), 1500);
    } catch {
      /* clipboard may be blocked on http - ignore */
    }
  }

  return (
    <section className="card bg-brand-50/60 p-4">
      <div className="flex items-center gap-2">
        <span className="flex h-8 w-8 items-center justify-center rounded-full bg-brand-700 text-white">🔔</span>
        <div>
          <h3 className="text-sm font-extrabold text-brand-900">ntfy instant alerts</h3>
          <p className="text-[11px] text-slate-500">Free push notifications, no account needed</p>
        </div>
      </div>

      <ol className="mt-3 list-decimal space-y-1 pl-5 text-xs text-slate-600">
        <li>
          Install the <b>ntfy</b> app, or open the link below in your browser.
        </li>
        <li>
          Subscribe to your private topic: <b className="break-all text-brand-800">{user.ntfyTopic}</b>
        </li>
        <li>Press &ldquo;Send test alert&rdquo; to confirm it works.</li>
      </ol>

      <div className="mt-3 flex flex-wrap gap-2">
        <a href={user.ntfySubscribeUrl} target="_blank" rel="noreferrer" className="btn-outline text-xs">
          Open my topic
        </a>
        <button onClick={copyTopic} className="btn-outline text-xs">
          {copied ? 'Copied!' : 'Copy topic'}
        </button>
        <button onClick={sendTest} disabled={sending} className="btn-primary !py-2 text-xs">
          {sending ? 'Sending...' : 'Send test alert'}
        </button>
      </div>

      {result && (
        <p className={`mt-2 text-xs font-medium ${result.sent ? 'text-brand-700' : 'text-red-600'}`}>
          {result.message}
        </p>
      )}
    </section>
  );
}
