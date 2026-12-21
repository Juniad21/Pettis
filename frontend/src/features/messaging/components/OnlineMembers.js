// Who is online in a community.
// Feature: Messages and group chat.
'use client';

import { useCallback, useEffect, useState } from 'react';
import { useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import { useMessenger, useMessengerEvents } from '@/features/messaging/hooks/MessengerContext';
import RoleBadge from '@/features/communities/components/RoleBadge';
import UserAvatar from '@/components/ui/UserAvatar';

/** Live members list next to a community group chat: online first (green dot), role badge and "Start chat". */
export default function OnlineMembers({ communityId }) {
  const router = useRouter();
  const { online: live } = useMessenger();
  const [members, setMembers] = useState(null);
  const [error, setError] = useState('');
  const [starting, setStarting] = useState(null);

  const load = useCallback(async () => {
    try {
      setMembers(await api(`/api/communities/${communityId}/chat/members`));
      setError('');
    } catch (e) {
      setError(e.message);
    }
  }, [communityId]);

  useEffect(() => {
    load();
  }, [load]);

  // The 5 s poll and reconnects refresh it; presence events update the dots at once (below)
  useMessengerEvents((e) => {
    if (e.type === 'poll' || e.type === 'reconnected' || e.type === 'room.member') load();
  });

  async function startChat(user) {
    setStarting(user.id);
    setError('');
    try {
      const c = await api('/api/messages/conversations', { method: 'POST', body: { userId: user.id } });
      router.push(`/communities/messages?c=${c.id}`);
    } catch (e) {
      setError(e.message);
      setStarting(null);
    }
  }

  const list = (members || [])
    .map((m) => ({ ...m, online: m.me || (live[m.user.id] ?? m.online) }))
    .sort((a, b) => Number(b.online) - Number(a.online) || a.user.displayName.localeCompare(b.user.displayName));
  const onlineCount = list.filter((m) => m.online).length;

  return (
    <aside className="card flex min-h-0 flex-col p-0" aria-label="Members">
      <div className="border-b border-slate-100 px-3 py-2">
        <p className="text-sm font-bold text-slate-800">Members</p>
        {members && <p className="text-sm text-slate-600">{onlineCount} online now</p>}
      </div>
      {error && <p className="m-2 rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>}
      <ul className="min-h-0 flex-1 divide-y divide-slate-100 overflow-y-auto">
        {members === null && !error ? (
          <li className="px-3 py-6 text-center text-sm text-slate-600">Loading…</li>
        ) : (
          list.map((m) => (
            <li key={m.user.id} className="flex items-center gap-2 px-3 py-2">
              <span className="relative">
                <UserAvatar user={m.user} size="sm" />
                <span
                  className={`absolute bottom-0 right-0 h-2.5 w-2.5 rounded-full ring-2 ring-white ${
                    m.online ? 'bg-brand-600' : 'bg-slate-300'
                  }`}
                  aria-label={m.online ? 'Online' : 'Offline'}
                  title={m.online ? 'Online' : 'Offline'}
                />
              </span>
              <span className="min-w-0 flex-1">
                <span className="block truncate text-sm font-semibold text-slate-800">
                  {m.user.displayName}
                  {m.me ? ' (you)' : ''}
                </span>
                <RoleBadge role={m.role} />
              </span>
              {!m.me && (
                <button
                  type="button"
                  className="btn-outline"
                  onClick={() => startChat(m.user)}
                  disabled={starting !== null}
                >
                  {starting === m.user.id ? '…' : 'Start chat'}
                </button>
              )}
            </li>
          ))
        )}
      </ul>
    </aside>
  );
}
