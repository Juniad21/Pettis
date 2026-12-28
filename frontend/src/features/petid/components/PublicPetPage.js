// What a finder sees after scanning a tag, with no login.
// Feature: Smart Pet ID and scan alerts.
// FLOW: QR scan -> GET /api/public/pets/{tagCode} shows the pet -> POST .../scan saves the scan and alerts the owner.
'use client';

import { Suspense, useEffect, useRef, useState } from 'react';
import Link from 'next/link';
import { useParams, useSearchParams } from 'next/navigation';
import { api } from '@/lib/api';
import { ageLabel } from '@/lib/format';
import { speciesEmoji } from '@/lib/media';
import Logo from '@/components/Logo';
import Spinner from '@/components/ui/Spinner';
import FinderActions from '@/features/lostfound/components/FinderActions';
import LostFoundScanBanner from '@/features/lostfound/components/LostFoundScanBanner';
import LostFoundSightingSheet from '@/features/lostfound/components/LostFoundSightingSheet';
import useFinder from '@/features/lostfound/hooks/useFinder';
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import Emoji from '@/components/ui/Emoji';
import MapView from '@/components/ui/MapView';
import PetBackdrop from '@/components/ui/PetBackdrop';
import PetScene from '@/components/ui/PetScene';
import ThemeSwitch from '@/components/ui/ThemeSwitch';
import SafeImage from '@/components/ui/SafeImage';

/**
 * PUBLIC page, opened when anyone scans the pet's QR code. No login needed.
 * On open it records the scan, which makes the backend alert the owner straight away.
 * With ?preview=1 (the owner's "View public page" button) no scan is recorded.
 * Phones get one column; tablets and computers get two.
 */
function PublicPetContent() {
  const { tagCode } = useParams();
  const preview = useSearchParams().get('preview') === '1';
  const [pet, setPet] = useState(null);
  const [scan, setScan] = useState(null);
  const [error, setError] = useState('');
  const scanned = useRef(false);
  const finder = useFinder({ tagCode, preview });

  useEffect(() => {
    let cancelled = false;
    async function run() {
      try {
        const info = await api(`/api/public/pets/${tagCode}`, { auth: false });
        if (cancelled) return;
        setPet(info);
        if (!preview && !scanned.current) {
          scanned.current = true; // guard against React strict-mode double effects
          const result = await api(`/api/public/pets/${tagCode}/scan`, { method: 'POST', auth: false });
          if (!cancelled) setScan(result);
        }
      } catch (e) {
        if (!cancelled) setError(e.status === 404 ? 'This pet tag was not found.' : e.message);
      }
    }
    run();
    return () => {
      cancelled = true;
    };
  }, [tagCode, preview]);

  // A failed scan record must not hide a pet that did load
  if (error && !pet) {
    return (
      <main className="flex min-h-screen items-center justify-center bg-canvas p-6">
        <div className="card max-w-md p-10 text-center">
          <Emoji name="search" size={56} decorative />
          <h1 className="mt-4 text-2xl font-extrabold text-brand-900">{error}</h1>
          <p className="mt-2 text-base text-slate-600">Please check the QR code and try again.</p>
        </div>
      </main>
    );
  }
  if (!pet) return <Spinner full />;

  const animal = speciesEmoji(pet.species);
  // MODIFY: a new fact is one line, e.g. ['Colour', pet.color]. The field must also be in PublicPetResponse (PetDtos.java).
  const facts = [
    ['Animal', pet.species],
    ['Breed', pet.breed],
    ['Age', ageLabel(pet.ageYears)],
    ['Tag code', pet.tagCode],
  ].filter(([, value]) => value);

  return (
    <div className="min-h-screen">
      <PetScene />
      {preview && (
        <div className="bg-brand-900 px-4 py-2 text-white">
          <div className="mx-auto flex max-w-[1100px] items-center justify-between gap-3 text-sm font-semibold">
            <span>Preview: this is what a finder sees</span>
            <Link
              href="/dashboard"
              className="inline-flex min-h-[44px] items-center rounded-xl bg-white/15 px-4 font-bold hover:bg-white/25"
            >
              Close preview
            </Link>
          </div>
        </div>
      )}

      <main className="mx-auto max-w-[1100px] space-y-5 px-4 py-5 sm:px-6 sm:py-8">
        <div className="flex items-center justify-between gap-3">
          <Logo />
          <div className="flex items-center gap-3">
            <span className="badge bg-brand-100 text-brand-800">Smart Pet ID</span>
            <ThemeSwitch />
          </div>
        </div>

        <LostFoundScanBanner status={finder.status} petName={pet.name} />

        <div className="grid items-start gap-5 md:grid-cols-2 lg:gap-8">
          <div className="space-y-5">
            <section className="relative overflow-hidden rounded-3xl bg-mint-200">
              <SafeImage
                src={pet.photoUrl}
                alt={`Photo of ${pet.name}`}
                fallbackEmoji={animal}
                className="h-72 w-full sm:h-80 lg:h-96"
              />
              <div className="relative p-5 sm:p-6">
                <PetBackdrop pets={[animal, 'paw']} />
                <div className="relative">
                  <h1 className="text-4xl font-extrabold text-brand-900">Hi, I&apos;m {pet.name}!</h1>
                  <p className="mt-2 text-lg text-brand-900 sm:pr-40">
                    You scanned my Smart Pet ID tag. Please help me get home safely.
                  </p>
                </div>
              </div>
            </section>

            <FinderActions petName={pet.name} ownerPhone={pet.ownerPhone} finder={finder} preview={preview} />
          </div>

          <div className="space-y-5">
            <ScanStatus scan={scan} preview={preview} failed={Boolean(error)} />

            <section className="card p-5 sm:p-6">
              <h2 className="section-title flex items-center gap-2">
                <Emoji name={animal} size={24} decorative />
                About {pet.name}
              </h2>
              <dl className="mt-4 grid grid-cols-2 gap-3">
                {facts.map(([label, value]) => (
                  <div key={label} className="rounded-2xl bg-mint-50 p-4">
                    <dt className="text-sm text-slate-600">{label}</dt>
                    <dd className="break-words text-lg font-extrabold text-brand-900">{value}</dd>
                  </div>
                ))}
              </dl>
            </section>

            <section className="card p-5 sm:p-6">
              <h2 className="section-title flex items-center gap-2">
                <Emoji name="home" size={24} decorative />
                My owner
              </h2>
              <div className="mt-4 flex items-center gap-4">
                <span
                  aria-hidden="true"
                  className="flex h-14 w-14 shrink-0 items-center justify-center rounded-full bg-brand-100 text-xl font-extrabold text-brand-800"
                >
                  {pet.ownerName?.[0]?.toUpperCase()}
                </span>
                <div className="min-w-0">
                  <p className="break-words text-xl font-extrabold text-brand-900">{pet.ownerName}</p>
                  <p className="text-base text-slate-700">{pet.ownerPhone}</p>
                </div>
              </div>
            </section>

            {pet.careNotes && (
              <section className="rounded-2xl bg-sun-50 p-5 ring-1 ring-sun-200 sm:p-6">
                <h2 className="flex items-center gap-2 text-xl font-extrabold text-sun-700">
                  <Emoji name="stethoscope" size={24} decorative />
                  Health and care notes
                </h2>
                <p className="mt-2 whitespace-pre-line text-base text-slate-800">{pet.careNotes}</p>
              </section>
            )}

            {finder.coords && <MapView lat={finder.coords.lat} lng={finder.coords.lng} label="The place you are sharing" className="h-56" />}
          </div>
        </div>

        <p className="pt-4 text-center text-sm text-slate-600">Powered by Pettis, CSE471 Group 4</p>
      </main>

      {finder.sheet && (
        <LostFoundSightingSheet
          petName={pet.name}
          initialCoords={finder.sheet.coords || finder.coords}
          notice={finder.sheet.notice}
          onSend={finder.send}
          onClose={finder.closeSheet}
        />
      )}
    </div>
  );
}

/** Tells the finder whether the owner already knows about this scan. */
function ScanStatus({ scan, preview, failed }) {
  let title = 'The owner has been alerted';
  let text = 'Alert sent';
  if (preview) text = 'Owners get an alert with the time of the scan. It is not sent in a preview.';
  else if (failed) {
    title = 'We could not alert the owner';
    text = 'Please call or text the owner with the buttons on this page.';
  } else if (!scan) {
    title = 'Telling the owner';
    text = 'One moment';
  } else if (!scan.alertsEnabled || !scan.ownerNotified) {
    title = 'Scan saved';
    text = 'The owner sees it on their dashboard';
  }
  return (
    <section aria-live="polite" className="flex items-center gap-4 rounded-2xl bg-brand-700 p-5 text-white shadow-card">
      <span className="flex h-12 w-12 shrink-0 items-center justify-center rounded-2xl bg-white">
        <Emoji name="bell" size={26} decorative />
      </span>
      <div>
        <p className="text-lg font-extrabold">{title}</p>
        <p className="text-sm">
          {text}
          {scan && !preview && (
            <>
              , <DateTimeBadge value={scan.scannedAt} variant="text" />
            </>
          )}
        </p>
      </div>
    </section>
  );
}

export default function PublicPetPage() {
  return (
    <Suspense fallback={<Spinner full />}>
      <PublicPetContent />
    </Suspense>
  );
}
