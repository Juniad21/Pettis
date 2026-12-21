// Ask for help.
// Feature: Emergency SOS.
'use client';

import { useState } from 'react';
import Link from 'next/link';
import { useAuth } from '@/lib/AuthContext';
import { ASSISTANCE_META } from '@/features/sos/utils/sosFormat';
import SosForm from '@/features/sos/components/SosForm';
import FirstAidTip from '@/features/sos/components/FirstAidTip';
import { StatusBadge, UrgencyBadge } from '@/features/sos/components/SosBadges';
import Emoji from '@/components/ui/Emoji';
import WithTips from '@/components/ui/WithTips';

/** Shown right after the SOS is saved: what was recorded, the first-aid tip and the two quick actions. */
function Confirmation({ sos }) {
  const { user } = useAuth();
  const type = ASSISTANCE_META[sos.assistanceType] || ASSISTANCE_META.OTHER;

  return (
    <WithTips topic="sos" className="space-y-4">
      <div className="card overflow-hidden">
        <div className="bg-danger-600 px-5 py-4 text-white">
          <p className="text-xs font-bold uppercase tracking-wide text-danger-100">SOS recorded</p>
          <h1 className="mt-1 text-2xl font-extrabold">
            <Emoji name={type.icon} decorative /> {type.label} for {sos.petName}
          </h1>
        </div>
        <div className="space-y-2 p-5" role="status">
          <div className="flex flex-wrap items-center gap-1.5">
            <UrgencyBadge urgency={sos.urgency} />
            <StatusBadge status={sos.status} />
          </div>
          <p className="text-sm text-slate-600">
            <span aria-hidden><Emoji name="pin" decorative /></span> {sos.incidentAddress}
            {sos.landmark ? ` (${sos.landmark})` : ''}
          </p>
          {sos.urgency === 'CRITICAL' && (
            <p className="text-sm text-slate-600">
              Because it is critical, Pettis also sends a push alert to your own ntfy topic as a record of this SOS
              {user?.ntfySubscribeUrl ? (
                <>
                  {' '}
                  (
                  <a href={user.ntfySubscribeUrl} target="_blank" rel="noreferrer" className="font-semibold underline">
                    open topic
                  </a>
                  )
                </>
              ) : null}
              .
            </p>
          )}
        </div>
      </div>

      <FirstAidTip tip={sos.firstAidTip} type={sos.assistanceType} />

      <div className="grid gap-3 sm:grid-cols-2">
        <Link
          href="/nearby"
          className="card flex items-center gap-3 p-4 transition hover:-translate-y-0.5 hover:shadow-md focus:outline-none focus-visible:ring-2 focus-visible:ring-brand-500/40"
        >
          <span aria-hidden className="flex h-11 w-11 items-center justify-center rounded-xl bg-mint-100 text-xl">
            <Emoji name="hospital" decorative />
          </span>
          <span>
            <span className="block font-bold text-slate-900">Find nearby vets</span>
            <span className="block text-sm text-slate-600">Open the Nearby Services map</span>
          </span>
        </Link>
        <a
          href="tel:"
          className="card flex items-center gap-3 p-4 transition hover:-translate-y-0.5 hover:shadow-md focus:outline-none focus-visible:ring-2 focus-visible:ring-danger-500/40"
        >
          <span aria-hidden className="flex h-11 w-11 items-center justify-center rounded-xl bg-danger-50 text-xl">
            <Emoji name="phone" decorative />
          </span>
          <span>
            <span className="block font-bold text-slate-900">Call</span>
            <span className="block text-sm text-slate-600">Open your phone&apos;s dialer to call your vet</span>
          </span>
        </a>
      </div>
      <p className="rounded-lg bg-slate-50 px-3 py-2 text-sm text-slate-600">
        <strong>Important:</strong> this app does not replace calling a vet. Pettis keeps a record of your SOS but does
        not contact anyone for you.
      </p>

      <div className="flex flex-wrap gap-2">
        <Link href={`/sos/${sos.id}`} className="btn-primary">
          View request
        </Link>
        <Link href="/sos" className="btn-outline">
          Back to SOS list
        </Link>
      </div>
    </WithTips>
  );
}

export default function NewSosPage() {
  const [saved, setSaved] = useState(null);

  if (saved) return <Confirmation sos={saved} />;

  return (
    <div className="space-y-4">
      <Link href="/sos" className="back-link">
        ← Back to SOS requests
      </Link>
      <SosForm
        onSaved={(s) => {
          setSaved(s);
          window.scrollTo({ top: 0 });
        }}
      />
    </div>
  );
}
