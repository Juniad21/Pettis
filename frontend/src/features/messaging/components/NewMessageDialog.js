// Find a person and start a chat.
// Feature: Messages and group chat.
'use client';

import { useEffect, useState } from 'react';
import { api } from '@/lib/api';
import { LIMITS } from '@/features/communities/utils/communityFormat';
import Dialog from '@/components/ui/Dialog';
import UserAvatar from '@/components/ui/UserAvatar';
import Spinner from '@/components/ui/Spinner';

/** People search by display name (at least 2 characters, at most 10 results). onPick(person) opens the chat. */
export default function NewMessageDialog({ onClose, onPick }) {
  const [query, setQuery] = useState('');
  const [results, setResults] = useState(null);
  const [searching, setSearching] = useState(false);
  const [error, setError] = useState('');
  const [pickingId, setPickingId] = useState(null);

  useEffect(() => {
    const q = query.trim();
    if (q.length < LIMITS.searchMin) {
      setResults(null);
      setError('');
      return undefined;
    }
    let cancelled = false;
    setSearching(true);
    const t = setTimeout(async () => {
      try {
        const found = await api(`/api/messages/users?query=${encodeURIComponent(q)}`);
        if (!cancelled) {
          setResults(found);
          setError('');
        }
      } catch (e) {
        if (!cancelled) setError(e.message);
      } finally {
        if (!cancelled) setSearching(false);
      }
    }, 300);
    return () => {
      cancelled = true;
      clearTimeout(t);
    };
  }, [query]);

  async function pick(person) {
    setPickingId(person.id);
    setError('');
    try {
      await onPick(person);
    } catch (e) {
      setError(e.message);
      setPickingId(null);
    }
  }

  return (
    <Dialog title="New message" onClose={onClose}>
      <label htmlFor="people-search" className="label">
        Find a pet owner by name
      </label>
      <input
        id="people-search"
        type="search"
        className="input"
        placeholder="Type at least 2 letters of their name"
        value={query}
        maxLength={60}
        onChange={(e) => setQuery(e.target.value)}
        autoComplete="off"
      />
      <p className="mt-1 text-sm text-slate-600">Only display names are searched and shown.</p>

      <div className="mt-3 min-h-[120px]" aria-live="polite">
        {error ? (
          <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>
        ) : searching && !results ? (
          <Spinner />
        ) : results === null ? (
          <p className="py-6 text-center text-sm text-slate-600">Start typing to search.</p>
        ) : results.length === 0 ? (
          <p className="py-6 text-center text-sm text-slate-600">Nobody with that name.</p>
        ) : (
          <ul className="divide-y divide-slate-100">
            {results.map((p) => (
              <li key={p.id}>
                <button
                  type="button"
                  onClick={() => pick(p)}
                  disabled={pickingId !== null}
                  className="flex w-full items-center gap-3 rounded-lg px-2 py-2 text-left transition hover:bg-slate-50 focus:outline-none focus-visible:ring-2 focus-visible:ring-brand-500/40"
                >
                  <UserAvatar user={{ id: p.id, displayName: p.displayName }} size="sm" />
                  <span className="flex-1 font-semibold text-slate-800">{p.displayName}</span>
                  {p.blockedByMe && <span className="badge bg-slate-100 text-slate-600">Blocked</span>}
                  <span className="text-sm font-semibold text-brand-700">
                    {pickingId === p.id ? 'Opening…' : 'Message →'}
                  </span>
                </button>
              </li>
            ))}
          </ul>
        )}
      </div>
    </Dialog>
  );
}
