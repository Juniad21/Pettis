// Limits and small helpers for chat.
// Feature: Messages and group chat.
/** Shared constants and small helpers for the messenger (direct messages and community group chats). */

import { formatDay, formatTime } from '@/lib/dateFormat';
import { PHOTO_MAX_MB, PHOTO_TYPES } from '@/lib/media';

// People really type these into a message, so they stay characters. They are written as codes here and shown as
// images by <Emoji name={character} />. REACTIONS must match ChatSupport.REACTIONS on the server.
const chars = (codes) => codes.split(' ').map((code) => code.split('_').map((c) => String.fromCodePoint(parseInt(c, 16))).join(''));

export const REACTIONS = chars('1f44d 2764_fe0f 1f602 1f62e 1f622 1f43e');

export const EMOJI = chars(
  '1f600 1f604 1f602 1f970 1f60d 1f60a 1f609 1f60e 1f914 1f62e 1f622 1f62d 1f621 1f973 1f634 1f917 ' +
    '1f44d 1f44f 1f64f 1f4aa 1f44b 1f64c 2764_fe0f 1f49a 1f499 1f49b 2728 1f389 1f525 2b50 2705 2753 ' +
    '1f436 1f431 1f430 1f439 1f426 1f99c 1f420 1f422 1f43e 1f9b4 1f41f 1f955 1f33f 2600_fe0f 1f327_fe0f 1f3e5'
);

export const MEDIA = {
  image: { types: PHOTO_TYPES, maxBytes: PHOTO_MAX_MB * 1024 * 1024, label: `JPG, PNG or WEBP up to ${PHOTO_MAX_MB} MB` },
  video: { types: ['video/mp4', 'video/webm'], maxBytes: 25 * 1024 * 1024, label: 'MP4 or WEBM up to 25 MB' },
};

export const MESSAGE_MAX = 1000;

/** 'IMAGE', 'VIDEO' or an error message for a picked file. */
export function checkFile(file) {
  if (!file) return { error: 'No file' };
  if (MEDIA.image.types.includes(file.type)) {
    return file.size > MEDIA.image.maxBytes ? { error: `Photos can be up to ${PHOTO_MAX_MB} MB.` } : { type: 'IMAGE' };
  }
  if (MEDIA.video.types.includes(file.type)) {
    return file.size > MEDIA.video.maxBytes ? { error: 'Videos can be up to 25 MB.' } : { type: 'VIDEO' };
  }
  return { error: `Only ${MEDIA.image.label}, or ${MEDIA.video.label}.` };
}

export function dayKey(iso) {
  return new Date(iso).toDateString();
}

/** "Today", "Yesterday" or "Mon, 8 Dec". */
export function dayLabel(iso) {
  const d = new Date(iso);
  const today = new Date();
  const yesterday = new Date();
  yesterday.setDate(today.getDate() - 1);
  if (d.toDateString() === today.toDateString()) return 'Today';
  if (d.toDateString() === yesterday.toDateString()) return 'Yesterday';
  return formatDay(iso);
}

export function timeOnly(iso) {
  return formatTime(iso);
}

/** Consecutive messages from one sender within 5 minutes are drawn as one group. */
export function sameGroup(a, b) {
  if (!a || !b) return false;
  const sa = a.sender?.id ?? (a.mine ? 'me' : null);
  const sb = b.sender?.id ?? (b.mine ? 'me' : null);
  if (sa !== sb || dayKey(a.createdAt) !== dayKey(b.createdAt)) return false;
  return Math.abs(new Date(b.createdAt) - new Date(a.createdAt)) < 5 * 60 * 1000;
}

/** One line for reply bars and lists. */
export function previewOf(m) {
  if (!m) return '';
  if (m.deleted) return 'This message was removed';
  const type = m.messageType || 'TEXT';
  if (type === 'STICKER') return 'Sticker';
  if (type === 'IMAGE') return m.body ? `Photo: ${m.body}` : 'Photo';
  if (type === 'VIDEO') return m.body ? `Video: ${m.body}` : 'Video';
  return m.body;
}

/** Adds or replaces messages by id, keeping pending ones last and everything in id order. */
export function mergeMessages(list, incoming) {
  const byId = new Map(list.filter((m) => !m.pending).map((m) => [m.id, m]));
  incoming.forEach((m) => byId.set(m.id, { ...byId.get(m.id), ...m }));
  const real = [...byId.values()].sort((a, b) => a.id - b.id);
  return [...real, ...list.filter((m) => m.pending)];
}
