// Finds the place on the map for a typed area name (OpenStreetMap).
// Feature: Nearby Services.
/**
 * Turns a typed area ("Dhanmondi 27", "Uttara sector 7") into a map centre with OpenStreetMap Nominatim, limited to
 * Bangladesh. Called only when the user submits the search (Nominatim allows about one request a second).
 */
export async function geocodeArea(text) {
  const q = String(text || '').trim();
  if (!q) return null;
  const url = `https://nominatim.openstreetmap.org/search?format=jsonv2&limit=1&countrycodes=bd&q=${encodeURIComponent(q)}`;
  // ===== IMPORTANT: external call to OpenStreetMap =====
  const res = await fetch(url, { headers: { Accept: 'application/json' } });
  if (!res.ok) throw new Error('Area search is not available right now.');
  const list = await res.json();
  if (!Array.isArray(list) || list.length === 0) return null;
  const lat = Number(list[0].lat);
  const lng = Number(list[0].lon);
  if (!Number.isFinite(lat) || !Number.isFinite(lng)) return null;
  return { lat: Math.round(lat * 1e5) / 1e5, lng: Math.round(lng * 1e5) / 1e5, label: String(list[0].display_name || q) };
}
