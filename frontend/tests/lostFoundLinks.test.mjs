// QR scan + Lost & Found link: checks for the finder quick-action helpers.
// Run with: node --test frontend/tests   (Node 22+, no extra packages)
import assert from 'node:assert/strict';
import test from 'node:test';
import {
  DEFAULT_FOUND_MESSAGE,
  finderMessage,
  isInternationalPhone,
  oneTapLocation,
  plainMapsLink,
  smsLink,
  telLink,
  whatsAppLink,
} from '../src/features/lostfound/utils/lostFoundLinks.js';

test('WhatsApp link only for international numbers (starting with +)', () => {
  const text = "Hi, I found Bruno. I'm here: https://www.google.com/maps?q=23.81,90.41";
  assert.equal(
    whatsAppLink('+880 1712-345345', text),
    `https://wa.me/8801712345345?text=${encodeURIComponent(text)}`,
  );
  assert.equal(whatsAppLink('01712345345', text), '', 'local number: no country code guessed');
  assert.equal(whatsAppLink('880 1712 345345', text), '');
  assert.equal(whatsAppLink('+12', text), '', 'too short');
  assert.equal(whatsAppLink('', text), '');
  assert.equal(isInternationalPhone(' +44 20 7946 0958 '), true);
});

test('sms link encodes the prefilled message', () => {
  const msg = finderMessage('Bruno & Co', { lat: 23.81, lng: 90.41 });
  assert.equal(msg, "Hi, I found Bruno & Co. I'm here: https://www.google.com/maps?q=23.81,90.41");
  const href = smsLink('+880 1712-345345', msg);
  assert.ok(href.startsWith('sms:+8801712345345?&body='), href);
  const body = href.split('&body=')[1];
  assert.ok(!/[ &?#]/.test(body), `unencoded characters in ${body}`);
  assert.equal(decodeURIComponent(body), msg);
  assert.equal(smsLink('', msg), '', 'no phone, no link');
});

test('message has the maps link only when location is known', () => {
  assert.equal(finderMessage('Bruno', null), 'Hi, I found Bruno.');
  assert.equal(finderMessage('Bruno', { lat: NaN, lng: 1 }), 'Hi, I found Bruno.');
  assert.equal(finderMessage('', null), 'Hi, I found your pet.');
  assert.equal(plainMapsLink(23.8103456789, 90.4125), 'https://www.google.com/maps?q=23.810346,90.4125');
  assert.equal(plainMapsLink(95, 10), '');
  assert.equal(plainMapsLink(undefined, 10), '');
  assert.equal(telLink('+880 1712-345345'), 'tel:+8801712345345');
  assert.equal(telLink(''), '');
});

test('one-tap location: denied location falls back to the form and sends nothing', async () => {
  let sent = 0;
  const result = await oneTapLocation({
    getPosition: async () => {
      throw new Error('Location permission was denied.');
    },
    send: async () => {
      sent++;
    },
  });
  assert.deepEqual(result, { outcome: 'form' });
  assert.equal(sent, 0);
});

test('one-tap location: allowed location sends the default message coordinates', async () => {
  const posted = [];
  const result = await oneTapLocation({
    getPosition: async () => ({ lat: 23.81, lng: 90.41 }),
    send: async (c) => posted.push({ message: DEFAULT_FOUND_MESSAGE, latitude: c.lat, longitude: c.lng }),
  });
  assert.equal(result.outcome, 'sent');
  assert.deepEqual(posted, [{ message: 'I found your pet. My location is attached.', latitude: 23.81, longitude: 90.41 }]);
});

test('one-tap location: a 429 or a server error never throws', async () => {
  const limited = await oneTapLocation({
    getPosition: async () => ({ lat: 1, lng: 2 }),
    send: async () => {
      throw Object.assign(new Error('Too many'), { status: 429 });
    },
  });
  assert.equal(limited.outcome, 'limited');
  const failed = await oneTapLocation({
    getPosition: async () => ({ lat: 1, lng: 2 }),
    send: async () => {
      throw Object.assign(new Error('Server down'), { status: 500 });
    },
  });
  assert.equal(failed.outcome, 'error');
  assert.deepEqual(failed.coords, { lat: 1, lng: 2 }, 'coords are kept for the form');
  const noCoords = await oneTapLocation({ getPosition: async () => null, send: async () => {} });
  assert.equal(noCoords.outcome, 'form');
});
