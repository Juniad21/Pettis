// Explains how to get alerts on a phone.
// Feature: Notifications.
'use client';

import { useState } from 'react';
import { api } from '@/lib/api';
import Button from '@/components/ui/Button';
import Emoji from '@/components/ui/Emoji';

/** How to get free alerts on a phone with the ntfy app, with the owner's private topic and a test button. */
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
      /* the clipboard can be blocked on http: the topic is on screen to copy by hand */
    }
  }

  return (
    <section className="card bg-mint-50 p-5">
      <h2 className="section-title flex items-center gap-2">
        <Emoji name="mobile-alert" size={24} decorative />
        Alerts on your phone
      </h2>
      <p className="text-sm text-slate-600">Free with the ntfy app. You do not need an account.</p>

      <ol className="mt-3 list-decimal space-y-2 pl-5 text-sm text-slate-700">
        <li>
          Install the <b>ntfy</b> app, or open the link below in your browser.
        </li>
        <li>
          Subscribe to your private topic: <b className="break-all text-brand-800">{user.ntfyTopic}</b>
        </li>
        <li>Press &ldquo;Send a test alert&rdquo; to check that it works.</li>
      </ol>

      <div className="mt-4 flex flex-wrap gap-2">
        <Button onClick={sendTest} loading={sending} size="sm" icon="bell">
          Send a test alert
        </Button>
        <Button href={user.ntfySubscribeUrl} target="_blank" rel="noreferrer" size="sm" variant="secondary">
          Open my topic
        </Button>
        <Button onClick={copyTopic} size="sm" variant="secondary">
          {copied ? 'Copied' : 'Copy topic'}
        </Button>
      </div>

      <p aria-live="polite" className={`mt-3 text-sm font-semibold ${result?.sent ? 'text-brand-700' : 'text-danger-700'}`}>
        {result?.message}
      </p>
    </section>
  );
}
