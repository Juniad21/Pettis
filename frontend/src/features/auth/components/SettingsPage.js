// Account settings, including email notifications.
// Feature: Accounts and login.
'use client';

import { useState } from 'react';
import { useAuth } from '@/lib/AuthContext';
import { useMessenger } from '@/features/messaging/hooks/MessengerContext';
import NotificationCard from '@/features/notifications/components/NotificationCard';
import Emoji from '@/components/ui/Emoji';
import PageHeader from '@/components/ui/PageHeader';

const ROLES = { OWNER: 'Pet owner', VET: 'Vet', PROVIDER: 'Service provider', VOLUNTEER: 'Volunteer' };

/** Account settings: choose how Pettis tells you about news. */
export default function SettingsPage() {
  const { user, saveSettings } = useAuth();
  const { muted, toggleMute, permission, requestPermission } = useMessenger();
  const [emails, setEmails] = useState(user.emailNotifications !== false);
  const [error, setError] = useState('');

  async function changeEmails(next) {
    setEmails(next); // move the switch straight away, put it back if saving fails
    setError('');
    try {
      await saveSettings({ emailNotifications: next });
    } catch (e) {
      setEmails(!next);
      setError(e.message);
    }
  }

  return (
    <div className="space-y-6">
      <PageHeader icon="gear" title="Settings" subtitle="Choose how Pettis tells you about news." pets={['cat', 'dog']} />

      {error && <p role="alert" className="rounded-xl bg-danger-50 px-4 py-3 font-medium text-danger-700">{error}</p>}

      <div className="grid items-start gap-6 lg:grid-cols-2">
        <div className="space-y-6">
          <section className="card divide-y divide-slate-100 p-5">
            <h2 className="section-title pb-3">Notifications</h2>
            <Switch
              icon="mail"
              title="Email me"
              text="Scans, SOS, bookings, orders, messages and reminders, sent to your account email."
              on={emails}
              onChange={changeEmails}
            />
            <Switch
              icon="sound-on"
              title="Play a sound"
              text="A short sound in this browser when something new arrives."
              on={!muted}
              onChange={toggleMute}
            />
            {permission === 'default' && (
              <div className="flex flex-wrap items-center justify-between gap-3 py-4">
                <p className="text-slate-700">Show a pop-up on this computer, even when Pettis is in the background.</p>
                <button type="button" className="btn-outline" onClick={requestPermission}>
                  Turn on pop-ups
                </button>
              </div>
            )}
          </section>

          <section className="card p-5">
            <h2 className="section-title">Your account</h2>
            <dl className="mt-3 space-y-3">
              {[
                ['Name', user.fullName],
                ['Email', user.email],
                ['Account type', ROLES[user.role] || user.role],
              ].map(([label, value]) => (
                <div key={label}>
                  <dt className="text-sm text-slate-600">{label}</dt>
                  <dd className="break-words text-base font-bold text-slate-900">{value}</dd>
                </div>
              ))}
            </dl>
          </section>
        </div>

        {user.ntfyTopic && <NotificationCard user={user} />}
      </div>
    </div>
  );
}

function Switch({ icon, title, text, on, onChange }) {
  return (
    <label className="flex cursor-pointer items-center gap-4 py-4">
      <Emoji name={icon} size={28} decorative />
      <span className="min-w-0 flex-1">
        <span className="block font-bold text-slate-900">{title}</span>
        <span className="block text-sm text-slate-600">{text}</span>
      </span>
      <input
        type="checkbox"
        role="switch"
        aria-checked={on}
        checked={on}
        onChange={(e) => onChange(e.target.checked)}
        className="h-6 w-6 shrink-0 accent-brand-700"
      />
    </label>
  );
}
