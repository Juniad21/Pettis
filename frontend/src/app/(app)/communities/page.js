'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import { useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import { TOPICS, TOPIC_META } from '@/lib/communityFormat';
import CommunityCard from '@/components/communities/CommunityCard';
import CreateCommunityForm from '@/components/communities/CreateCommunityForm';
import Dialog from '@/components/communities/Dialog';
import Spinner from '@/components/Spinner';

const PAGE_SIZE = 12;
const VIEWS = [
  { key: 'discover', label: 'Discover' },
  { key: 'mine', label: 'My communities' },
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
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <span className="badge bg-brand-50 text-brand-700">Module 2 · Community</span>
          <h1 className="mt-2 text-3xl font-extrabold text-slate-900">Pet Communities</h1>
          <p className="max-w-2xl text-sm text-slate-500">
            Join groups of pet owners, start discussions and share what you have learned. Members only see each
            other&apos;s display names.
          </p>
        </div>
        <button type="button" className="btn-primary" onClick={() => setCreating(true)}>
          <span aria-hidden>＋</span> Create community
        </button>
      </div>

      <div className="card space-y-3 p-4">
        <div className="flex flex-wrap items-center gap-3">
          <div role="tablist" aria-label="Which communities" className="inline-flex rounded-lg bg-slate-100 p-1">
            {VIEWS.map((v) => (
              <button
                key={v.key}
                type="button"
                role="tab"
                aria-selected={view === v.key}
                onClick={() => {
                  setView(v.key);
                  setPage(0);
                }}
                className={`rounded-md px-3 py-1.5 text-sm font-semibold transition ${
                  view === v.key ? 'bg-white text-brand-800 shadow-sm' : 'text-slate-600 hover:text-slate-800'
                }`}
              >
                {v.label}
              </button>
            ))}
          </div>
          <div className="relative min-w-[200px] flex-1">
            <label htmlFor="community-search" className="sr-only">
              Search communities
            </label>
            <span aria-hidden className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-slate-400">
              🔍
            </span>
            <input
              id="community-search"
              type="search"
              className="input !py-2 pl-9"
              placeholder="Search by name or description"
              value={query}
              maxLength={100}
              onChange={(e) => setQuery(e.target.value)}
            />
          </div>
        </div>
        <div className="flex flex-wrap gap-2" role="group" aria-label="Filter by topic">
          <TopicChip active={!topic} onClick={() => { setTopic(''); setPage(0); }} label="All topics" />
          {TOPICS.map((t) => (
            <TopicChip
              key={t}
              active={topic === t}
              onClick={() => {
                setTopic(topic === t ? '' : t);
                setPage(0);
              }}
              label={`${TOPIC_META[t].icon} ${TOPIC_META[t].label}`}
            />
          ))}
        </div>
      </div>

      {notice && (
        <p role="status" className="rounded-lg bg-brand-50 px-3 py-2 text-sm text-brand-800">
          {notice}
        </p>
      )}
      {joinError && (
        <p role="alert" className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">
          {joinError}
        </p>
      )}
      {error && (
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">
          <span>{error}</span>
          <button type="button" onClick={load} className="font-semibold underline">
            Try again
          </button>
        </div>
      )}

      <section aria-busy={loading} aria-label="Communities">
        {loading && !data ? (
          <Spinner />
        ) : error && items.length === 0 ? (
          <p className="rounded-xl border-2 border-dashed border-red-100 px-4 py-10 text-center text-sm text-slate-500">
            Communities could not be loaded. Use &quot;Try again&quot; above.
          </p>
        ) : items.length === 0 ? (
          <EmptyState mine={view === 'mine'} filtered={filtered} onCreate={() => setCreating(true)} onDiscover={() => setView('discover')} />
        ) : (
          <>
            <ul className={`grid gap-3 sm:grid-cols-2 lg:grid-cols-3 ${loading ? 'opacity-60' : ''}`}>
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
                <span className="text-sm text-slate-500">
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

function TopicChip({ active, onClick, label }) {
  return (
    <button
      type="button"
      onClick={onClick}
      aria-pressed={active}
      className={`rounded-full border px-3 py-1 text-xs font-semibold transition focus:outline-none focus-visible:ring-2 focus-visible:ring-brand-500/40 ${
        active ? 'border-brand-700 bg-brand-700 text-white' : 'border-slate-200 bg-white text-slate-600 hover:bg-slate-50'
      }`}
    >
      {label}
    </button>
  );
}

function EmptyState({ mine, filtered, onCreate, onDiscover }) {
  return (
    <div className="card flex flex-col items-center gap-3 px-4 py-12 text-center">
      <span className="text-5xl" aria-hidden>
        {filtered ? '🔎' : mine ? '🐾' : '🏘️'}
      </span>
      <h2 className="text-lg font-bold text-slate-800">
        {filtered
          ? 'No communities match your search'
          : mine
            ? "You haven't joined any communities yet"
            : 'No communities yet'}
      </h2>
      <p className="max-w-sm text-sm text-slate-500">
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
              Discover communities
            </button>
          )}
          <button type="button" className={mine ? 'btn-outline' : 'btn-primary'} onClick={onCreate}>
            Create a community
          </button>
        </div>
      )}
    </div>
  );
}
