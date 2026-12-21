// Map to choose the place.
// Feature: Emergency SOS.
'use client';

import 'leaflet/dist/leaflet.css';
import { useEffect } from 'react';
import { CircleMarker, MapContainer, TileLayer, useMap, useMapEvents } from 'react-leaflet';

const DHAKA = { lat: 23.8103, lng: 90.4125 };

/** Keeps the view on the pin and the map sized to its container. */
function Follow({ point }) {
  const map = useMap();
  useEffect(() => {
    if (typeof ResizeObserver === 'undefined') return undefined;
    const ro = new ResizeObserver(() => map.invalidateSize());
    ro.observe(map.getContainer());
    return () => ro.disconnect();
  }, [map]);
  useEffect(() => {
    if (point) map.setView([point.lat, point.lng], Math.max(map.getZoom(), 15));
  }, [map, point]);
  return null;
}

function ClickToMove({ onPick }) {
  useMapEvents({ click: (e) => onPick?.({ lat: e.latlng.lat, lng: e.latlng.lng }) });
  return null;
}

/**
 * Leaflet + OpenStreetMap (no key), loaded the same way as the Nearby map. A circle marker avoids Leaflet's
 * default icon images. `point` is {lat, lng} or null; `onPick` makes the map clickable.
 */
export default function SosLocationMap({ point, onPick, label = 'Incident location' }) {
  const start = point || DHAKA;
  return (
    <MapContainer
      center={[start.lat, start.lng]}
      zoom={point ? 15 : 12}
      scrollWheelZoom={false}
      className="h-full w-full"
      aria-label={label}
    >
      <TileLayer
        attribution={'&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'}
        url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
      />
      {point && (
        <CircleMarker
          center={[point.lat, point.lng]}
          radius={10}
          pathOptions={{ color: '#ffffff', weight: 3, fillColor: '#dc2626', fillOpacity: 1 }}
        />
      )}
      {onPick && <ClickToMove onPick={onPick} />}
      <Follow point={point} />
    </MapContainer>
  );
}
