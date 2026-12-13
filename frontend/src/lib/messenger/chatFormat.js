/** Shared constants and small helpers for the messenger (DMs and community group chats). */

export const REACTIONS = ['👍', '❤️', '😂', '😮', '😢', '🐾'];

export const EMOJI = [
  '😀', '😄', '😂', '🥰', '😍', '😊', '😉', '😎', '🤔', '😮', '😢', '😭', '😡', '🥳', '😴', '🤗',
  '👍', '👏', '🙏', '💪', '👋', '🙌', '❤️', '💚', '💙', '💛', '✨', '🎉', '🔥', '⭐', '✅', '❓',
  '🐶', '🐱', '🐰', '🐹', '🐦', '🦜', '🐠', '🐢', '🐾', '🦴', '🐟', '🥕', '🌿', '☀️', '🌧️', '🏥',
];

export const MEDIA = {
  image: { types: ['image/jpeg', 'image/png', 'image/webp'], maxBytes: 5 * 1024 * 1024, label: 'JPG, PNG or WEBP up to 5 MB' },
  video: { types: ['video/mp4', 'video/webm'], maxBytes: 25 * 1024 * 1024, label: 'MP4 or WEBM up to 25 MB' },
};

export const MESSAGE_MAX = 1000;

/** 'IMAGE', 'VIDEO' or an error message for a picked file. */
export function checkFile(file) {
  if (!file) return { error: 'No file' };
  if (MEDIA.image.types.includes(file.type)) {
    return file.size > MEDIA.image.maxBytes ? { error: 'Photos can be up to 5 MB.' } : { type: 'IMAGE' };
  }
  if (MEDIA.video.types.includes(file.type)) {
    return file.size > MEDIA.video.maxBytes ? { error: 'Videos can be up to 25 MB.' } : { type: 'VIDEO' };
  }
  return { error: `Only ${MEDIA.image.label}, or ${MEDIA.video.label}.` };
}

export function dayKey(iso) {
  return new Date(iso).toDateString();
}

/** "Today", "Yesterday" or "Mon 8 Dec". */
export function dayLabel(iso) {
  const d = new Date(iso);
  const today = new Date();
  const yesterday = new Date();
  yesterday.setDate(today.getDate() - 1);
  if (d.toDateString() === today.toDateString()) return 'Today';
  if (d.toDateString() === yesterday.toDateString()) return 'Yesterday';
  return d.toLocaleDateString([], { weekday: 'short', day: 'numeric', month: 'short' });
}

export function timeOnly(iso) {
  return iso ? new Date(iso).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }) : '';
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
  if (type === 'IMAGE') return m.body ? `📷 ${m.body}` : '📷 Photo';
  if (type === 'VIDEO') return m.body ? `🎬 ${m.body}` : '🎬 Video';
  return m.body;
}

/** Adds or replaces messages by id, keeping pending ones last and everything in id order. */
export function mergeMessages(list, incoming) {
  const byId = new Map(list.filter((m) => !m.pending).map((m) => [m.id, m]));
  incoming.forEach((m) => byId.set(m.id, { ...byId.get(m.id), ...m }));
  const real = [...byId.values()].sort((a, b) => a.id - b.id);
  return [...real, ...list.filter((m) => m.pending)];
}
