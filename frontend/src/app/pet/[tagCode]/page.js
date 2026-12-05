<<<<<<< HEAD
'use client';

import { Suspense, useEffect, useRef, useState } from 'react';
import Link from 'next/link';
import { useParams, useSearchParams } from 'next/navigation';
import { api } from '@/lib/api';
import { ageLabel, formatDateTime } from '@/lib/format';
import PetAvatar from '@/components/PetAvatar';
import Spinner from '@/components/Spinner';
import LostFoundScanBanner from '@/components/lostfound/LostFoundScanBanner';

/**
 * PUBLIC page - opened when anyone scans the pet's QR code. No login needed.
 * On open it records the scan, which makes the backend send an instant ntfy alert to the owner.
 * With ?preview=1 (used by the owner's "View public page" button) no scan is recorded.
 */
function PublicPetContent() {
  const { tagCode } = useParams();
  const preview = useSearchParams().get('preview') === '1';

  const [pet, setPet] = useState(null);
  const [scan, setScan] = useState(null);
  const [error, setError] = useState('');
  const [locStatus, setLocStatus] = useState('idle'); // idle | asking | shared | denied | failed
  const scanned = useRef(false);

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

  function shareLocation() {
    if (!navigator.geolocation) {
      setLocStatus('failed');
      return;
    }
    setLocStatus('asking');
    navigator.geolocation.getCurrentPosition(
      async (pos) => {
        try {
          if (!preview) {
            await api(`/api/public/pets/${tagCode}/location`, {
              method: 'POST',
              auth: false,
              body: { latitude: pos.coords.latitude, longitude: pos.coords.longitude },
            });
          }
          setLocStatus('shared');
        } catch {
          setLocStatus('failed');
        }
      },
      () => setLocStatus('denied'),
      { enableHighAccuracy: true, timeout: 10000 }
    );
  }

  if (error) {
    return (
      <main className="flex min-h-screen items-center justify-center p-6">
        <div className="card max-w-sm p-8 text-center">
          <p className="text-4xl">🔍</p>
          <h1 className="mt-2 text-lg font-extrabold">{error}</h1>
          <p className="mt-1 text-sm text-slate-500">Please check the QR code and try again.</p>
        </div>
      </main>
    );
  }
  if (!pet) return <Spinner full />;

  const subtitle = [pet.species, pet.breed, ageLabel(pet.ageYears)].filter(Boolean).join(' • ');

  let alertTitle = 'My owner has been alerted';
  let alertBody = scan ? `Notification sent • ${formatDateTime(scan.scannedAt)}` : 'Sending alert...';
  if (preview) {
    alertBody = 'Owners get a push alert with the scan time (not sent in preview).';
  } else if (scan && !scan.alertsEnabled) {
    alertTitle = 'Scan recorded';
    alertBody = `The owner can see this scan • ${formatDateTime(scan.scannedAt)}`;
  } else if (scan && !scan.ownerNotified) {
    alertTitle = 'Scan recorded';
    alertBody = `Owner will see it on their dashboard • ${formatDateTime(scan.scannedAt)}`;
  }

  const firstName = pet.ownerName.split(' ')[0];

  return (
    <div className="min-h-screen bg-canvas">
      {preview && (
        <div className="flex items-center justify-between bg-brand-900 px-4 py-2 text-xs font-semibold text-white">
          <span>Preview: what a finder sees</span>
          <Link href="/dashboard" className="rounded-md bg-white/10 px-2 py-1 hover:bg-white/20">
            Close ✕
          </Link>
        </div>
      )}

      <main className="mx-auto max-w-md space-y-3 p-4">
        <div className="flex items-center justify-between">
          <span className="text-sm font-extrabold text-brand-900">🐾 Pettis</span>
          <span className="badge bg-brand-100 text-brand-800">Smart Pet ID</span>
        </div>

        <LostFoundScanBanner tagCode={pet.tagCode} petName={pet.name} ownerPhone={pet.ownerPhone} preview={preview} />

        <section className="rounded-3xl bg-brand-100/70 p-6 text-center">
          <div className="flex justify-center">
            <PetAvatar photoUrl={pet.photoUrl} species={pet.species} name={pet.name} size="h-32 w-32" />
          </div>
          <h1 className="mt-3 text-3xl font-extrabold text-brand-900">Hi, I&apos;m {pet.name}!</h1>
          <p className="text-sm text-slate-600">{subtitle}</p>
          <span className="mt-3 inline-block rounded-md bg-white px-3 py-1 text-xs font-bold text-slate-600">
            ID: {pet.tagCode}
          </span>
          <p className="mt-3 text-xs text-slate-500">
            You scanned {pet.name}&apos;s Smart Pet ID tag. Please help me get home safely.
          </p>
        </section>

        <section className="rounded-2xl bg-brand-700 p-4 text-white">
          <div className="flex items-center gap-3">
            <span className="flex h-9 w-9 items-center justify-center rounded-full bg-white/15">🔔</span>
            <div>
              <p className="text-sm font-bold">{alertTitle}</p>
              <p className="text-xs text-brand-100">{alertBody}</p>
            </div>
          </div>
        </section>

        <section className="card p-4">
          <p className="text-[10px] font-bold uppercase tracking-wide text-slate-400">My owner</p>
          <div className="mt-1 flex items-center justify-between">
            <div>
              <p className="text-lg font-extrabold text-slate-900">{pet.ownerName}</p>
              <p className="text-sm text-slate-500">{pet.ownerPhone}</p>
            </div>
            <span className="flex h-9 w-9 items-center justify-center rounded-full bg-brand-100 font-bold text-brand-800">
              {pet.ownerName[0]?.toUpperCase()}
            </span>
          </div>

          <a
            href={`tel:${pet.ownerPhone.replace(/[^+\d]/g, '')}`}
            className="btn-primary mt-4 w-full"
          >
            📞 Call {firstName}
          </a>
          <button onClick={shareLocation} disabled={locStatus === 'asking' || locStatus === 'shared'} className="btn-outline mt-2 w-full !border-brand-600 !text-brand-700">
            {locStatus === 'asking' && 'Getting your location...'}
            {locStatus === 'shared' && '✅ Location shared with owner'}
            {(locStatus === 'idle' || locStatus === 'denied' || locStatus === 'failed') && '📍 Share my location'}
          </button>
          {locStatus === 'denied' && (
            <p className="mt-2 text-xs text-red-600">Location permission was denied. Please call the owner instead.</p>
          )}
          {locStatus === 'failed' && (
            <p className="mt-2 text-xs text-red-600">Could not share your location. Please call the owner instead.</p>
          )}
        </section>

        {pet.careNotes && (
          <section className="rounded-2xl bg-sun-50 p-4 ring-1 ring-sun-200">
            <p className="text-sm font-bold text-sun-600">🧡 Good to know</p>
            <p className="mt-1 text-sm text-slate-700">{pet.careNotes}</p>
          </section>
        )}

        <p className="pt-2 text-center text-[11px] text-slate-400">Powered by Pettis • CSE471 Group 4</p>
      </main>
    </div>
  );
}

export default function PublicPetPage() {
  return (
    <Suspense fallback={<Spinner full />}>
      <PublicPetContent />
    </Suspense>
  );
}
=======
'use client';

import { Suspense, useEffect, useRef, useState } from 'react';
import Link from 'next/link';
import { useParams, useSearchParams } from 'next/navigation';
import { api } from '@/lib/api';
import { ageLabel, formatDateTime } from '@/lib/format';
import PetAvatar from '@/components/PetAvatar';
import Spinner from '@/components/Spinner';
import LostFoundScanBanner from '@/components/lostfound/LostFoundScanBanner';

/**
 * PUBLIC page - opened when anyone scans the pet's QR code. No login needed.
 * On open it records the scan, which makes the backend send an instant ntfy alert to the owner.
 * With ?preview=1 (used by the owner's "View public page" button) no scan is recorded.
 */
function PublicPetContent() {
  const { tagCode } = useParams();
  const preview = useSearchParams().get('preview') === '1';

  const [pet, setPet] = useState(null);
  const [scan, setScan] = useState(null);
  const [error, setError] = useState('');
  const [locStatus, setLocStatus] = useState('idle'); // idle | asking | shared | denied | failed
  const scanned = useRef(false);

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

  function shareLocation() {
    if (!navigator.geolocation) {
      setLocStatus('failed');
      return;
    }
    setLocStatus('asking');
    navigator.geolocation.getCurrentPosition(
      async (pos) => {
        try {
          if (!preview) {
            await api(`/api/public/pets/${tagCode}/location`, {
              method: 'POST',
              auth: false,
              body: { latitude: pos.coords.latitude, longitude: pos.coords.longitude },
            });
          }
          setLocStatus('shared');
        } catch {
          setLocStatus('failed');
        }
      },
      () => setLocStatus('denied'),
      { enableHighAccuracy: true, timeout: 10000 }
    );
  }

  if (error) {
    return (
      <main className="flex min-h-screen items-center justify-center p-6">
        <div className="card max-w-sm p-8 text-center">
          <p className="text-4xl">🔍</p>
          <h1 className="mt-2 text-lg font-extrabold">{error}</h1>
          <p className="mt-1 text-sm text-slate-500">Please check the QR code and try again.</p>
        </div>
      </main>
    );
  }
  if (!pet) return <Spinner full />;

  const subtitle = [pet.species, pet.breed, ageLabel(pet.ageYears)].filter(Boolean).join(' • ');

  let alertTitle = 'My owner has been alerted';
  let alertBody = scan ? `Notification sent • ${formatDateTime(scan.scannedAt)}` : 'Sending alert...';
  if (preview) {
    alertBody = 'Owners get a push alert with the scan time (not sent in preview).';
  } else if (scan && !scan.alertsEnabled) {
    alertTitle = 'Scan recorded';
    alertBody = `The owner can see this scan • ${formatDateTime(scan.scannedAt)}`;
  } else if (scan && !scan.ownerNotified) {
    alertTitle = 'Scan recorded';
    alertBody = `Owner will see it on their dashboard • ${formatDateTime(scan.scannedAt)}`;
  }

  const firstName = pet.ownerName.split(' ')[0];

  return (
    <div className="min-h-screen bg-canvas">
      {preview && (
        <div className="flex items-center justify-between bg-brand-900 px-4 py-2 text-xs font-semibold text-white">
          <span>Preview: what a finder sees</span>
          <Link href="/dashboard" className="rounded-md bg-white/10 px-2 py-1 hover:bg-white/20">
            Close ✕
          </Link>
        </div>
      )}

      <main className="mx-auto max-w-md space-y-3 p-4">
        <div className="flex items-center justify-between">
          <span className="text-sm font-extrabold text-brand-900">🐾 Pettis</span>
          <span className="badge bg-brand-100 text-brand-800">Smart Pet ID</span>
        </div>

        <LostFoundScanBanner tagCode={pet.tagCode} petName={pet.name} ownerPhone={pet.ownerPhone} preview={preview} />

        <section className="rounded-3xl bg-brand-100/70 p-6 text-center">
          <div className="flex justify-center">
            <PetAvatar photoUrl={pet.photoUrl} species={pet.species} name={pet.name} size="h-32 w-32" />
          </div>
          <h1 className="mt-3 text-3xl font-extrabold text-brand-900">Hi, I&apos;m {pet.name}!</h1>
          <p className="text-sm text-slate-600">{subtitle}</p>
          <span className="mt-3 inline-block rounded-md bg-white px-3 py-1 text-xs font-bold text-slate-600">
            ID: {pet.tagCode}
          </span>
          <p className="mt-3 text-xs text-slate-500">
            You scanned {pet.name}&apos;s Smart Pet ID tag. Please help me get home safely.
          </p>
        </section>

        <section className="rounded-2xl bg-brand-700 p-4 text-white">
          <div className="flex items-center gap-3">
            <span className="flex h-9 w-9 items-center justify-center rounded-full bg-white/15">🔔</span>
            <div>
              <p className="text-sm font-bold">{alertTitle}</p>
              <p className="text-xs text-brand-100">{alertBody}</p>
            </div>
          </div>
        </section>

        <section className="card p-4">
          <p className="text-[10px] font-bold uppercase tracking-wide text-slate-400">My owner</p>
          <div className="mt-1 flex items-center justify-between">
            <div>
              <p className="text-lg font-extrabold text-slate-900">{pet.ownerName}</p>
              <p className="text-sm text-slate-500">{pet.ownerPhone}</p>
            </div>
            <span className="flex h-9 w-9 items-center justify-center rounded-full bg-brand-100 font-bold text-brand-800">
              {pet.ownerName[0]?.toUpperCase()}
            </span>
          </div>

          <a
            href={`tel:${pet.ownerPhone.replace(/[^+\d]/g, '')}`}
            className="btn-primary mt-4 w-full"
          >
            📞 Call {firstName}
          </a>
          <button onClick={shareLocation} disabled={locStatus === 'asking' || locStatus === 'shared'} className="btn-outline mt-2 w-full !border-brand-600 !text-brand-700">
            {locStatus === 'asking' && 'Getting your location...'}
            {locStatus === 'shared' && '✅ Location shared with owner'}
            {(locStatus === 'idle' || locStatus === 'denied' || locStatus === 'failed') && '📍 Share my location'}
          </button>
          {locStatus === 'denied' && (
            <p className="mt-2 text-xs text-red-600">Location permission was denied. Please call the owner instead.</p>
          )}
          {locStatus === 'failed' && (
            <p className="mt-2 text-xs text-red-600">Could not share your location. Please call the owner instead.</p>
          )}
        </section>

        {pet.careNotes && (
          <section className="rounded-2xl bg-sun-50 p-4 ring-1 ring-sun-200">
            <p className="text-sm font-bold text-sun-600">🧡 Good to know</p>
            <p className="mt-1 text-sm text-slate-700">{pet.careNotes}</p>
          </section>
        )}

        <p className="pt-2 text-center text-[11px] text-slate-400">Powered by Pettis • CSE471 Group 4</p>
      </main>
    </div>
  );
}

export default function PublicPetPage() {
  return (
    <Suspense fallback={<Spinner full />}>
      <PublicPetContent />
    </Suspense>
  );
}
>>>>>>> origin/main
