// One pet with its QR code and actions.
// Feature: Smart Pet ID and scan alerts.
// FLOW: DashboardPage.js gives the pet. The QR holds pet.publicUrl, so scanning it opens PublicPetPage.js.
'use client';

import { useState } from 'react';
import { ageLabel } from '@/lib/format';
import { downloadTagPng } from '@/lib/qrCode';
import { toast } from '@/lib/toast';
import PetAvatar from '@/components/ui/PetAvatar';
import LostFoundPetStatus from '@/features/lostfound/components/LostFoundPetStatus';
import Button from '@/components/ui/Button';
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import Emoji from '@/components/ui/Emoji';
import QrCode from '@/components/ui/QrCode';

/** One pet with its QR code, its last scan and the buttons to see, edit, print or delete the Smart Pet ID. */
export default function PetCard({ pet, onDelete }) {
  const [saving, setSaving] = useState(false);
  const link = pet.publicUrl; // the server knows which address a phone can open
  const subtitle = [pet.species, pet.breed, ageLabel(pet.ageYears)].filter(Boolean).join(', ');

  // MODIFY: the function of a new button goes here, for example:
  //   async function copyLink() {
  //     await navigator.clipboard.writeText(link);
  //     toast.success('Link copied');
  //   }

  // "Download QR": draws the PNG in the browser (lib/qrCode.js), no backend call
  async function download() {
    setSaving(true);
    try {
      await downloadTagPng({ url: link, name: pet.name, tagCode: pet.tagCode });
      toast.success('QR tag saved. Print it for the collar');
    } catch (e) {
      toast.error(e.message);
    } finally {
      setSaving(false);
    }
  }

  return (
    <article className="card p-5">
      <div className="flex flex-col gap-5 sm:flex-row">
        <div className="flex min-w-0 flex-1 gap-4">
          <PetAvatar photoUrl={pet.photoUrl} species={pet.species} name={pet.name} size="h-24 w-24" />
          <div className="min-w-0 flex-1">
            <h3 className="break-words text-2xl font-extrabold text-brand-900">{pet.name}</h3>
            <p className="text-base text-slate-600">{subtitle}</p>
            <div className="mt-2 flex flex-wrap items-center gap-2">
              <span className={`badge ${pet.alertsEnabled ? 'bg-mint-100 text-brand-800' : 'bg-slate-100 text-slate-700'}`}>
                <Emoji name={pet.alertsEnabled ? 'bell' : 'bell-off'} size={14} decorative />
                {pet.alertsEnabled ? 'Scan alerts on' : 'Scan alerts off'}
              </span>
              <LostFoundPetStatus petId={pet.id} />
            </div>
          </div>
        </div>
        <div className="flex shrink-0 flex-col items-center gap-1">
          <QrCode value={link} label={`QR code for ${pet.name}`} className="h-44 w-44 rounded-2xl ring-1 ring-slate-200" />
          <p className="text-sm font-semibold text-slate-700">Scan me to test</p>
        </div>
      </div>

      <dl className="mt-4 grid gap-2 sm:grid-cols-2 xl:grid-cols-4 2xl:grid-cols-2">
        <Fact label="Tag code">{pet.tagCode}</Fact>
        {/* MODIFY: show a new field:  <Fact label="Colour">{pet.color}</Fact> */}
        <Fact label="Owner phone">{pet.ownerPhone}</Fact>
        <Fact label="Scanned">
          {pet.scanCount} {pet.scanCount === 1 ? 'time' : 'times'}
        </Fact>
        <Fact label="Last scan">
          <DateTimeBadge value={pet.lastScanAt} variant="text" fallback="Never" />
        </Fact>
      </dl>

      <div className="mt-4 grid gap-2 sm:flex sm:flex-wrap">
        <Button href={`/pet/${pet.tagCode}?preview=1`} target="_blank" size="md" icon="eyes">
          View public page
        </Button>
        <Button onClick={download} loading={saving} size="md" variant="accent" icon="download">
          Download QR
        </Button>
        <Button href={`/pets/${pet.id}/edit`} size="md" variant="secondary" icon="pencil">
          Edit
        </Button>
        {/* MODIFY: new button. onClick runs a function, href opens a page:
            <Button onClick={copyLink} size="md" variant="secondary" icon="link">Copy link</Button> */}
        <Button onClick={() => onDelete(pet)} size="md" variant="secondary" icon="trash" className="!text-danger-700 sm:ml-auto">
          Delete
        </Button>
      </div>
    </article>
  );
}

function Fact({ label, children }) {
  return (
    <div className="rounded-xl bg-mint-50 px-3 py-2">
      <dt className="text-xs text-slate-600">{label}</dt>
      <dd className="break-words text-sm font-bold text-brand-900">{children}</dd>
    </div>
  );
}
