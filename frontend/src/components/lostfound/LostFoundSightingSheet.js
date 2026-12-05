'use client';

import { useEffect, useRef, useState } from 'react';
import { getCurrentPosition } from '@/lib/lostFoundFormat';
import { plainMapsLink } from '@/lib/lostFoundLinks';

const MAX_MESSAGE = 500;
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

  useEffect(() => {
    messageRef.current?.focus();
    const onKey = (e) => e.key === 'Escape' && onClose();
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onClose]);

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
      <p id={`lfs-${key}-error`} className="mt-1 text-xs font-semibold text-red-600">
        {fieldErrors[key]}
      </p>
    ) : null;
  const mapLink = coords ? plainMapsLink(coords.lat, coords.lng) : '';

  return (
    <div className="fixed inset-0 z-50 flex items-end justify-center bg-black/40 sm:items-center" onClick={onClose}>
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="lfs-title"
        className="max-h-[92vh] w-full max-w-md overflow-y-auto rounded-t-3xl bg-white p-4 pb-6 shadow-2xl sm:rounded-3xl"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="mx-auto mb-3 h-1.5 w-10 rounded-full bg-slate-200 sm:hidden" aria-hidden="true" />
        <div className="flex items-start justify-between gap-3">
          <h2 id="lfs-title" className="text-lg font-extrabold text-slate-900">
            Tell the owner about {petName}
          </h2>
          <button
            type="button"
            onClick={onClose}
            className="-mr-1 -mt-1 flex h-11 w-11 shrink-0 items-center justify-center rounded-full text-slate-500 hover:bg-slate-100"
            aria-label="Close"
          >
            ✕
          </button>
        </div>

        <form onSubmit={submit} noValidate className="mt-2 space-y-3">
          {error && (
            <p role="alert" className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">
              {error}
            </p>
          )}

          <div>
            <label htmlFor="lfs-message" className="label">
              Message for the owner <span className="text-red-600">*</span>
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
            <p className="mt-0.5 text-right text-[11px] text-slate-400">
              {form.message.length}/{MAX_MESSAGE}
            </p>
            {fe('message')}
          </div>

          <div>
            <button
              type="button"
              onClick={shareLocation}
              disabled={locating}
              className="btn-outline min-h-[44px] w-full !border-brand-600 !text-brand-700"
            >
              {locating ? 'Getting your location...' : coords ? '✅ Location added (tap to update)' : '📍 Share my location'}
            </button>
            {mapLink && (
              <a href={mapLink} target="_blank" rel="noreferrer" className="mt-1 block text-xs text-brand-700 underline">
                Check the location on a map
              </a>
            )}
            {locError && <p className="mt-1 text-xs text-red-600">{locError}</p>}
            {(fieldErrors.latitude || fieldErrors.longitude) && (
              <p className="mt-1 text-xs font-semibold text-red-600">{fieldErrors.latitude || fieldErrors.longitude}</p>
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

          <p className="text-[11px] text-slate-500">
            🔒 The owner will see this message and any details you add. Nothing is shown publicly.
          </p>

          <button type="submit" disabled={sending} className="btn-primary min-h-[48px] w-full text-base">
            {sending ? 'Sending...' : 'Send to the owner'}
          </button>
        </form>
      </div>
    </div>
  );
}
