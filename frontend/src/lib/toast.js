/**
 * Small messages after an action ("Booking sent"). Any file can call toast.success('...'); ToastHost shows them.
 * The table below gives every endpoint that changes something its message, so pages do not repeat it.
 */
export const TOAST_EVENT = 'pettis:toast';

function show(tone, message) {
  if (typeof window === 'undefined' || !message) return;
  window.dispatchEvent(new CustomEvent(TOAST_EVENT, { detail: { tone, message } }));
}

export const toast = {
  success: (message) => show('success', message),
  error: (message) => show('error', message),
  info: (message) => show('info', message),
};

// [method, path pattern, message]. The first match wins; a null message means "stay quiet".
const ACTIONS = [
  ['*', /^\/api\/(presence|auth\/(login|register)|messenger|assistant|public|play)\b/, null],
  ['POST', /^\/api\/(notifications\/test|ai-studio|volunteer\/scan$|messages\/conversations$)/, null],
  ['*', /^\/api\/messages\/block\//, 'Block list updated'],
  ['*', /\/(read|read-all|like|save|reaction|messages|chat)(\/|$)/, null],
  ['POST', /\/(photo|media)$/, 'Photo uploaded'],
  ['POST', /\/(certificate|attachment)$/, 'File uploaded'],
  ['PATCH', /^\/api\/auth\/me\/settings/, 'Settings saved'],

  ['POST', /^\/api\/pets$/, 'Pet profile created'],
  ['PUT', /^\/api\/pets\//, 'Pet profile saved'],
  ['DELETE', /^\/api\/pets\//, 'Pet profile deleted'],
  ['PATCH', /^\/api\/alerts\//, 'Alert updated'],
  ['DELETE', /^\/api\/notifications\//, 'Notification removed'],
  ['POST', /\/send-reminder$/, 'Reminder sent'],
  ['POST', /^\/api\/vaccinations$/, 'Vaccination saved'],
  ['POST', /^\/api\/health-records$/, 'Health record saved'],
  ['POST', /^\/api\/education\/bookmarks\//, 'Guide saved for later'],
  ['DELETE', /^\/api\/education\/bookmarks\//, 'Removed from your saved guides'],

  ['POST', /^\/api\/sos$/, 'SOS sent. People near you can see it now'],
  ['POST', /^\/api\/sos\/\d+\/offers$/, 'Thank you. Your offer was sent'],
  ['DELETE', /^\/api\/sos\/\d+\/offers\//, 'Offer withdrawn'],
  ['PATCH', /^\/api\/sos\/\d+\/thank-you/, 'Thank-you note sent'],
  ['POST', /^\/api\/lost-found\/reports$/, 'Report posted'],
  ['PATCH', /^\/api\/lost-found\/reports\/\d+\/resolved/, 'Great news. Report closed'],
  ['POST', /^\/api\/nearby\/favorites/, 'Place saved'],
  ['DELETE', /^\/api\/nearby\/favorites/, 'Place removed'],

  ['POST', /^\/api\/blood\/donors$/, 'Thank you. Your pet is on the donor list'],
  ['POST', /^\/api\/blood\/donors\/\d+\/invite/, 'Donor invited'],
  ['PATCH', /^\/api\/blood\/donors\/\d+\/donated/, 'Donation recorded. Thank you'],
  ['POST', /^\/api\/blood\/requests$/, 'Blood request posted'],
  ['POST', /^\/api\/blood\/requests\/\d+\/respond/, 'Thank you. The owner can see your answer'],
  ['POST', /^\/api\/(rescue\/stray|volunteer\/(sos|scan)\/\d+\/case)$/, 'Rescue report sent'],
  ['POST', /\/notify-owner$/, 'The owner was told'],
  ['POST', /^\/api\/volunteer\/cases\/\d+\/claim/, 'This case is yours now'],
  ['POST', /^\/api\/volunteer\/cases\/\d+\/release/, 'Case given back'],
  ['POST', /^\/api\/foster\/requests$/, 'Foster request posted'],
  ['POST', /^\/api\/foster\/requests\/\d+\/offer/, 'Thank you. Your offer was sent'],

  ['POST', /^\/api\/bookings$/, 'Booking request sent'],
  ['POST', /\/(review|rating)$/, 'Thank you for your review'],
  ['POST', /^\/api\/transport$/, 'Transport request sent'],
  ['POST', /^\/api\/consultations$/, 'Consultation request sent'],
  ['POST', /^\/api\/adoption\/listings$/, 'Your listing is live'],
  ['POST', /^\/api\/adoption\/listings\/\d+\/requests/, 'Your request was sent'],

  ['PUT', /^\/api\/shop\/cart\//, 'Cart updated'],
  ['DELETE', /^\/api\/shop\/cart/, 'Cart emptied'],
  ['POST', /^\/api\/shop\/orders$/, 'Order placed'],
  ['POST', /^\/api\/shop\/refills$/, 'Refill plan saved'],
  ['POST', /^\/api\/shop\/refills\/.*reorder$/, 'Added to your cart'],
  ['PATCH', /^\/api\/shop\/refills\/\d+\/pause/, 'Refill paused'],
  ['PATCH', /^\/api\/shop\/refills\/\d+\/resume/, 'Refill is on again'],

  ['POST', /^\/api\/pet-posts$/, 'Your post is live'],
  ['POST', /^\/api\/pet-posts\/\d+\/report/, 'Thank you. We will look at it'],
  ['POST', /^\/api\/pet-posts\/\d+\/comments/, 'Comment added'],
  ['POST', /^\/api\/communities$/, 'Community created'],
  ['POST', /^\/api\/communities\/\d+\/join/, 'You joined the community'],
  ['DELETE', /^\/api\/communities\/\d+\/leave/, 'You left the community'],
  ['POST', /^\/api\/communities\/\d+\/threads/, 'Discussion started'],
  ['POST', /^\/api\/threads\/\d+\/posts/, 'Reply posted'],

  ['*', /\/(accept|confirm)$/, 'Accepted'],
  ['*', /\/decline$/, 'Declined'],
  ['*', /\/(cancel|withdraw)$/, 'Cancelled'],
  ['*', /\/(complete|fulfil|follow-up-done)$/, 'Marked as done'],
  ['DELETE', /./, 'Deleted'],
  ['*', /./, 'Saved'],
];

export function toastForAction(method, path, custom) {
  if (custom !== undefined) {
    if (custom) toast.success(custom);
    return;
  }
  const clean = path.split('?')[0];
  const match = ACTIONS.find(([m, pattern]) => (m === '*' || m === method) && pattern.test(clean));
  if (match?.[2]) toast.success(match[2]);
}
