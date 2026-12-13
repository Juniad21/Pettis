// Pet Posts and Interactions (Module 2, Pronoy): limits, labels, file checks and the media upload.
import { API_URL, ApiError, clearToken, getToken } from '@/lib/api';

export const POSTS_API = '/api/pet-posts';

export const SPECIES = ['Dog', 'Cat', 'Bird', 'Rabbit', 'Fish', 'Other'];

export const SPECIES_META = {
  dog: { icon: '🐕', className: 'bg-amber-50 text-amber-700' },
  cat: { icon: '🐈', className: 'bg-orange-50 text-orange-700' },
  bird: { icon: '🦜', className: 'bg-sky-50 text-sky-700' },
  rabbit: { icon: '🐇', className: 'bg-pink-50 text-pink-700' },
  fish: { icon: '🐠', className: 'bg-cyan-50 text-cyan-700' },
};

export function speciesMeta(species) {
  return SPECIES_META[(species || '').toLowerCase()] || { icon: '🐾', className: 'bg-slate-100 text-slate-700' };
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
  imageBytes: 5 * 1024 * 1024,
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
    if (file.size > LIMITS.imageBytes) return { error: `${file.name} is ${formatBytes(file.size)}. Photos can be up to 5 MB.` };
    return { type: 'IMAGE' };
  }
  if (VIDEO_TYPES.includes(type)) {
    if (file.size > LIMITS.videoBytes) return { error: `${file.name} is ${formatBytes(file.size)}. Videos can be up to 25 MB.` };
    return { type: 'VIDEO' };
  }
  return { error: `${file.name} is not supported. Use JPG, PNG or WEBP photos, or MP4 or WEBM videos.` };
}

/**
 * Uploads one file as the raw request body (so videos are not limited by the server's 5 MB multipart limit) and
 * reports progress. Resolves to {type, url, publicId, contentType, size}; rejects with ApiError.
 */
export function uploadPostMedia(file, onProgress) {
  return new Promise((resolve, reject) => {
    const xhr = new XMLHttpRequest();
    xhr.open('POST', `${API_URL}${POSTS_API}/media?filename=${encodeURIComponent(file.name)}`);
    const token = getToken();
    if (token) xhr.setRequestHeader('Authorization', `Bearer ${token}`);
    xhr.setRequestHeader('Content-Type', file.type);
    xhr.upload.onprogress = (e) => {
      if (e.lengthComputable && onProgress) onProgress(Math.round((e.loaded / e.total) * 100));
    };
    xhr.onerror = () => reject(new ApiError('Cannot reach the server. Is the backend running?', 0));
    xhr.onload = () => {
      let data = null;
      try {
        data = xhr.responseText ? JSON.parse(xhr.responseText) : null;
      } catch {
        data = null;
      }
      if (xhr.status === 401 && token) {
        clearToken();
        window.location.href = '/login';
      }
      if (xhr.status >= 200 && xhr.status < 300) resolve(data);
      else reject(new ApiError(data?.message || `Upload failed (${xhr.status})`, xhr.status, data?.fieldErrors || {}));
    };
    xhr.send(file);
  });
}

export function initial(name) {
  return (name || '?').trim().charAt(0).toUpperCase() || '?';
}

export function postUrl(id) {
  if (typeof window === 'undefined') return `/posts/${id}`;
  return `${window.location.origin}/posts/${id}`;
}
