/**
 * Links to share, such as a post. Set NEXT_PUBLIC_SITE_URL to the public address of the site; without it the address in
 * the browser is used. QR codes use pet.publicUrl from the server instead (SiteAddress.java).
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

/** Who can open a link: only this 'computer', phones on the same 'wifi', or 'everyone'. */
export function worksOn(url) {
  if (/^https?:\/\/(localhost|127\.)/i.test(url)) return 'computer';
  return /^https?:\/\/(10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)/.test(url) ? 'wifi' : 'everyone';
}
