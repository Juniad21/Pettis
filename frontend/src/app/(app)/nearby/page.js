'use client';

import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { api } from '@/lib/api';
import { DEFAULT_CENTER, OSM_BANNER, cardDomId, geocodeArea, isOsmSource } from '@/lib/nearbyFormat';
import NearbyFilters from '@/components/nearby/NearbyFilters';
import NearbyMap from '@/components/nearby/NearbyMap';
import NearbyPlaceCard, { NearbyPlaceCardSkeleton } from '@/components/nearby/NearbyPlaceCard';
import NearbySavedList from '@/components/nearby/NearbySavedList';

const START_NOTE = 'Showing central Dhaka. Use your location to search near you.';

function round5(n) {
  return Math.round(n * 1e5) / 1e5;
}

/** Nearby Services Map (Module 2, Anik): vets, pet hospitals, stores, grooming and training near you. */
export default function NearbyPage() {
  const [maxRadiusKm, setMaxRadiusKm] = useState(30);
  const [center, setCenter] = useState(DEFAULT_CENTER);
  const [locating, setLocating] = useState(false);
  const [locationNote, setLocationNote] = useState(START_NOTE);
  const [areaText, setAreaText] = useState('');
  const [areaBusy, setAreaBusy] = useState(false);
  const [areaError, setAreaError] = useState('');

  const [filters, setFilters] = useState({
    q: '',
    category: '',
    radiusKm: 5,
    openNow: false,
    minRating: '',
    sort: 'distance',
  });
  const [query, setQuery] = useState(filters); // debounced copy that drives the search

  const [result, setResult] = useState({ places: [], source: null, notice: null });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [favorites, setFavorites] = useState([]);
  const [favLoading, setFavLoading] = useState(true);
  const [favError, setFavError] = useState('');
  const [busyId, setBusyId] = useState(null);
  const [actionError, setActionError] = useState('');

  const [tab, setTab] = useState('results');
  const [mobileView, setMobileView] = useState('map');
  const [selectedId, setSelectedId] = useState(null);
  const requestRef = useRef(0);

  // Radius limits from the server (the Places key itself never reaches the browser)
  useEffect(() => {
    api('/api/nearby/status')
      .then((s) => {
        if (s?.maxRadiusKm) setMaxRadiusKm(s.maxRadiusKm);
        if (s?.defaultRadiusKm) {
          setFilters((f) => ({ ...f, radiusKm: s.defaultRadiusKm }));
          setQuery((f) => ({ ...f, radiusKm: s.defaultRadiusKm }));
        }
      })
      .catch(() => {});
  }, []);

  // Wait until the user stops typing or sliding before searching (also protects the rate limit)
  useEffect(() => {
    const t = setTimeout(() => setQuery(filters), 400);
    return () => clearTimeout(t);
  }, [filters]);

  useEffect(() => {
    const id = ++requestRef.current;
    const params = new URLSearchParams({
      lat: String(center.lat),
      lng: String(center.lng),
      radiusKm: String(query.radiusKm),
      sort: query.sort,
    });
    if (query.category) params.set('category', query.category);
    if (query.q.trim()) params.set('q', query.q.trim());
    if (query.openNow) params.set('openNow', 'true');
    if (query.minRating) params.set('minRating', query.minRating);

    setLoading(true);
    api(`/api/nearby/places?${params.toString()}`)
      .then((data) => {
        if (id !== requestRef.current) return;
        setResult({ places: data?.places || [], source: data?.source, notice: data?.notice });
        setError('');
      })
      .catch((e) => {
        if (id !== requestRef.current) return;
        setError(e.message);
        setResult({ places: [], source: null, notice: null });
      })
      .finally(() => {
        if (id === requestRef.current) setLoading(false);
      });
  }, [center, query]);

  const loadFavorites = useCallback(async () => {
    try {
      const list = await api(`/api/nearby/favorites?lat=${center.lat}&lng=${center.lng}`);
      setFavorites(list || []);
      setFavError('');
    } catch (e) {
      setFavError(e.message);
    } finally {
      setFavLoading(false);
    }
  }, [center]);

  useEffect(() => {
    loadFavorites();
  }, [loadFavorites]);

  const savedIds = useMemo(() => new Set(favorites.map((f) => f.placeId)), [favorites]);

  const mapPlaces = useMemo(
    () => (tab === 'saved' ? favorites.filter((f) => f.detailsAvailable && f.place).map((f) => f.place) : result.places),
    [tab, favorites, result.places]
  );

  function updateFilters(patch) {
    setFilters((f) => ({ ...f, ...patch }));
  }

  function locateMe() {
    try {
      if (typeof navigator === 'undefined' || !navigator.geolocation) {
        setLocationNote('Your browser cannot share its location, so we are showing central Dhaka.');
        return;
      }
      setLocating(true);
      navigator.geolocation.getCurrentPosition(
        (pos) => {
          setCenter({ lat: round5(pos.coords.latitude), lng: round5(pos.coords.longitude) });
          setLocationNote('Showing places around your current location.');
          setLocating(false);
        },
        (err) => {
          setCenter(DEFAULT_CENTER);
          setLocationNote(
            err?.code === 1
              ? 'Location permission was denied, so we are showing central Dhaka. You can allow it in your browser settings.'
              : 'We could not get your location, so we are showing central Dhaka.'
          );
          setLocating(false);
        },
        { enableHighAccuracy: false, timeout: 10000, maximumAge: 300000 }
      );
    } catch {
      setCenter(DEFAULT_CENTER);
      setLocationNote('We could not get your location, so we are showing central Dhaka.');
      setLocating(false);
    }
  }

  /** Typed area search: moves the search centre there (the results then follow). */
  async function searchArea(e) {
    e.preventDefault();
    if (!areaText.trim() || areaBusy) return;
    setAreaBusy(true);
    setAreaError('');
    try {
      const found = await geocodeArea(areaText);
      if (!found) {
        setAreaError(`No place called "${areaText.trim()}" was found in Bangladesh.`);
        return;
      }
      setCenter({ lat: found.lat, lng: found.lng });
      setSelectedId(null);
      setLocationNote(`Showing places around ${found.label}.`);
    } catch (err) {
      setAreaError(err.message || 'Area search is not available right now.');
    } finally {
      setAreaBusy(false);
    }
  }

  const select = useCallback((placeId, from) => {
    setSelectedId(placeId);
    if (from === 'map') {
      const el = document.getElementById(cardDomId(placeId));
      el?.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
    }
  }, []);

  async function removeFavorite(placeId) {
    setBusyId(placeId);
    setActionError('');
    try {
      await api(`/api/nearby/favorites/${encodeURIComponent(placeId)}`, { method: 'DELETE' });
      setFavorites((list) => list.filter((f) => f.placeId !== placeId));
    } catch (e) {
      setActionError(e.message);
    } finally {
      setBusyId(null);
    }
  }

  async function toggleSave(place) {
    if (savedIds.has(place.placeId)) {
      await removeFavorite(place.placeId);
      return;
    }
    setBusyId(place.placeId);
    setActionError('');
    try {
      const saved = await api('/api/nearby/favorites', {
        method: 'POST',
        body: { placeId: place.placeId, name: place.name.slice(0, 200), category: place.category },
      });
      // Show it straight away with the details we already have
      setFavorites((list) =>
        list.some((f) => f.placeId === saved.placeId)
          ? list
          : [{ ...saved, detailsAvailable: true, place }, ...list]
      );
    } catch (e) {
      setActionError(e.message);
    } finally {
      setBusyId(null);
    }
  }

  const tabButton = (value, label) => (
    <button
      type="button"
      role="tab"
      aria-selected={tab === value}
      onClick={() => {
        setTab(value);
        setSelectedId(null);
      }}
      className={`flex-1 rounded-lg px-3 py-1.5 text-sm font-semibold transition ${
        tab === value ? 'bg-white text-brand-800 shadow-sm' : 'text-slate-600 hover:text-slate-800'
      }`}
    >
      {label}
    </button>
  );

  return (
    <div className="space-y-6">
      <div>
        <span className="badge bg-brand-50 text-brand-700">Module 2 · Pet Safety, Discovery &amp; Community</span>
        <h1 className="mt-2 text-3xl font-extrabold text-slate-900">Nearby Pet Services</h1>
        <p className="text-sm text-slate-500">
          Find vet clinics, pet hospitals, pet stores, groomers and trainers around you.
        </p>
      </div>

      <div className="grid gap-5 lg:grid-cols-[minmax(0,1fr)_minmax(0,1.1fr)]">
        {/* Map: above the list on phones, on the right on desktop */}
        <div className="order-first lg:order-last">
          <div className="mb-2 flex rounded-lg bg-slate-100 p-1 lg:hidden" role="group" aria-label="Phone view">
            {[
              ['map', 'Map'],
              ['list', 'List'],
            ].map(([value, label]) => (
              <button
                key={value}
                type="button"
                aria-pressed={mobileView === value}
                onClick={() => setMobileView(value)}
                className={`flex-1 rounded-md px-3 py-1.5 text-sm font-semibold transition ${
                  mobileView === value ? 'bg-white text-brand-800 shadow-sm' : 'text-slate-600'
                }`}
              >
                {label}
              </button>
            ))}
          </div>
          <form
            onSubmit={searchArea}
            className={`mb-2 flex flex-wrap items-center gap-2 lg:flex ${mobileView === 'map' ? 'flex' : 'hidden'}`}
            role="search"
            aria-label="Search an area on the map"
          >
            <label htmlFor="nearby-area" className="sr-only">
              Area or address
            </label>
            <input
              id="nearby-area"
              className="input min-w-0 flex-1"
              placeholder="Search an area, e.g. Dhanmondi 27"
              value={areaText}
              onChange={(e) => setAreaText(e.target.value)}
              maxLength={120}
            />
            <button type="submit" className="btn-outline !py-2 text-sm" disabled={areaBusy || !areaText.trim()}>
              {areaBusy ? 'Searching…' : 'Go'}
            </button>
            <button
              type="button"
              className="btn-outline !py-2 text-sm"
              onClick={locateMe}
              disabled={locating}
              title="Use my GPS location"
            >
              {locating ? 'Locating…' : '📍 My location'}
            </button>
            {areaError && <p className="w-full rounded-lg bg-red-50 px-3 py-1.5 text-xs text-red-700">{areaError}</p>}
          </form>
          <div
            className={`card h-72 overflow-hidden p-0 sm:h-80 lg:sticky lg:top-20 lg:block lg:h-[calc(100vh-7rem)] ${
              mobileView === 'map' ? 'block' : 'hidden'
            }`}
          >
            <NearbyMap places={mapPlaces} center={center} selectedId={selectedId} onSelect={select} />
          </div>
          {result.source === 'GOOGLE' && tab === 'results' && (
            <p className="mt-1 text-right text-[10px] text-slate-400">Place data from Google</p>
          )}
          {isOsmSource(result.source) && tab === 'results' && (
            <p className="mt-1 text-right text-[10px] text-slate-400">Place data © OpenStreetMap contributors</p>
          )}
        </div>

        <div className="min-w-0 space-y-4">
          <NearbyFilters
            filters={filters}
            onChange={updateFilters}
            maxRadiusKm={maxRadiusKm}
            locating={locating}
            onUseLocation={locateMe}
            locationNote={locationNote}
            ratingsUnavailable={isOsmSource(result.source)}
          />

          <div className="flex rounded-xl bg-slate-100 p-1" role="tablist" aria-label="Results or saved places">
            {tabButton('results', 'Results')}
            {tabButton('saved', `Saved${favorites.length ? ` (${favorites.length})` : ''}`)}
          </div>

          {actionError && <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{actionError}</p>}

          {tab === 'results' ? (
            <section aria-label="Nearby places" aria-busy={loading}>
              {isOsmSource(result.source) && !loading && (
                <p role="status" className="mb-3 rounded-lg bg-brand-50 px-3 py-2 text-xs font-semibold text-brand-800">
                  {result.notice || OSM_BANNER}
                </p>
              )}
              {result.source === 'NONE' && !loading && (
                <p role="status" className="mb-3 rounded-lg bg-sun-50 px-3 py-2 text-xs font-semibold text-sun-600">
                  {result.notice || 'Live place data is not available right now. Please try again in a minute.'}
                </p>
              )}
              {error && <p className="mb-3 rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}

              {loading ? (
                <div className="space-y-3">
                  <NearbyPlaceCardSkeleton />
                  <NearbyPlaceCardSkeleton />
                  <NearbyPlaceCardSkeleton />
                </div>
              ) : result.places.length === 0 ? (
                !error && (
                  <div className="flex flex-col items-center gap-2 rounded-xl border-2 border-dashed border-brand-100 px-4 py-10 text-center">
                    <span className="text-4xl" aria-hidden>
                      🗺️
                    </span>
                    <h3 className="text-base font-bold text-slate-800">No places found</h3>
                    <p className="max-w-xs text-sm text-slate-500">
                      {result.source === 'NONE'
                        ? 'No place data could be loaded. Please try again in a minute.'
                        : 'Try a bigger radius, another category or fewer filters. OpenStreetMap is community data, so some places may be missing.'}
                    </p>
                  </div>
                )
              ) : (
                <>
                  <p className="mb-2 text-xs text-slate-500">
                    {result.places.length} {result.places.length === 1 ? 'place' : 'places'} within {query.radiusKm} km
                  </p>
                  <ul className="space-y-3">
                    {result.places.map((p) => (
                      <li key={p.placeId}>
                        <NearbyPlaceCard
                          place={p}
                          selected={selectedId === p.placeId}
                          saved={savedIds.has(p.placeId)}
                          saving={busyId === p.placeId}
                          onSelect={select}
                          onToggleSave={toggleSave}
                        />
                      </li>
                    ))}
                  </ul>
                </>
              )}
            </section>
          ) : (
            <section aria-label="Saved places">
              <NearbySavedList
                favorites={favorites}
                loading={favLoading}
                error={favError}
                selectedId={selectedId}
                busyId={busyId}
                onSelect={select}
                onRemove={removeFavorite}
                onToggleSave={toggleSave}
              />
            </section>
          )}
        </div>
      </div>
    </div>
  );
}
