'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import { api } from '@/lib/api';
import { formatDate, getCurrentPosition } from '@/lib/lostFoundFormat';
import {
  DEFAULT_FOUND_MESSAGE,
  finderMessage,
  oneTapLocation,
  smsLink,
  telLink,
  whatsAppLink,
} from '@/lib/lostFoundLinks';
import LostFoundSightingSheet from '@/components/lostfound/LostFoundSightingSheet';

/**
 * QR scan + Lost & Found link, on the public QR page (/pet/<tag>). Finders open it on a phone in a hurry.
 * Calls GET /api/public/lost-found/by-tag/<tag> once. If that fails it renders nothing, so the existing
 * scan flow (scan record, owner alert, location share) is never blocked or delayed.
 * - Pet missing: red banner with photo, description, missing-since and last-seen area + big quick actions.
 * - Not missing: one quiet "Found this pet? Let the owner know" link that opens the same form.
 * ownerPhone comes from the page's existing public data; no new owner data is loaded here.
 * In preview mode (owner's "View public page") nothing is sent.
 */
export default function LostFoundScanBanner({ tagCode, petName, ownerPhone, preview = false }) {
  const [status, setStatus] = useState(null);
  const [sheet, setSheet] = useState(null); // null | { coords, notice }
  const [coords, setCoords] = useState(null);
  const [sent, setSent] = useState(false);
  const [locating, setLocating] = useState(false);
  const [oneTapNotice, setOneTapNotice] = useState('');
  const loaded = useRef(false);

  useEffect(() => {
    if (!tagCode || loaded.current) return;
    loaded.current = true; // once, also under React strict mode
    api(`/api/public/lost-found/by-tag/${encodeURIComponent(tagCode)}`, { auth: false })
      .then(setStatus)
      .catch(() => setStatus(null)); // render nothing on any failure
  }, [tagCode]);

  const send = useCallback(
    async (body) => {
      if (preview) {
        const err = new Error('Preview mode: messages are not sent from the owner preview.');
        err.status = 0;
        throw err;
      }
      await api(`/api/public/lost-found/by-tag/${encodeURIComponent(tagCode)}/sighting`, {
        method: 'POST',
        auth: false,
        body,
      });
      if (body.latitude !== null && body.latitude !== undefined) {
        setCoords({ lat: body.latitude, lng: body.longitude });
      }
      setSent(true);
      setSheet(null);
    },
    [preview, tagCode],
  );

  const closeSheet = useCallback(() => setSheet(null), []);

  async function sendMyLocation() {
    setLocating(true);
    setOneTapNotice('');
    const result = await oneTapLocation({
      getPosition: getCurrentPosition,
      send: (c) => send({ message: DEFAULT_FOUND_MESSAGE, latitude: c.lat, longitude: c.lng, website: '' }),
    });
    setLocating(false);
    if (result.coords) setCoords(result.coords);
    if (result.outcome === 'form') {
      setSheet({ coords: null, notice: 'We could not get your location. Please tell the owner where you are.' });
    } else if (result.outcome === 'limited') {
      setOneTapNotice(result.error?.message || 'You have sent several messages already. Please wait a little.');
    } else if (result.outcome === 'error') {
      setSheet({ coords: result.coords, notice: result.error?.message || 'Could not send. Please try again.' });
    }
  }

  if (!status) return null;

  const name = status.petName || petName || 'this pet';
  const sheetEl = sheet && (
    <LostFoundSightingSheet
      petName={name}
      initialCoords={sheet.coords || coords}
      notice={sheet.notice}
      onSend={send}
      onClose={closeSheet}
    />
  );

  const thankYou = sent && (
    <p role="status" className="rounded-xl bg-brand-50 px-3 py-3 text-sm font-semibold text-brand-800 ring-1 ring-brand-200">
      ✅ Thank you. The owner has been notified.
    </p>
  );

  if (!status.missing) {
    return (
      <div className="text-center">
        {thankYou || (
          <button
            type="button"
            onClick={() => setSheet({ coords: null, notice: '' })}
            className="min-h-[44px] px-3 text-xs font-semibold text-slate-500 underline decoration-slate-300 underline-offset-2 hover:text-brand-700"
          >
            Found this pet? Let the owner know
          </button>
        )}
        {sheetEl}
      </div>
    );
  }

  const text = finderMessage(name, coords);
  const tel = telLink(ownerPhone);
  const sms = smsLink(ownerPhone, text);
  const whatsApp = whatsAppLink(ownerPhone, text);
  const action = 'flex min-h-[48px] w-full items-center justify-center gap-2 rounded-xl px-3 text-sm font-bold transition';

  return (
    <section aria-labelledby="lf-missing-title" className="overflow-hidden rounded-3xl bg-red-600 text-white shadow-card">
      <div className="flex gap-3 p-4">
        {status.petPhotoUrl && (
          // eslint-disable-next-line @next/next/no-img-element
          <img
            src={status.petPhotoUrl}
            alt={`Photo of ${name}`}
            className="h-20 w-20 shrink-0 rounded-2xl bg-white/20 object-cover ring-2 ring-white/60"
          />
        )}
        <div className="min-w-0">
          <span className="badge bg-white text-red-700">Missing pet</span>
          <h2 id="lf-missing-title" className="mt-1 break-words text-xl font-extrabold leading-tight">
            {name} has been reported MISSING
          </h2>
          <p className="mt-1 text-xs text-red-50">
            {status.missingSince && <>Missing since {formatDate(status.missingSince)}</>}
            {status.missingSince && status.lastSeenLocationText && ' · '}
            {status.lastSeenLocationText && <>Last seen near {status.lastSeenLocationText}</>}
          </p>
        </div>
      </div>
      {status.description && (
        <p className="whitespace-pre-line break-words bg-red-700/60 px-4 py-2 text-sm">{status.description}</p>
      )}

      <div className="space-y-2 bg-white p-3 text-slate-800">
        {thankYou}
        <p className="text-xs font-semibold text-slate-600">Is {name} with you? Please let the owner know:</p>
        {tel && (
          <div className={`grid gap-2 ${sms ? 'grid-cols-2' : 'grid-cols-1'}`}>
            <a href={tel} className={`${action} bg-red-600 text-white hover:bg-red-700`}>
              📞 Call owner
            </a>
            {sms && (
              <a href={sms} className={`${action} border-2 border-red-600 text-red-700 hover:bg-red-50`}>
                💬 Text owner
              </a>
            )}
          </div>
        )}
        {whatsApp && (
          <a href={whatsApp} target="_blank" rel="noreferrer" className={`${action} bg-[#1f9d55] text-white hover:bg-[#178246]`}>
            WhatsApp owner
          </a>
        )}
        <button
          type="button"
          onClick={sendMyLocation}
          disabled={locating}
          className={`${action} bg-brand-700 text-white hover:bg-brand-800 disabled:opacity-60`}
        >
          {locating ? 'Getting your location...' : '📍 Send my location to the owner'}
        </button>
        {oneTapNotice && <p className="text-xs font-semibold text-red-600">{oneTapNotice}</p>}
        <button
          type="button"
          onClick={() => setSheet({ coords: null, notice: '' })}
          className={`${action} border border-slate-300 bg-white text-slate-800 hover:bg-slate-50`}
        >
          ✍️ I found this pet
        </button>
        {preview && <p className="text-center text-[11px] text-slate-400">Preview: nothing is sent from here.</p>}
      </div>
      {sheetEl}
    </section>
  );
}
