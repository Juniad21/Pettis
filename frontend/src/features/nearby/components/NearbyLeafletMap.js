// Map of places drawn with OpenStreetMap.
// Feature: Nearby Services.
'use client';

import 'leaflet/dist/leaflet.css';
import { useEffect, useRef } from 'react';
import { CircleMarker, MapContainer, Popup, TileLayer, useMap } from 'react-leaflet';
import { USER_MARKER_COLOR, categoryStyle, formatDistance } from '@/features/nearby/utils/nearbyFormat';

/** Keeps the view in step with the results and the selection, and with the container size. */
function MapController({ places, center, selectedId, markerRefs }) {
  const map = useMap();

  useEffect(() => {
    const el = map.getContainer();
    if (typeof ResizeObserver === 'undefined') return undefined;
    const ro = new ResizeObserver(() => map.invalidateSize());
    ro.observe(el);
    return () => ro.disconnect();
  }, [map]);

  useEffect(() => {
    const points = places
      .filter((p) => p.latitude != null && p.longitude != null)
      .map((p) => [p.latitude, p.longitude]);
    if (center) points.push([center.lat, center.lng]);
    if (points.length > 1) {
      map.fitBounds(points, { padding: [40, 40], maxZoom: 16 });
    } else if (center) {
      map.setView([center.lat, center.lng], 13);
    }
  }, [map, places, center]);

  useEffect(() => {
    const marker = selectedId ? markerRefs.current[selectedId] : null;
    if (!marker) {
      map.closePopup();
      return;
    }
    map.panTo(marker.getLatLng());
    marker.openPopup();
  }, [map, selectedId, markerRefs]);

  return null;
}

/** Leaflet + OpenStreetMap map, used when there is no Google browser key (no key needed). */
export default function NearbyLeafletMap({ places, center, selectedId, onSelect }) {
  const markerRefs = useRef({});
  const start = center || { lat: 23.8103, lng: 90.4125 };

  return (
    <MapContainer
      center={[start.lat, start.lng]}
      zoom={13}
      scrollWheelZoom
      className="h-full w-full"
      aria-label="Map of nearby pet services"
    >
      <TileLayer
        attribution={'&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'}
        url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
      />
      {center && (
        <CircleMarker
          center={[center.lat, center.lng]}
          radius={9}
          pathOptions={{ color: '#ffffff', weight: 3, fillColor: USER_MARKER_COLOR, fillOpacity: 1 }}
        >
          <Popup>Search centre</Popup>
        </CircleMarker>
      )}
      {places
        .filter((p) => p.latitude != null && p.longitude != null)
        .map((p) => {
          const selected = p.placeId === selectedId;
          return (
            <CircleMarker
              key={p.placeId}
              center={[p.latitude, p.longitude]}
              radius={selected ? 11 : 8}
              pathOptions={{
                color: selected ? '#0f172a' : '#ffffff',
                weight: 2,
                fillColor: categoryStyle(p.category).color,
                fillOpacity: 0.95,
              }}
              ref={(layer) => {
                if (layer) markerRefs.current[p.placeId] = layer;
                else delete markerRefs.current[p.placeId];
              }}
              eventHandlers={{ click: () => onSelect?.(p.placeId, 'map') }}
            >
              <Popup>
                <strong>{p.name}</strong>
                <br />
                {categoryStyle(p.category).label}
                {p.distanceKm != null && ` · ${formatDistance(p.distanceKm)}`}
                {p.address && (
                  <>
                    <br />
                    {p.address}
                  </>
                )}
              </Popup>
            </CircleMarker>
          );
        })}
      <MapController places={places} center={center} selectedId={selectedId} markerRefs={markerRefs} />
    </MapContainer>
  );
}
