// Topics, limits and form checks for communities.
// Feature: Communities.
// Communities, discussions and direct messages (Module 2, Mashia): labels, limits and small helpers.

import { formatDayTime, formatTime } from '@/lib/dateFormat';

export const TOPICS = [
  'DOGS',
  'CATS',
  'BIRDS',
  'SMALL_PETS',
  'FISH_AND_AQUARIUM',
  'EXOTIC',
  'ADOPTION_AND_RESCUE',
  'HEALTH_AND_NUTRITION',
  'TRAINING',
  'GENERAL',
];

export const TOPIC_META = {
  DOGS: { label: 'Dogs', icon: 'dog-full', className: 'bg-sun-50 text-sun-700' },
  CATS: { label: 'Cats', icon: 'cat-full', className: 'bg-orange-50 text-orange-700' },
  BIRDS: { label: 'Birds', icon: 'parrot', className: 'bg-info-50 text-info-700' },
  SMALL_PETS: { label: 'Small pets', icon: 'rabbit-full', className: 'bg-pink-50 text-pink-700' },
  FISH_AND_AQUARIUM: { label: 'Fish & aquarium', icon: 'tropical-fish', className: 'bg-cyan-50 text-cyan-700' },
  EXOTIC: { label: 'Exotic', icon: 'lizard', className: 'bg-lime-50 text-lime-700' },
  ADOPTION_AND_RESCUE: { label: 'Adoption & rescue', icon: 'home', className: 'bg-rose-50 text-rose-700' },
  HEALTH_AND_NUTRITION: { label: 'Health & nutrition', icon: 'stethoscope', className: 'bg-mint-100 text-brand-700' },
  TRAINING: { label: 'Training', icon: 'ball', className: 'bg-violet-50 text-violet-700' },
  GENERAL: { label: 'General', icon: 'paw', className: 'bg-slate-100 text-slate-700' },
};

export const ROLE_META = {
  OWNER: { label: 'Owner', className: 'bg-brand-700 text-white' },
  MODERATOR: { label: 'Moderator', className: 'bg-mint-100 text-brand-700' },
  MEMBER: { label: 'Member', className: 'bg-slate-100 text-slate-600' },
};

export const LIMITS = {
  name: 60,
  nameMin: 3,
  description: 500,
  threadTitle: 120,
  threadBody: 3000,
  reply: 2000,
  message: 1000,
  searchMin: 2,
};

/** Polling (no websockets). Paused while the browser tab is hidden. */
export const CHAT_POLL_MS = 5000;
export const LIST_POLL_MS = 20000;
export const UNREAD_POLL_MS = 30000;

/** Fired after messages are read or sent so the unread badge refreshes at once. */
export const MESSAGES_CHANGED_EVENT = 'pettis:messages-changed';

export function notifyMessagesChanged() {
  if (typeof window !== 'undefined') window.dispatchEvent(new Event(MESSAGES_CHANGED_EVENT));
}

export function topicMeta(topic) {
  return TOPIC_META[topic] || TOPIC_META.GENERAL;
}

export function initials(name) {
  const parts = (name || '?').trim().split(/\s+/);
  return ((parts[0]?.[0] || '?') + (parts.length > 1 ? parts[parts.length - 1][0] : '')).toUpperCase();
}

export function plural(n, word) {
  return `${n} ${word}${n === 1 ? '' : 's'}`;
}

/** Same rules as the backend, so most mistakes are shown before sending. */
export function validateCommunityForm(form) {
  const errors = {};
  const name = form.name.trim();
  if (!name) errors.name = 'Name is required';
  else if (name.length < LIMITS.nameMin || name.length > LIMITS.name)
    errors.name = `Name must be between ${LIMITS.nameMin} and ${LIMITS.name} characters`;
  else if (!/[a-z0-9]/i.test(name)) errors.name = 'Name must contain letters or numbers';
  if (!form.topic) errors.topic = 'Topic is required';
  if (form.description.length > LIMITS.description)
    errors.description = `Description must be at most ${LIMITS.description} characters`;
  return errors;
}

export function validateThreadForm(form) {
  const errors = {};
  const title = form.title.trim();
  if (!title) errors.title = 'Title is required';
  else if (title.length < 3 || title.length > LIMITS.threadTitle)
    errors.title = `Title must be between 3 and ${LIMITS.threadTitle} characters`;
  if (!form.body.trim()) errors.body = 'Write something to start the discussion';
  else if (form.body.length > LIMITS.threadBody) errors.body = `Text must be at most ${LIMITS.threadBody} characters`;
  return errors;
}

/** Short time for chat lists: "2:05 PM", or "Fri, 12 Dec, 2:05 PM" when not today. */
export function chatTime(iso) {
  if (!iso) return '';
  return new Date(iso).toDateString() === new Date().toDateString() ? formatTime(iso) : formatDayTime(iso);
}
