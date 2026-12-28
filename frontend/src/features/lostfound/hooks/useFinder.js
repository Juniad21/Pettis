// Loads the lost status and sends a finder's message or place.
// Feature: Lost and Found.
// FLOW: PublicPetPage.js uses this hook -> LostFoundPublicController (is it missing, send a message)
//       and PublicPetController (add the place to the scan).
'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import { api } from '@/lib/api';
import { getCurrentPosition } from '@/features/lostfound/utils/lostFoundFormat';
import { DEFAULT_FOUND_MESSAGE, oneTapLocation } from '@/features/lostfound/utils/lostFoundLinks';

/**
 * Everything a finder can do on the public pet page: is the pet missing, send my location, write to the owner.
 * The missing check is one request; if it fails the page just works as a normal pet page.
 * In preview mode (the owner's "View public page") nothing is sent.
 */
export default function useFinder({ tagCode, preview = false }) {
  const [status, setStatus] = useState(null);
  const [sheet, setSheet] = useState(null); // null | { coords, notice }
  const [coords, setCoords] = useState(null);
  const [sent, setSent] = useState(false); // a message reached the owner
  const [location, setLocation] = useState('idle'); // idle | asking | shared
  const [notice, setNotice] = useState('');
  const loaded = useRef(false);
  const missing = Boolean(status?.missing);

  useEffect(() => {
    if (!tagCode || loaded.current) return;
    loaded.current = true; // once, also under React strict mode
    api(`/api/public/lost-found/by-tag/${encodeURIComponent(tagCode)}`, { auth: false })
      .then(setStatus)
      .catch(() => setStatus(null));
  }, [tagCode]);

  /** Sends a message (with or without a place) to the owner of a lost or found pet. */
  const send = useCallback(
    async (body) => {
      // ===== IMPORTANT: in preview mode nothing is sent =====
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
        setLocation('shared');
      }
      setSent(true);
      setSheet(null);
    },
    [preview, tagCode],
  );

  /** Adds the place to the scan alert the owner already has. */
  const addToScan = useCallback(
    (c) =>
      preview
        ? Promise.resolve()
        : api(`/api/public/pets/${encodeURIComponent(tagCode)}/location`, {
            method: 'POST',
            auth: false,
            body: { latitude: c.lat, longitude: c.lng },
          }),
    [preview, tagCode],
  );

  const openSheet = useCallback((message = '') => setSheet({ coords: null, notice: message }), []);
  const closeSheet = useCallback(() => setSheet(null), []);

  async function sendMyLocation() {
    setLocation('asking');
    setNotice('');
    if (!missing) {
      let place;
      try {
        place = await getCurrentPosition();
      } catch (e) {
        setLocation('idle');
        setNotice(`${e.message || 'We could not get your location.'} You can also call the owner.`);
        return;
      }
      setCoords(place);
      try {
        await addToScan(place);
        setLocation('shared');
      } catch {
        setLocation('idle');
        setNotice('We could not send your location. Please call the owner instead.');
      }
      return;
    }

    const result = await oneTapLocation({
      getPosition: getCurrentPosition,
      send: (c) => send({ message: DEFAULT_FOUND_MESSAGE, latitude: c.lat, longitude: c.lng, website: '' }),
    });
    if (result.coords) {
      setCoords(result.coords);
      addToScan(result.coords).catch(() => {}); // the message above already has the place
    }
    setLocation(result.outcome === 'sent' ? 'shared' : 'idle');
    if (result.outcome === 'form') {
      openSheet('We could not get your location. Please tell the owner where you are.');
    } else if (result.outcome === 'limited') {
      setNotice(result.error?.message || 'You have sent several messages already. Please wait a little.');
    } else if (result.outcome === 'error') {
      setSheet({ coords: result.coords, notice: result.error?.message || 'Could not send. Please try again.' });
    }
  }

  return { status, missing, coords, sent, sheet, location, notice, send, sendMyLocation, openSheet, closeSheet };
}
