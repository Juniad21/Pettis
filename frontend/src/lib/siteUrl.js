/**
 * The one helper for links other people open (QR codes, shared reports, the pet page). Set NEXT_PUBLIC_SITE_URL to the
 * public address of the site; without it the address in the browser is used.
 */
const CONFIGURED = (process.env.NEXT_PUBLIC_SITE_URL || '').trim().replace(/\/+$/, '');

export function siteBase() {
  if (CONFIGURED) return CONFIGURED;
  return typeof window === 'undefined' ? '' : window.location.origin;
}

/** Absolute link to a page of the app, for example siteUrl('/lost-found/12'). */
export function siteUrl(path = '/') {
  return `${siteBase()}${path.startsWith('/') ? path : `/${path}`}`;
}

/** The page a finder sees. The QR code holds this same address. */
export function petPageUrl(tagCode) {
  return siteUrl(`/pet/${tagCode}`);
}

/** True when a link only works on this computer, so a phone cannot open it. */
export function isLocalOnly(url) {
  return /^https?:\/\/(localhost|127\.0\.0\.1|\[::1\])(:|\/|$)/i.test(url || '');
}
