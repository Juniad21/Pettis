// Finds who to message from a booking notification.
// Feature: Services and Bookings.

import { api } from '@/lib/api';

export function isBookingNotification(n) {
  return n.type === 'BOOKING_REQUEST' || n.type === 'BOOKING_UPDATE';
}

/**
 * The user id of the person a booking notification is about, or null when it cannot be told for sure.
 * New notifications carry the booking id in their link. Older ones do not, so those are matched by their text, and
 * only when every matching booking is with the same person.
 */
export async function findBookingContact(n) {
  const bookingId = n.link?.match(/[?&]booking=(\d+)/)?.[1];
  if (bookingId) return (await api(`/api/bookings/${bookingId}`)).otherUserId;

  const { items } = await api('/api/bookings?size=50');
  const people = new Set(
    items
      .filter((b) => {
        const sender = b.myRole === 'PROVIDER' ? b.ownerName.split(' ')[0] : b.provider.businessName;
        return n.body?.startsWith(`${sender} `) && n.body.includes(` ${b.offering.name} for ${b.pet.name}`);
      })
      .map((b) => b.otherUserId)
  );
  return people.size === 1 ? [...people][0] : null;
}
