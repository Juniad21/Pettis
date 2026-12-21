// Map of places drawn with Google Maps.
// Feature: Nearby Services.
'use client';

import { useEffect, useRef, useState } from 'react';
import { loadGoogleMaps, onGoogleMapsAuthFailure } from '@/features/nearby/external/nearbyGoogleMaps';
import { USER_MARKER_COLOR, categoryStyle, formatDistance } from '@/features/nearby/utils/nearbyFormat';

/** Builds the info window content with text nodes only (no HTML from Google is ever rendered). */
function infoContent(place) {
  const box = document.createElement('div');
  box.style.maxWidth = '220px';
  const title = document.createElement('strong');
  title.textContent = place.name;
  box.appendChild(title);
  const lines = [categoryStyle(place.category).label, formatDistance(place.distanceKm), place.address].filter(Boolean);
  lines.forEach((text) => {
    const p = document.createElement('div');
    p.style.fontSize = '12px';
    p.style.marginTop = '2px';
    p.textContent = text;
    box.appendChild(p);
  });
  return box;
}

/** Google Maps JavaScript API map (browser key only). Calls onFail(reason) if it cannot be used. */
export default function NearbyGoogleMap({ apiKey, places, center, selectedId, onSelect, onFail }) {
  const divRef = useRef(null);
  const mapRef = useRef(null);
  const infoRef = useRef(null);
  const markersRef = useRef(new Map());
  const userMarkerRef = useRef(null);
  const onSelectRef = useRef(onSelect);
  const [ready, setReady] = useState(false);

  useEffect(() => {
    onSelectRef.current = onSelect;
  }, [onSelect]);

  // Load the script and create the map once
  useEffect(() => {
    let cancelled = false;
    const off = onGoogleMapsAuthFailure(() => onFail('Google Maps rejected the browser key.'));
    loadGoogleMaps(apiKey)
      .then((google) => {
        if (cancelled || !divRef.current) return;
        mapRef.current = new google.maps.Map(divRef.current, {
          center,
          zoom: 13,
          mapTypeControl: false,
          streetViewControl: false,
          fullscreenControl: false,
          clickableIcons: false,
        });
        infoRef.current = new google.maps.InfoWindow();
        setReady(true);
      })
      .catch(() => {
        if (!cancelled) onFail('Google Maps could not be loaded.');
      });
    return () => {
      cancelled = true;
      off();
    };
    // center is only the starting view; later changes are handled below
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [apiKey, onFail]);

  // Markers for the places and the user, then fit the view
  useEffect(() => {
    const map = mapRef.current;
    const google = typeof window !== 'undefined' ? window.google : null;
    if (!ready || !map || !google) return;

    markersRef.current.forEach((m) => m.setMap(null));
    markersRef.current = new Map();
    const bounds = new google.maps.LatLngBounds();

    if (userMarkerRef.current) userMarkerRef.current.setMap(null);
    if (center) {
      userMarkerRef.current = new google.maps.Marker({
        map,
        position: center,
        title: 'Search centre',
        zIndex: 1000,
        icon: {
          path: google.maps.SymbolPath.CIRCLE,
          scale: 9,
          fillColor: USER_MARKER_COLOR,
          fillOpacity: 1,
          strokeColor: '#ffffff',
          strokeWeight: 3,
        },
      });
      bounds.extend(center);
    }

    places.forEach((p) => {
      if (p.latitude == null || p.longitude == null) return;
      const position = { lat: p.latitude, lng: p.longitude };
      const marker = new google.maps.Marker({
        map,
        position,
        title: p.name,
        icon: {
          path: google.maps.SymbolPath.BACKWARD_CLOSED_ARROW,
          scale: 6,
          fillColor: categoryStyle(p.category).color,
          fillOpacity: 1,
          strokeColor: '#ffffff',
          strokeWeight: 2,
        },
      });
      marker.addListener('click', () => onSelectRef.current?.(p.placeId, 'map'));
      markersRef.current.set(p.placeId, marker);
      bounds.extend(position);
    });

    if (markersRef.current.size > 0) {
      map.fitBounds(bounds, 48);
    } else if (center) {
      map.setCenter(center);
      map.setZoom(13);
    }
  }, [ready, places, center]);

  // Highlight the selected place: pan to it and open its info window
  useEffect(() => {
    const map = mapRef.current;
    if (!ready || !map || !infoRef.current) return;
    const marker = selectedId ? markersRef.current.get(selectedId) : null;
    const place = places.find((p) => p.placeId === selectedId);
    if (!marker || !place) {
      infoRef.current.close();
      return;
    }
    map.panTo(marker.getPosition());
    infoRef.current.setContent(infoContent(place));
    infoRef.current.open({ map, anchor: marker });
  }, [ready, selectedId, places]);

  return <div ref={divRef} className="h-full w-full" aria-label="Map of nearby pet services" role="region" />;
}
