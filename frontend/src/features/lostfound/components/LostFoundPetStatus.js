// Lost status on a pet card.
// Feature: Lost and Found.
'use client';

import { useEffect, useState } from 'react';
import { api } from '@/lib/api';
import MissingBadge from '@/features/lostfound/components/MissingBadge';
import ReportPetLink from '@/features/lostfound/components/ReportPetLink';

// One request per page, shared by every pet card: the first card starts it, the others reuse the promise.
// It is refreshed after a short while so a new or resolved report shows when the owner comes back.
const FRESH_MS = 15000;
let shared = null; // { at, promise }

function loadMissingIds() {
  if (!shared || Date.now() - shared.at > FRESH_MS) {
    shared = {
      at: Date.now(),
      promise: api('/api/lost-found/pets/missing-ids')
        .then((ids) => new Set((ids || []).map(Number)))
        .catch(() => null),
    };
  }
  return shared.promise;
}

/** MISSING badge when the pet has an open missing report, otherwise a "Report missing" link. */
export default function LostFoundPetStatus({ petId }) {
  const [ids, setIds] = useState(null);

  useEffect(() => {
    let cancelled = false;
    loadMissingIds().then((set) => !cancelled && setIds(set));
    return () => {
      cancelled = true;
    };
  }, []);

  if (!ids) return null; // still loading, or the request failed: show nothing rather than a wrong state
  return ids.has(Number(petId)) ? <MissingBadge petId={petId} /> : <ReportPetLink petId={petId} />;
}
