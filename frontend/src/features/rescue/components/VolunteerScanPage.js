// Look up a tag and open a case.
// Feature: Volunteers, Rescue and Foster.
'use client';

import { useEffect, useRef, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import { CONDITIONS, optionsOf, tagFromInput } from '@/features/rescue/utils/rescueFormat';
import Button from '@/components/ui/Button';
import OptionCards from '@/components/ui/OptionCards';
import { ErrorBanner, FieldError, ModuleHeader } from '@/components/ui/CareUi';
import { LocationButton, SuccessBanner, VolunteersOnly } from '@/features/rescue/components/RescueUi';
import PetAvatar from '@/components/ui/PetAvatar';
import Emoji from '@/components/ui/Emoji';
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import WithTips from '@/components/ui/WithTips';

export default function VolunteerScanPage() {
  const { isVolunteer } = useAuth();
  const [input, setInput] = useState('');
  const [location, setLocation] = useState(null);
  const [result, setResult] = useState(null);
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [scanning, setScanning] = useState(false);

  async function lookup(raw) {
    const tagCode = tagFromInput(raw ?? input);
    setError('');
    setFieldErrors({});
    setResult(null);
    if (!tagCode) {
      setFieldErrors({ tagCode: 'Enter a tag code or paste the QR link' });
      return;
    }
    setScanning(true);
    try {
      const res = await api('/api/volunteer/scan', {
        method: 'POST',
        body: { tagCode, latitude: location?.lat ?? null, longitude: location?.lng ?? null },
      });
      setResult(res);
    } catch (e) {
      setError(e.message);
      setFieldErrors(e.fieldErrors || {});
    } finally {
      setScanning(false);
    }
  }

  if (!isVolunteer) return <VolunteersOnly />;

  return (
    <WithTips topic="rescue">
      <ModuleHeader icon="camera" title="Scan a pet tag" subtitle="Found a pet with a Pettis tag? Scan it to see who to contact." />

      <p className="rounded-lg bg-sun-50 px-3 py-2 text-sm text-sun-700">
        Scans are logged and the owner is notified.
      </p>

      <form
        onSubmit={(e) => {
          e.preventDefault();
          lookup();
        }}
        className="card space-y-3 p-5"
      >
        <div>
          <label className="label" htmlFor="volunteer-scan-tag-code-or">Tag code or QR link</label>
          <input id="volunteer-scan-tag-code-or"
            className="input"
            value={input}
            onChange={(e) => setInput(e.target.value)}
            placeholder="PET-7K2MNG or https://.../pet/PET-7K2MNG"
            maxLength={200}
          />
          <FieldError errors={fieldErrors} name="tagCode" />
        </div>
        <div className="flex flex-wrap items-start gap-3">
          <CameraScanner
            onCode={(text) => {
              setInput(text);
              lookup(text);
            }}
          />
          <LocationButton located={!!location} label="Share where I found it" onLocated={setLocation} />
          <Button type="submit" icon="search" loading={scanning} className="ml-auto">
            Find this pet
          </Button>
        </div>
        <FieldError errors={fieldErrors} name="latitude" />
      </form>

      <ErrorBanner message={error} />

      {result && <RescueResult view={result} location={location} />}
    </WithTips>
  );
}

/** Camera scanning with the browser's BarcodeDetector; hidden when the browser does not support it. */
function CameraScanner({ onCode }) {
  const [supported, setSupported] = useState(false);
  const [open, setOpen] = useState(false);
  const [error, setError] = useState('');
  const videoRef = useRef(null);
  const streamRef = useRef(null);
  const timerRef = useRef(null);

  useEffect(() => {
    setSupported(
      typeof window !== 'undefined' &&
        'BarcodeDetector' in window &&
        !!navigator.mediaDevices?.getUserMedia
    );
    return () => stop();
  }, []);

  function stop() {
    if (timerRef.current) clearInterval(timerRef.current);
    timerRef.current = null;
    streamRef.current?.getTracks().forEach((t) => t.stop());
    streamRef.current = null;
    setOpen(false);
  }

  async function start() {
    setError('');
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' } });
      streamRef.current = stream;
      setOpen(true);
      const detector = new window.BarcodeDetector({ formats: ['qr_code'] });
      requestAnimationFrame(() => {
        if (!videoRef.current) return;
        videoRef.current.srcObject = stream;
        videoRef.current.play().catch(() => {});
        timerRef.current = setInterval(async () => {
          try {
            const codes = await detector.detect(videoRef.current);
            if (codes.length > 0) {
              const text = codes[0].rawValue;
              stop();
              onCode(text);
            }
          } catch {
            // frame not ready yet
          }
        }, 400);
      });
    } catch {
      setError('Camera access was denied. Type the code instead.');
      stop();
    }
  }

  if (!supported) return null;

  return (
    <div>
      {open ? (
        <div className="space-y-2">
          <video ref={videoRef} className="h-56 w-full max-w-xs rounded-xl bg-black object-cover" muted playsInline />
          <button type="button" className="btn-outline" onClick={stop}>
            Stop camera
          </button>
        </div>
      ) : (
        <button type="button" className="btn-outline" onClick={start}>
          <Emoji name="camera" decorative /> Scan with camera
        </button>
      )}
      {error && <p className="mt-1 text-sm text-danger-700">{error}</p>}
    </div>
  );
}

function RescueResult({ view, location }) {
  const [message, setMessage] = useState('');
  const [notifyErrors, setNotifyErrors] = useState({});
  const [notifyState, setNotifyState] = useState({ sending: false, done: '', error: '' });
  const [caseForm, setCaseForm] = useState({ open: false, description: '', condition: 'MEDIUM', address: '' });
  const [caseErrors, setCaseErrors] = useState({});
  const [caseState, setCaseState] = useState({ saving: false, error: '', created: null });

  async function notifyOwner(e) {
    e.preventDefault();
    setNotifyState({ sending: true, done: '', error: '' });
    setNotifyErrors({});
    try {
      const res = await api(`/api/volunteer/scan/${view.accessId}/notify-owner`, {
        method: 'POST',
        body: { message, latitude: location?.lat ?? null, longitude: location?.lng ?? null },
      });
      setNotifyState({ sending: false, done: res.message, error: res.sent ? '' : res.message });
      if (res.sent) setMessage('');
    } catch (err) {
      setNotifyErrors(err.fieldErrors || {});
      setNotifyState({ sending: false, done: '', error: err.message });
    }
  }

  async function createCase(e) {
    e.preventDefault();
    setCaseState({ saving: true, error: '', created: null });
    setCaseErrors({});
    try {
      const created = await api(`/api/volunteer/scan/${view.accessId}/case`, {
        method: 'POST',
        body: {
          description: caseForm.description || null,
          condition: caseForm.condition,
          address: caseForm.address || null,
        },
      });
      setCaseState({ saving: false, error: '', created });
    } catch (err) {
      setCaseErrors(err.fieldErrors || {});
      setCaseState({ saving: false, error: err.message, created: null });
    }
  }

  const m = view.medical;

  return (
    <div className="space-y-4">
      <div className="card space-y-3 p-5">
        <div className="flex items-center gap-4">
          <PetAvatar photoUrl={view.photoUrl} species={view.species} name={view.name} />
          <div>
            <h2 className="text-2xl font-extrabold text-brand-900">{view.name}</h2>
            <p className="text-sm text-slate-600">
              {view.species}
              {view.breed ? ` · ${view.breed}` : ''}
              {view.ageYears !== null && view.ageYears !== undefined ? ` · ${view.ageYears} yr` : ''} · tag {view.tagCode}
            </p>
          </div>
        </div>
        <div className="rounded-xl bg-slate-50 p-3 text-sm text-slate-700">
          <p>
            Owner: <strong>{view.ownerName}</strong>
          </p>
          {view.ownerPhone && (
            <p>
              Phone:{' '}
              <a href={`tel:${view.ownerPhone}`} className="font-semibold text-brand-700 hover:underline">
                {view.ownerPhone}
              </a>
            </p>
          )}
          {view.careNotes && <p className="mt-1 text-slate-600">Care notes: {view.careNotes}</p>}
        </div>

        {view.medicalShared ? (
          <div className="rounded-lg border border-mint-300 bg-mint-100 px-3 py-2 text-sm text-brand-800">
            The owner shares medical details with rescue volunteers.
          </div>
        ) : (
          <div className="rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-sm text-slate-600">
            Medical details were not shared by the owner.
          </div>
        )}

        {m && (
          <div className="grid gap-3 sm:grid-cols-3">
            <div>
              <p className="label">Allergies</p>
              {m.allergies.length === 0 ? (
                <p className="text-sm text-slate-600">None recorded</p>
              ) : (
                <ul className="space-y-1 text-sm">
                  {m.allergies.map((a) => (
                    <li key={a.title} className="text-danger-700">
                      <Emoji name="warning" decorative /> {a.title}
                      {a.severity ? ` (${a.severity.toLowerCase()})` : ''}
                    </li>
                  ))}
                </ul>
              )}
            </div>
            <div>
              <p className="label">Recent health records</p>
              {m.recentRecords.length === 0 ? (
                <p className="text-sm text-slate-600">None recorded</p>
              ) : (
                <ul className="space-y-1 text-sm text-slate-700">
                  {m.recentRecords.map((r, i) => (
                    <li key={`${r.title}-${i}`}>
                      {r.title} <span className="text-sm text-slate-600">({r.type.replaceAll('_', ' ').toLowerCase()}, <DateTimeBadge value={r.recordDate} variant="text" dateOnly />)</span>
                    </li>
                  ))}
                </ul>
              )}
            </div>
            <div>
              <p className="label">Vaccinations</p>
              <p className={`text-sm font-semibold ${m.vaccinationStatus === 'OVERDUE' ? 'text-danger-700' : m.vaccinationStatus === 'UP_TO_DATE' ? 'text-brand-700' : 'text-slate-600'}`}>
                {m.vaccinationStatus === 'OVERDUE' ? 'Some are overdue' : m.vaccinationStatus === 'UP_TO_DATE' ? 'Up to date' : 'No records'}
              </p>
              <ul className="space-y-1 text-xs text-slate-600">
                {m.vaccinations.map((v) => (
                  <li key={v.vaccineName}>
                    {v.vaccineName} · <DateTimeBadge value={v.vaccinatedOn} variant="text" dateOnly />
                    {v.overdue ? ' · overdue' : ''}
                  </li>
                ))}
              </ul>
            </div>
          </div>
        )}
        <p className="text-sm text-slate-600">The owner has received the normal scan alert and a note that a volunteer scanned the tag.</p>
      </div>

      <form onSubmit={notifyOwner} className="card space-y-3 p-5">
        <h3 className="section-title">Send the owner a message</h3>
        <textarea aria-label="Message to the owner" className="input" rows={3} value={message} onChange={(e) => setMessage(e.target.value)} maxLength={300} placeholder={`I found ${view.name} near the market, safe and with me now.`} required />
        <FieldError errors={notifyErrors} name="message" />
        {location ? (
          <p className="text-sm text-slate-600">A map link to your shared location is included.</p>
        ) : (
          <p className="text-sm text-slate-600">Share your location above to include a map link.</p>
        )}
        <SuccessBanner message={notifyState.error ? '' : notifyState.done} />
        <ErrorBanner message={notifyState.error} />
        <div className="flex justify-end">
          <Button type="submit" variant="accent" icon="bell" loading={notifyState.sending}>
            Tell the owner
          </Button>
        </div>
      </form>

      <div className="card space-y-3 p-5">
        <h3 className="text-lg font-bold text-brand-900">Create rescue case</h3>
        {caseState.created ? (
          <SuccessBanner
            message={
              <>
                Case created and claimed by you.{' '}
                <Link href={`/volunteer/cases/${caseState.created.id}`} className="font-semibold underline">
                  Open the case
                </Link>
              </>
            }
          />
        ) : !caseForm.open ? (
          <Button variant="danger" icon="ambulance" onClick={() => setCaseForm((f) => ({ ...f, open: true }))}>
            Start a rescue case
          </Button>
        ) : (
          <form onSubmit={createCase} className="space-y-3">
            <div>
              <label className="label" htmlFor="volunteer-scan-what-is-happening">What is happening? (optional)</label>
              <textarea id="volunteer-scan-what-is-happening" className="input" rows={2} value={caseForm.description} onChange={(e) => setCaseForm((f) => ({ ...f, description: e.target.value }))} maxLength={800} />
              <FieldError errors={caseErrors} name="description" />
            </div>
            <div className="space-y-4">
              <OptionCards
                legend="How is the animal?"
                options={optionsOf(CONDITIONS)}
                value={caseForm.condition}
                onChange={(condition) => setCaseForm((f) => ({ ...f, condition }))}
                columns={2}
                error={caseErrors.condition}
              />
              <div>
                <label className="label" htmlFor="volunteer-scan-where">Where (optional)</label>
                <input id="volunteer-scan-where" className="input" value={caseForm.address} onChange={(e) => setCaseForm((f) => ({ ...f, address: e.target.value }))} maxLength={250} />
                <FieldError errors={caseErrors} name="address" />
              </div>
            </div>
            <ErrorBanner message={caseState.error} />
            <div className="flex justify-end">
              <button type="submit" className="btn-primary" disabled={caseState.saving}>
                {caseState.saving ? 'Creating...' : 'Create and claim case'}
              </button>
            </div>
          </form>
        )}
      </div>
    </div>
  );
}
