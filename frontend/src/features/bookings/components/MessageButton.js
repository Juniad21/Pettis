// Opens the chat with the person on the other side of a booking.
// Feature: Services and Bookings.
'use client';

import { useState } from 'react';
import { useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import Emoji from '@/components/ui/Emoji';

/** getUserId returns (or resolves to) the user to chat with; name is only used for the screen reader label. */
export default function MessageButton({ getUserId, name, className = '' }) {
  const router = useRouter();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  async function openChat() {
    setBusy(true);
    setError('');
    try {
      const userId = await getUserId();
      if (!userId) throw new Error('Open the booking and press Message there.');
      const c = await api('/api/messages/conversations', { method: 'POST', body: { userId } });
      router.push(`/communities/messages?c=${c.id}`);
    } catch (e) {
      setError(e.message);
      setBusy(false);
    }
  }

  return (
    <div className={className}>
      <button type="button" className="btn-outline" onClick={openChat} disabled={busy} aria-label={`Message ${name}`}>
        <Emoji name="chat" size={20} decorative /> {busy ? 'Opening...' : 'Message'}
      </button>
      {error && <p role="alert" className="mt-1 text-sm text-danger-700">{error}</p>}
    </div>
  );
}
