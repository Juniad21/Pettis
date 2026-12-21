// Limits, labels and file checks for posts.
// Feature: Pet Posts.
// Pet Posts and Interactions (Module 2, Pronoy): limits, labels, file checks and the media upload.

import { siteUrl } from '@/lib/siteUrl';

export const POSTS_API = '/api/pet-posts';

export const SPECIES = ['Dog', 'Cat', 'Bird', 'Rabbit', 'Fish', 'Other'];

export const SPECIES_META = {
  dog: { icon: 'dog-full', className: 'bg-sun-50 text-sun-700' },
  cat: { icon: 'cat-full', className: 'bg-orange-50 text-orange-700' },
  bird: { icon: 'parrot', className: 'bg-info-50 text-info-700' },
  rabbit: { icon: 'rabbit-full', className: 'bg-pink-50 text-pink-700' },
  fish: { icon: 'tropical-fish', className: 'bg-cyan-50 text-cyan-700' },
};

export function speciesMeta(species) {
  return SPECIES_META[(species || '').toLowerCase()] || { icon: 'paw', className: 'bg-slate-100 text-slate-700' };
}

export const LIMITS = {
  caption: 2000,
  captionWithoutMedia: 10,
  comment: 500,
  reportNote: 300,
  tags: 5,
  tagLength: 24,
  media: 6,
  videos: 1,
  imageBytes: 8 * 1024 * 1024,
  videoBytes: 25 * 1024 * 1024,
};

export const IMAGE_TYPES = ['image/jpeg', 'image/png', 'image/webp'];
export const VIDEO_TYPES = ['video/mp4', 'video/webm'];
export const ACCEPT = [...IMAGE_TYPES, ...VIDEO_TYPES].join(',');

export const REPORT_REASONS = [
  { value: 'SPAM', label: 'Spam', hint: 'Advertising, repeated or unrelated content' },
  { value: 'INAPPROPRIATE', label: 'Inappropriate', hint: 'Offensive, violent or upsetting content' },
  { value: 'MISLEADING', label: 'Misleading', hint: 'False information or a scam' },
  { value: 'OTHER', label: 'Something else', hint: 'Tell us more in the note' },
];

export const PAGE_SIZE = 12;
export const COMMENT_PAGE_SIZE = 20;

const TAG_RE = /^[a-z0-9][a-z0-9-]{0,23}$/;

/** "#Puppy " -> "puppy"; null when the tag is not allowed (same rule as the server). */
export function normaliseTag(raw) {
  const t = (raw || '').trim().toLowerCase().replace(/^#+/, '');
  return TAG_RE.test(t) ? t : null;
}

export function formatBytes(n) {
  if (n >= 1024 * 1024) return `${(n / (1024 * 1024)).toFixed(1)} MB`;
  return `${Math.max(1, Math.round(n / 1024))} KB`;
}

/** 'IMAGE', 'VIDEO' or an error message for a chosen file (checked again on the server). */
export function checkFile(file) {
  const type = (file.type || '').toLowerCase();
  if (IMAGE_TYPES.includes(type)) {
    if (file.size > LIMITS.imageBytes) return { error: `${file.name} is ${formatBytes(file.size)}. Photos can be up to 8 MB.` };
    return { type: 'IMAGE' };
  }
  if (VIDEO_TYPES.includes(type)) {
    if (file.size > LIMITS.videoBytes) return { error: `${file.name} is ${formatBytes(file.size)}. Videos can be up to 25 MB.` };
    return { type: 'VIDEO' };
  }
  return { error: `${file.name} is not supported. Use JPG, PNG or WEBP photos, or MP4 or WEBM videos.` };
}

export function initial(name) {
  return (name || '?').trim().charAt(0).toUpperCase() || '?';
}

export function postUrl(id) {
  return siteUrl(`/posts/${id}`);
}
