// Builds the call, text and WhatsApp links for a finder.
// Feature: Lost and Found.
// QR scan + Lost & Found link: pure helpers for the finder's quick actions on the public QR page.
// No imports, so `node --test frontend/tests` can check them without a browser or a bundler.

export const DEFAULT_FOUND_MESSAGE = 'I found your pet. My location is attached.';

function isCoord(n) {
  return typeof n === 'number' && Number.isFinite(n);
}

/** Plain https://www.google.com/maps?q=<lat>,<lng> link, or '' without valid coordinates. */
export function plainMapsLink(lat, lng) {
  if (!isCoord(lat) || !isCoord(lng) || Math.abs(lat) > 90 || Math.abs(lng) > 180) return '';
  return `https://www.google.com/maps?q=${Number(lat.toFixed(6))},${Number(lng.toFixed(6))}`;
}

/** Only the digits of a phone number. */
export function phoneDigits(phone) {
  return String(phone || '').replace(/\D/g, '');
}

/** True for "+880 1712-345345" style numbers (international format, 8 to 15 digits). */
export function isInternationalPhone(phone) {
  const p = String(phone || '').trim();
  const digits = phoneDigits(p);
  return p.startsWith('+') && digits.length >= 8 && digits.length <= 15;
}

/** tel: link keeping a leading + and the digits, or '' when there is no number. */
export function telLink(phone) {
  const p = String(phone || '').trim();
  const digits = phoneDigits(p);
  if (!digits) return '';
  return `tel:${p.startsWith('+') ? '+' : ''}${digits}`;
}

/** "Hi, I found Bruno. I'm here: https://www.google.com/maps?q=..." (the link only when coords are known). */
export function finderMessage(petName, coords) {
  const name = String(petName || '').trim() || 'your pet';
  const link = coords ? plainMapsLink(coords.lat, coords.lng) : '';
  return link ? `Hi, I found ${name}. I'm here: ${link}` : `Hi, I found ${name}.`;
}

/**
 * sms: link with a prefilled, URL-encoded body. "?&body=" works on both Android and iOS.
 * '' when there is no phone number.
 */
export function smsLink(phone, text) {
  const tel = telLink(phone);
  if (!tel) return '';
  return `sms:${tel.slice(4)}?&body=${encodeURIComponent(text || '')}`;
}

/**
 * https://wa.me/<digits>?text=<encoded> only for international numbers (starting with +).
 * For a local number we do not guess the country code: '' hides the button.
 */
export function whatsAppLink(phone, text) {
  if (!isInternationalPhone(phone)) return '';
  return `https://wa.me/${phoneDigits(phone)}?text=${encodeURIComponent(text || '')}`;
}

/**
 * The one-tap "Send my location to the owner" flow.
 * getPosition() resolves {lat, lng} or rejects (denied, unavailable, timeout); send(coords) posts the sighting.
 * Returns { outcome: 'sent' | 'form' | 'limited' | 'error', coords?, error? }:
 *  - 'form' when location could not be read: the caller opens the message form instead;
 *  - 'limited' for a 429, 'error' for any other failure (the caller opens the form with the coords kept).
 * Never throws.
 */
export async function oneTapLocation({ getPosition, send }) {
  let coords;
  try {
    coords = await getPosition();
  } catch {
    return { outcome: 'form' };
  }
  if (!coords || !isCoord(coords.lat) || !isCoord(coords.lng)) return { outcome: 'form' };
  try {
    await send(coords);
    return { outcome: 'sent', coords };
  } catch (error) {
    return { outcome: error && error.status === 429 ? 'limited' : 'error', coords, error };
  }
}
