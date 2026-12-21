import { API_URL } from '@/lib/api';

/**
 * Photos. mediaUrl() turns whatever the database holds into an address this browser can load:
 *  - a file of our own uploads folder (a relative path, or a full link made with an old or local address) is loaded
 *    through the backend address this browser uses;
 *  - Cloudinary and other full links stay as they are; an empty value stays empty (SafeImage shows a placeholder).
 */
const OWN_UPLOAD = /^(?:(https?:\/\/[^/]+))?\/?uploads\/([^?#]+)/i;
const TEMPORARY_HOST =
  /^https?:\/\/(localhost|127\.0\.0\.1|10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.|[^/]*\.(trycloudflare\.com|ngrok(-free)?\.(app|io|dev)))/i;

export function mediaUrl(path) {
  if (!path || typeof path !== 'string') return '';
  const value = path.trim();
  if (/^(blob:|data:)/i.test(value)) return value;
  const own = value.match(OWN_UPLOAD);
  if (own && (!own[1] || own[1] === API_URL || TEMPORARY_HOST.test(own[1]))) return `${API_URL}/uploads/${own[2]}`;
  if (/^https?:\/\//i.test(value)) return value;
  if (value.startsWith('//')) return `https:${value}`;
  return `${API_URL}${value.startsWith('/') ? '' : '/'}${value}`;
}

export const PHOTO_TYPES = ['image/jpeg', 'image/png', 'image/webp'];
export const PHOTO_ACCEPT = PHOTO_TYPES.join(',');
export const PHOTO_MAX_MB = 8;
export const PHOTO_HINT = `JPG, PNG or WEBP, up to ${PHOTO_MAX_MB} MB.`;

/** Why a chosen photo cannot be used, or '' when it is fine. */
export function photoProblem(file) {
  if (!file) return 'Please choose a photo.';
  if (!PHOTO_TYPES.includes(file.type)) return 'Please choose a JPG, PNG or WEBP photo.';
  if (file.size > PHOTO_MAX_MB * 1024 * 1024) return `This photo is too large. Photos can be up to ${PHOTO_MAX_MB} MB.`;
  return '';
}

const SPECIES_EMOJI = {
  dog: 'dog', puppy: 'dog', cat: 'cat', kitten: 'cat', rabbit: 'rabbit', bird: 'bird', parrot: 'parrot',
  fish: 'fish', hamster: 'hamster', turtle: 'turtle',
};

/** The Emoji name for a species ("Dog", "CAT"...), the paw when we have no picture for it. */
export function speciesEmoji(species) {
  return SPECIES_EMOJI[String(species || '').trim().toLowerCase()] || 'paw';
}
