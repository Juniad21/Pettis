/** Links into Google Maps. They need no key and open the maps app on a phone. */
export function hasCoords(lat, lng) {
  if (lat === null || lat === undefined || lat === '' || lng === null || lng === undefined || lng === '') return false;
  return Number.isFinite(Number(lat)) && Number.isFinite(Number(lng));
}

/** Opens the exact spot, or searches for the address when there are no coordinates. '' when neither is known. */
export function mapHref(lat, lng, address) {
  if (hasCoords(lat, lng)) return `https://www.google.com/maps?q=${Number(lat)},${Number(lng)}`;
  return address ? `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(address)}` : '';
}
