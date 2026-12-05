<<<<<<< HEAD
'use client';

import Link from 'next/link';
import { API_URL } from '@/lib/api';
import { ageLabel, timeAgo } from '@/lib/format';
import PetAvatar from '@/components/PetAvatar';
import LostFoundPetStatus from '@/components/lostfound/LostFoundPetStatus';

export default function PetCard({ pet, onDelete }) {
  const qrSrc = `${API_URL}/api/public/pets/${pet.tagCode}/qr`;
  const subtitle = [pet.species, pet.breed, ageLabel(pet.ageYears)].filter(Boolean).join(' • ');

  return (
    <article className="card p-4">
      <div className="flex flex-col gap-4 sm:flex-row">
        <div className="flex flex-1 gap-4">
          <PetAvatar photoUrl={pet.photoUrl} species={pet.species} name={pet.name} />
          <div className="min-w-0 flex-1">
            <div className="flex flex-wrap items-center gap-2">
              <h3 className="text-lg font-extrabold text-slate-900">{pet.name}</h3>
              {pet.alertsEnabled ? (
                <span className="badge bg-brand-50 text-brand-700">Scan alerts on</span>
              ) : (
                <span className="badge bg-slate-100 text-slate-500">Alerts off</span>
              )}
              <LostFoundPetStatus petId={pet.id} />
            </div>
            <p className="text-sm text-slate-500">{subtitle}</p>

            <dl className="mt-3 grid grid-cols-2 gap-2 text-xs">
              <div className="rounded-lg bg-slate-50 p-2">
                <dt className="text-slate-400">Tag code</dt>
                <dd className="font-bold text-brand-800">{pet.tagCode}</dd>
              </div>
              <div className="rounded-lg bg-slate-50 p-2">
                <dt className="text-slate-400">Owner contact</dt>
                <dd className="truncate font-bold text-slate-700">{pet.ownerPhone}</dd>
              </div>
              <div className="rounded-lg bg-slate-50 p-2">
                <dt className="text-slate-400">Scanned</dt>
                <dd className="font-bold text-slate-700">
                  {pet.scanCount} {pet.scanCount === 1 ? 'time' : 'times'}
                </dd>
              </div>
              <div className="rounded-lg bg-slate-50 p-2">
                <dt className="text-slate-400">Last scan</dt>
                <dd className="truncate font-bold text-slate-700">{timeAgo(pet.lastScanAt)}</dd>
              </div>
            </dl>
          </div>
        </div>

        <div className="flex shrink-0 flex-col items-center gap-1">
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img src={qrSrc} alt={`QR code for ${pet.name}`} className="h-28 w-28 rounded-lg border border-slate-200 p-1" />
          <p className="text-[11px] font-semibold text-slate-600">Scan to test</p>
        </div>
      </div>

      <div className="mt-4 flex flex-wrap gap-2">
        <Link href={`/pet/${pet.tagCode}?preview=1`} target="_blank" className="btn-primary !py-2 text-xs">
          View public page
        </Link>
        <Link href={`/pets/${pet.id}/edit`} className="btn-outline text-xs">
          Edit
        </Link>
        <a href={`${qrSrc}?download=true&size=800`} className="btn-outline text-xs">
          Download QR
        </a>
        <button onClick={() => onDelete(pet)} className="btn-outline ml-auto text-xs !text-red-600 hover:!bg-red-50">
          Delete
        </button>
      </div>
    </article>
  );
}
=======
'use client';

import Link from 'next/link';
import { API_URL } from '@/lib/api';
import { ageLabel, timeAgo } from '@/lib/format';
import PetAvatar from '@/components/PetAvatar';
import LostFoundPetStatus from '@/components/lostfound/LostFoundPetStatus';

export default function PetCard({ pet, onDelete }) {
  const qrSrc = `${API_URL}/api/public/pets/${pet.tagCode}/qr`;
  const subtitle = [pet.species, pet.breed, ageLabel(pet.ageYears)].filter(Boolean).join(' • ');

  return (
    <article className="card p-4">
      <div className="flex flex-col gap-4 sm:flex-row">
        <div className="flex flex-1 gap-4">
          <PetAvatar photoUrl={pet.photoUrl} species={pet.species} name={pet.name} />
          <div className="min-w-0 flex-1">
            <div className="flex flex-wrap items-center gap-2">
              <h3 className="text-lg font-extrabold text-slate-900">{pet.name}</h3>
              {pet.alertsEnabled ? (
                <span className="badge bg-brand-50 text-brand-700">Scan alerts on</span>
              ) : (
                <span className="badge bg-slate-100 text-slate-500">Alerts off</span>
              )}
              <LostFoundPetStatus petId={pet.id} />
            </div>
            <p className="text-sm text-slate-500">{subtitle}</p>

            <dl className="mt-3 grid grid-cols-2 gap-2 text-xs">
              <div className="rounded-lg bg-slate-50 p-2">
                <dt className="text-slate-400">Tag code</dt>
                <dd className="font-bold text-brand-800">{pet.tagCode}</dd>
              </div>
              <div className="rounded-lg bg-slate-50 p-2">
                <dt className="text-slate-400">Owner contact</dt>
                <dd className="truncate font-bold text-slate-700">{pet.ownerPhone}</dd>
              </div>
              <div className="rounded-lg bg-slate-50 p-2">
                <dt className="text-slate-400">Scanned</dt>
                <dd className="font-bold text-slate-700">
                  {pet.scanCount} {pet.scanCount === 1 ? 'time' : 'times'}
                </dd>
              </div>
              <div className="rounded-lg bg-slate-50 p-2">
                <dt className="text-slate-400">Last scan</dt>
                <dd className="truncate font-bold text-slate-700">{timeAgo(pet.lastScanAt)}</dd>
              </div>
            </dl>
          </div>
        </div>

        <div className="flex shrink-0 flex-col items-center gap-1">
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img src={qrSrc} alt={`QR code for ${pet.name}`} className="h-28 w-28 rounded-lg border border-slate-200 p-1" />
          <p className="text-[11px] font-semibold text-slate-600">Scan to test</p>
        </div>
      </div>

      <div className="mt-4 flex flex-wrap gap-2">
        <Link href={`/pet/${pet.tagCode}?preview=1`} target="_blank" className="btn-primary !py-2 text-xs">
          View public page
        </Link>
        <Link href={`/pets/${pet.id}/edit`} className="btn-outline text-xs">
          Edit
        </Link>
        <a href={`${qrSrc}?download=true&size=800`} className="btn-outline text-xs">
          Download QR
        </a>
        <button onClick={() => onDelete(pet)} className="btn-outline ml-auto text-xs !text-red-600 hover:!bg-red-50">
          Delete
        </button>
      </div>
    </article>
  );
}
>>>>>>> origin/main
