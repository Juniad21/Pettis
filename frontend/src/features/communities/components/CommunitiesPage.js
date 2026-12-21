// Find, join and start communities.
// Feature: Communities.
'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import { useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import PageHeader from '@/components/ui/PageHeader';
import Tabs from '@/components/ui/Tabs';
import { TOPICS, TOPIC_META } from '@/features/communities/utils/communityFormat';
import CommunityCard from '@/features/communities/components/CommunityCard';
import CreateCommunityForm from '@/features/communities/components/CreateCommunityForm';
import Dialog from '@/components/ui/Dialog';
import OptionCards from '@/components/ui/OptionCards';
import { Skeleton } from '@/components/ui/Skeleton';
import Emoji from '@/components/ui/Emoji';

const PAGE_SIZE = 12;
const VIEWS = [
  { key: 'discover', label: 'Discover', icon: 'compass' },
  { key: 'mine', label: 'My communities', icon: 'paw' },
];

const TOPIC_OPTIONS = [
  { value: '', label: 'All topics', icon: 'world' },
  ...TOPICS.map((t) => ({ value: t, label: TOPIC_META[t].label, icon: TOPIC_META[t].icon })),
];

export default function CommunitiesPage() {
  const router = useRouter();
  const [view, setView] = useState('discover');
  const [query, setQuery] = useState('');
  const [q, setQ] = useState('');
  const [topic, setTopic] = useState('');
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [joiningId, setJoiningId] = useState(null);
  const [notice, setNotice] = useState('');
  const [joinError, setJoinError] = useState('');
  const [creating, setCreating] = useState(false);
  const requestId = useRef(0);

  // Search as you type, 300 ms after the last key
  useEffect(() => {
    const t = setTimeout(() => {
      setQ(query.trim());
      setPage(0);
    }, 300);
    return () => clearTimeout(t);
  }, [query]);

  const load = useCallback(async () => {
    const id = ++requestId.current;
    setLoading(true);
    const params = new URLSearchParams({ page: String(page), size: String(PAGE_SIZE) });
    if (q) params.set('q', q);
    if (topic) params.set('topic', topic);
    if (view === 'mine') params.set('mine', 'true');
    try {
      const result = await api(`/api/communities?${params}`);
      if (id !== requestId.current) return;
      setData(result);
      setError('');
    } catch (e) {
      if (id === requestId.current) setError(e.message);
    } finally {
      if (id === requestId.current) setLoading(false);
    }
  }, [page, q, topic, view]);

  useEffect(() => {
    load();
  }, [load]);

  async function join(community) {
    setJoiningId(community.id);
    setNotice('');
    setJoinError('');
    try {
      const updated = await api(`/api/communities/${community.id}/join`, { method: 'POST' });
      setData((d) => ({
        ...d,
        items: d.items.map((c) =>
          c.id === community.id ? { ...c, joined: true, myRole: updated.myRole, memberCount: updated.memberCount } : c
        ),
      }));
      setNotice(`You joined ${community.name}.`);
    } catch (e) {
      setJoinError(`Could not join ${community.name}: ${e.message}`);
    } finally {
      setJoiningId(null);
    }
  }

  const items = data?.items || [];
  const filtered = Boolean(q || topic);

  return (
    <div className="space-y-6">
      <PageHeader
        icon="people"
        pets={['dog', 'cat', 'rabbit']}
        title="Communities"
        subtitle="Join a group, ask a question and share what you know. Members only see your name."
        action={{ label: 'Create a community', icon: 'plus', onClick: () => setCreating(true) }}
      />

      <div className="card space-y-3 p-4">
        <div className="flex flex-wrap items-center gap-3">
          <Tabs
            label="Which communities"
            value={view}
            onChange={(next) => {
              setView(next);
              setPage(0);
            }}
            tabs={VIEWS.map((v) => ({ value: v.key, label: v.label, icon: v.icon }))}
          />
          <div className="relative min-w-[200px] flex-1">
            <label htmlFor="community-search" className="sr-only">
              Search communities
            </label>
            <span aria-hidden className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-slate-600">
              <Emoji name="search" decorative />
            </span>
            <input
              id="community-search"
              type="search"
              className="input pl-10"
              placeholder="Search by name or description"
              value={query}
              maxLength={100}
              onChange={(e) => setQuery(e.target.value)}
            />
          </div>
        </div>
        <OptionCards
          legend="What is it about?"
          compact
          columns={5}
          options={TOPIC_OPTIONS}
          value={topic}
          onChange={(t) => {
            setTopic(t);
            setPage(0);
          }}
        />
      </div>

      {notice && (
        <p role="status" className="rounded-lg bg-mint-100 px-3 py-2 text-sm text-brand-800">
          {notice}
        </p>
      )}
      {joinError && (
        <p role="alert" className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">
          {joinError}
        </p>
      )}
      {error && (
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">
          <span>{error}</span>
          <button type="button" onClick={load} className="text-btn !text-danger-700 underline">
            Try again
          </button>
        </div>
      )}

      <section aria-busy={loading} aria-label="Communities">
        {loading && !data ? (
          <div className="auto-grid">
            <Skeleton className="h-40" />
            <Skeleton className="h-40" />
            <Skeleton className="h-40" />
          </div>
        ) : error && items.length === 0 ? (
          <p className="rounded-xl border-2 border-dashed border-danger-100 px-4 py-10 text-center text-sm text-slate-600">
            Communities could not be loaded. Use &quot;Try again&quot; above.
          </p>
        ) : items.length === 0 ? (
          <EmptyState mine={view === 'mine'} filtered={filtered} onCreate={() => setCreating(true)} onDiscover={() => setView('discover')} />
        ) : (
          <>
            <ul className={`auto-grid ${loading ? 'opacity-60' : ''}`}>
              {items.map((c) => (
                <li key={c.id}>
                  <CommunityCard community={c} onJoin={join} joining={joiningId === c.id} />
                </li>
              ))}
            </ul>
            {data.totalPages > 1 && (
              <nav aria-label="Community pages" className="mt-4 flex items-center justify-center gap-3">
                <button type="button" className="btn-outline" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>
                  ← Previous
                </button>
                <span className="text-sm text-slate-600">
                  Page {page + 1} of {data.totalPages}
                </span>
                <button
                  type="button"
                  className="btn-outline"
                  disabled={page + 1 >= data.totalPages}
                  onClick={() => setPage((p) => p + 1)}
                >
                  Next →
                </button>
              </nav>
            )}
          </>
        )}
      </section>

      {creating && (
        <Dialog title="Create a community" onClose={() => setCreating(false)}>
          <CreateCommunityForm
            onCancel={() => setCreating(false)}
            onCreated={(c) => router.push(`/communities/${c.id}`)}
          />
        </Dialog>
      )}
    </div>
  );
}


function EmptyState({ mine, filtered, onCreate, onDiscover }) {
  return (
    <div className="card flex flex-col items-center gap-3 px-4 py-12 text-center">
      <span className="text-5xl" aria-hidden>
        <Emoji name={filtered ? 'search-right' : mine ? 'paw' : 'neighbourhood'} decorative />
      </span>
      <h2 className="text-lg font-bold text-brand-900">
        {filtered
          ? 'No communities match your search'
          : mine
            ? "You haven't joined any communities yet"
            : 'No communities yet'}
      </h2>
      <p className="max-w-sm text-sm text-slate-600">
        {filtered
          ? 'Try another word or topic.'
          : mine
            ? 'Find pet owners who share your interests and join the conversation.'
            : 'Be the first to start a community for pet owners like you.'}
      </p>
      {!filtered && (
        <div className="flex flex-wrap justify-center gap-2">
          {mine && (
            <button type="button" className="btn-primary" onClick={onDiscover}>
              <Emoji name="compass" decorative /> Discover communities
            </button>
          )}
          <button type="button" className={mine ? 'btn-outline' : 'btn-accent'} onClick={onCreate}>
            <Emoji name="plus" size={20} decorative /> Create a community
          </button>
        </div>
      )}
    </div>
  );
}
