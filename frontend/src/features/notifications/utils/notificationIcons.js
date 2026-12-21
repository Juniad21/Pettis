// Picture name for each kind of notification.
// Feature: Notifications.
/** Emoji name for every kind of notification. Used by the bell and the notifications page. */
const ICONS = {
  MESSAGE: 'chat',
  COMMUNITY_MESSAGE: 'people',
  MENTION: 'megaphone',
  NEW_REPLY: 'reply',
  MEMBER_JOINED: 'wave',
  CONSULTATION_REQUEST: 'stethoscope',
  CONSULTATION_UPDATE: 'stethoscope',
  CONSULTATION_MESSAGE: 'stethoscope',
  ADOPTION_REQUEST: 'home',
  ADOPTION_UPDATE: 'home',
  BOOKING_REQUEST: 'calendar',
  BOOKING_UPDATE: 'calendar',
  TRANSPORT_REQUEST: 'van',
  TRANSPORT_UPDATE: 'van',
  ORDER_UPDATE: 'box',
  REFILL_DUE: 'repeat',
  BADGE_EARNED: 'trophy',
  BLOOD_REQUEST: 'drop-of-blood',
  BLOOD_RESPONSE: 'drop-of-blood',
  RESCUE_UPDATE: 'ambulance',
  FOSTER_UPDATE: 'house',
  PET_SCAN_ACCESS: 'shield',
  PET_SCANNED: 'camera',
  SOS_UPDATE: 'siren',
  LOST_FOUND_UPDATE: 'search',
  POST_ACTIVITY: 'heart',
  WELCOME: 'party',
};

export function notificationIcon(type) {
  return ICONS[type] || 'bell';
}
