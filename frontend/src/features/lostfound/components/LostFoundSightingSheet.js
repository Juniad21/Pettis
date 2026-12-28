// Form for a person who saw the pet.
// Feature: Lost and Found.
// FLOW: submit -> onSend is send() in useFinder.js -> POST /api/public/lost-found/by-tag/{tagCode}/sighting.
'use client';

import { useRef, useState } from 'react';
import { getCurrentPosition } from '@/features/lostfound/utils/lostFoundFormat';
import { MapLink } from '@/components/ui/MapView';
import Button from '@/components/ui/Button';
import Emoji from '@/components/ui/Emoji';
import Modal from '@/components/ui/Modal';

const MAX_MESSAGE = 500;
// MODIFY: a new input needs a key here, a line in onSend(...) below, the input in the JSX, and SightingRequest on the backend
const EMPTY = { message: '', finderName: '', finderPhone: '', finderEmail: '', website: '' };

/**
 * "I found this pet" bottom sheet on the public QR page (no login). The parent owns sending, so the one-tap
 * location button and this form share one code path. `onSend(body)` resolves on success or throws an ApiError.
 * `initialCoords` is set when the one-tap flow already has a location; `notice` shows why the form opened.
 */
export default function LostFoundSightingSheet({ petName, initialCoords, notice, onSend, onClose }) {
  const [form, setForm] = useState(EMPTY);
  const [coords, setCoords] = useState(initialCoords || null);
  const [locating, setLocating] = useState(false);
  const [locError, setLocError] = useState('');
  const [sending, setSending] = useState(false);
  const [error, setError] = useState(notice || '');
  const [fieldErrors, setFieldErrors] = useState({});
  const messageRef = useRef(null);

  const set = (key) => (e) => setForm((f) => ({ ...f, [key]: e.target.value }));

  async function shareLocation() {
    setLocating(true);
    setLocError('');
    try {
      setCoords(await getCurrentPosition());
    } catch (e) {
      setLocError(e.message || 'Could not get your location. You can describe the place in your message.');
    } finally {
      setLocating(false);
    }
  }

  async function submit(e) {
    e.preventDefault();
    const message = form.message.trim();
    if (!message) {
      setFieldErrors({ message: 'Write a short message for the owner' });
      messageRef.current?.focus();
      return;
    }
    setSending(true);
    setError('');
    setFieldErrors({});
    try {
      await onSend({
        message,
        finderName: form.finderName.trim() || null,
        finderPhone: form.finderPhone.trim() || null,
        finderEmail: form.finderEmail.trim() || null,
        latitude: coords ? coords.lat : null,
        longitude: coords ? coords.lng : null,
        website: form.website,
      });
    } catch (err) {
      if (err?.status === 429) {
        setError(err.message || 'You have sent several messages already. Please wait a little, or call the owner.');
      } else {
        setFieldErrors(err?.fieldErrors || {});
        setError(err?.message || 'Could not send your message. Please try again.');
      }
      setSending(false);
    }
  }

  const fe = (key) =>
    fieldErrors[key] ? (
      <p id={`lfs-${key}-error`} className="field-error">
        {fieldErrors[key]}
      </p>
    ) : null;

  return (
    <Modal open title={`Tell the owner about ${petName}`} icon="paw" size="max-w-lg" onClose={onClose}>
      <form onSubmit={submit} noValidate className="space-y-4">
        {error && (
          <p role="alert" className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">
            {error}
          </p>
        )}

        <div>
          <label htmlFor="lfs-message" className="label">
            Message for the owner <span className="text-danger-600">*</span>
          </label>
          <textarea
            id="lfs-message"
            ref={messageRef}
            className="input min-h-[96px]"
            maxLength={MAX_MESSAGE}
            value={form.message}
            onChange={set('message')}
            placeholder={`Where and when did you see ${petName}? Is ${petName} with you now?`}
            aria-invalid={Boolean(fieldErrors.message)}
            aria-describedby={fieldErrors.message ? 'lfs-message-error' : undefined}
          />
          <p className="mt-0.5 text-right text-xs text-slate-600">
            {form.message.length}/{MAX_MESSAGE}
          </p>
          {fe('message')}
        </div>

        <div>
          <button
            type="button"
            onClick={shareLocation}
            disabled={locating}
            className="btn-outline w-full"
          >
            <Emoji name={coords ? 'check' : 'pin'} size={18} decorative />
            {locating ? 'Getting your location...' : coords ? 'Location added (tap to update)' : 'Share my location'}
          </button>
          {coords && (
            <MapLink
              lat={coords.lat}
              lng={coords.lng}
              className="text-btn mt-1 underline"
            >
              Check the location on a map
            </MapLink>
          )}
          {locError && <p className="mt-1 text-xs text-danger-600">{locError}</p>}
          {(fieldErrors.latitude || fieldErrors.longitude) && (
            <p className="mt-1 text-xs font-semibold text-danger-600">{fieldErrors.latitude || fieldErrors.longitude}</p>
          )}
        </div>

        <div className="grid gap-3 sm:grid-cols-2">
          <div>
            <label htmlFor="lfs-name" className="label">
              Your name (optional)
            </label>
            <input id="lfs-name" className="input" maxLength={100} autoComplete="name" value={form.finderName} onChange={set('finderName')} />
            {fe('finderName')}
          </div>
          <div>
            <label htmlFor="lfs-phone" className="label">
              Your phone (optional)
            </label>
            <input id="lfs-phone" type="tel" className="input" maxLength={30} autoComplete="tel" value={form.finderPhone} onChange={set('finderPhone')} />
            {fe('finderPhone')}
          </div>
        </div>
        <div>
          <label htmlFor="lfs-email" className="label">
            Your email (optional)
          </label>
          <input id="lfs-email" type="email" className="input" maxLength={150} autoComplete="email" value={form.finderEmail} onChange={set('finderEmail')} />
          {fe('finderEmail')}
        </div>

        {/* Honeypot: hidden from people, often filled in by bots. Must stay empty. */}
        <div className="absolute -left-[9999px] h-px w-px overflow-hidden" aria-hidden="true">
          <label htmlFor="lfs-website">Website</label>
          <input id="lfs-website" name="website" tabIndex={-1} autoComplete="off" value={form.website} onChange={set('website')} />
        </div>

        <p className="flex items-start gap-2 text-sm text-slate-600">
          <Emoji name="lock" size={18} decorative />
          The owner will see this message and any details you add. Nothing is shown publicly.
        </p>

        <Button type="submit" icon="mail" full loading={sending}>
          Send to the owner
        </Button>
      </form>
    </Modal>
  );
}
