// Members and their roles.
// Feature: Communities.
'use client';

import { useState } from 'react';
import { useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import RoleBadge from '@/features/communities/components/RoleBadge';
import UserAvatar from '@/components/ui/UserAvatar';
import Emoji from '@/components/ui/Emoji';
import { confirmAction } from '@/components/ui/Modal';
import DateTimeBadge from '@/components/ui/DateTimeBadge';

/**
 * Member list with roles. The OWNER gets a role menu for everyone else (member, moderator, or hand over ownership).
 * Anyone can start a direct message with a member.
 */
export default function MembersPanel({ communityId, members, isOwner, onChanged }) {
  const router = useRouter();
  const [busyId, setBusyId] = useState(null);
  const [error, setError] = useState('');

  async function changeRole(member, role) {
    if (role === member.role) return;
    if (
      role === 'OWNER' &&
      !(await confirmAction(`Make ${member.user.displayName} the owner? You will become a moderator.`))
    ) {
      return;
    }
    setBusyId(member.user.id);
    setError('');
    try {
      const list = await api(`/api/communities/${communityId}/members/${member.user.id}/role`, {
        method: 'PATCH',
        body: { role },
      });
      onChanged(list, role === 'OWNER');
    } catch (e) {
      setError(e.message);
    } finally {
      setBusyId(null);
    }
  }

  async function message(member) {
    setBusyId(member.user.id);
    setError('');
    try {
      const c = await api('/api/messages/conversations', { method: 'POST', body: { userId: member.user.id } });
      router.push(`/communities/messages?c=${c.id}`);
    } catch (e) {
      setError(e.message);
      setBusyId(null);
    }
  }

  return (
    <section aria-label="Members" className="space-y-3">
      {error && <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>}
      <ul className="card divide-y divide-slate-100">
        {members.map((m) => (
          <li key={m.user.id} className="flex flex-wrap items-center gap-3 p-3 sm:flex-nowrap">
            <UserAvatar user={m.user} />
            <div className="min-w-0 flex-1">
              <p className="flex flex-wrap items-center gap-2 font-semibold text-slate-800">
                <span className="truncate">{m.user.displayName}</span>
                {m.me && <span className="text-sm font-normal text-slate-600">(you)</span>}
                <RoleBadge role={m.role} />
              </p>
              <p className="text-sm text-slate-600">Joined <DateTimeBadge value={m.joinedAt} variant="text" /></p>
            </div>
            {!m.me && (
              <div className="flex items-center gap-2">
                {isOwner && (
                  <>
                    <label htmlFor={`role-${m.user.id}`} className="sr-only">
                      Role of {m.user.displayName}
                    </label>
                    <select
                      id={`role-${m.user.id}`}
                      className="input !w-auto !py-1.5 text-sm"
                      value={m.role}
                      disabled={busyId === m.user.id}
                      onChange={(e) => changeRole(m, e.target.value)}
                    >
                      <option value="MEMBER">Member</option>
                      <option value="MODERATOR">Moderator</option>
                      <option value="OWNER">Make owner</option>
                    </select>
                  </>
                )}
                <button
                  type="button"
                  className="btn-outline"
                  onClick={() => message(m)}
                  disabled={busyId === m.user.id}
                  aria-label={`Message ${m.user.displayName}`}
                >
                  <Emoji name="chat" decorative /> Message
                </button>
              </div>
            )}
          </li>
        ))}
      </ul>
    </section>
  );
}
