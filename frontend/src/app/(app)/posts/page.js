'use client';

import { Suspense, useCallback, useEffect, useMemo, useState } from 'react';
import Link from 'next/link';
import { useSearchParams } from 'next/navigation';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import { PAGE_SIZE, POSTS_API, SPECIES, normaliseTag, speciesMeta } from '@/lib/postFormat';
import PostCard from '@/components/posts/PostCard';
import Spinner from '@/components/Spinner';

const TABS = [
  { key: 'all', label: 'All', icon: '🌍' },
  { key: 'mine', label: 'My posts', icon: '🐾' },
  { key: 'saved', label: 'Saved', icon: '🔖' },
];

const EMPTY = {
  all: { icon: '📸', title: 'No pet posts yet', text: 'Be the first to share a photo or video of your pet with the community.' },
  mine: { icon: '🐶', title: 'You have not posted yet', text: 'Share a moment with your pet: a walk, a nap, a new trick.' },
  saved: { icon: '🔖', title: 'Nothing saved yet', text: 'Tap Save on any post to keep it here for later.' },
  filtered: { icon: '🔍', title: 'No posts match', text: 'Try another species, tag or search word.' },
};

function Chip({ active, onClick, children, label }) {
  return (
    <button
      type="button"
      onClick={onClick}
      aria-pressed={active}
      aria-label={label}
      className={`shrink-0 whitespace-nowrap rounded-full px-3 py-1 text-xs font-semibold transition ${
        active ? 'bg-brand-700 text-white' : 'bg-white text-slate-600 ring-1 ring-slate-200 hover:bg-slate-50'
      }`}
    >
      {children}
    </button>
  );
}

function Feed() {
  const { user } = useAuth();
  const params = useSearchParams();
  const [tab, setTab] = useState('all');
  const [species, setSpecies] = useState('');
  const [tag, setTag] = useState(() => normaliseTag(params.get('tag') || '') || '');
  const [search, setSearch] = useState('');
  const [q, setQ] = useState('');
  const [items, setItems] = useState([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [total, setTotal] = useState(0);
  const [loading, setLoading] = useState(true);
  const [loadingMore, setLoadingMore] = useState(false);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);
  const [seenTags, setSeenTags] = useState([]);

  // Debounce the search box
  useEffect(() => {
    const t = window.setTimeout(() => setQ(search.trim()), 350);
    return () => window.clearTimeout(t);
  }, [search]);

  const query = useCallback(
    (p) => {
      const sp = new URLSearchParams({ page: String(p), size: String(PAGE_SIZE) });
      if (species) sp.set('species', species);
      if (tag) sp.set('tag', tag);
      if (q) sp.set('q', q);
      if (tab === 'mine') sp.set('mine', 'true');
      if (tab === 'saved') sp.set('saved', 'true');
      return `${POSTS_API}?${sp}`;
    },
    [species, tag, q, tab]
  );

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    api(query(0))
      .then((res) => {
        if (cancelled) return;
        setItems(res.items);
        setPage(0);
        setTotalPages(res.totalPages);
        setTotal(res.totalElements);
        setError('');
      })
      .catch((e) => !cancelled && setError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [query, reloadKey]);

  // Tag chips: the most used tags among the loaded posts (no extra request)
  useEffect(() => {
    setSeenTags((prev) => {
      const counts = new Map(prev.map((t, i) => [t, prev.length - i]));
      items.forEach((p) => p.tags.forEach((t) => counts.set(t, (counts.get(t) || 0) + 10)));
      return [...counts.entries()].sort((a, b) => b[1] - a[1]).map(([t]) => t).slice(0, 10);
    });
  }, [items]);

  async function loadMore() {
    setLoadingMore(true);
    try {
      const res = await api(query(page + 1));
      setItems((list) => [...list, ...res.items.filter((p) => !list.some((x) => x.id === p.id))]);
      setPage(page + 1);
      setTotalPages(res.totalPages);
      setTotal(res.totalElements);
    } catch (e) {
      setError(e.message);
    } finally {
      setLoadingMore(false);
    }
  }

  // An un-saved card stays on the Saved tab until the next reload, so it can be saved again in one tap.
  const updatePost = useCallback((id, fn) => {
    setItems((list) => list.map((p) => (p.id === id ? fn(p) : p)));
  }, []);

  const removePost = useCallback((id) => {
    setItems((list) => list.filter((p) => p.id !== id));
    setTotal((t) => Math.max(0, t - 1));
  }, []);

  const filtered = Boolean(species || tag || q);
  const empty = filtered ? EMPTY.filtered : EMPTY[tab];
  const tagChips = useMemo(() => (tag && !seenTags.includes(tag) ? [tag, ...seenTags] : seenTags), [tag, seenTags]);
  const firstName = user?.fullName?.split(' ')[0] || 'there';

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <span className="badge bg-brand-50 text-brand-700">Module 2 · Pet Community</span>
          <h1 className="mt-2 text-3xl font-extrabold text-slate-900">Pet Posts</h1>
          <p className="text-sm text-slate-500">
            Hi {firstName}! Share photos and videos of your pets and see what other owners are up to.
          </p>
        </div>
        <Link href="/posts/new" className="btn-primary">
          <span aria-hidden>＋</span> Create post
        </Link>
      </div>

      <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_280px]">
        <div className="min-w-0 space-y-4">
          <div role="tablist" aria-label="Which posts" className="flex gap-1 rounded-xl bg-white p-1 shadow-card ring-1 ring-black/5">
            {TABS.map((t) => (
              <button
                key={t.key}
                type="button"
                role="tab"
                aria-selected={tab === t.key}
                aria-controls="post-feed"
                onClick={() => setTab(t.key)}
                className={`flex-1 rounded-lg px-3 py-2 text-sm font-semibold transition ${
                  tab === t.key ? 'bg-slate-900 text-white' : 'text-slate-600 hover:bg-slate-100'
                }`}
              >
                <span aria-hidden className="mr-1">
                  {t.icon}
                </span>
                {t.label}
              </button>
            ))}
          </div>

          {error && (
            <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700" role="alert">
              <span>{error}</span>
              <button type="button" onClick={() => setReloadKey((k) => k + 1)} className="font-semibold underline">
                Try again
              </button>
            </div>
          )}

          <div id="post-feed" role="tabpanel" aria-busy={loading} className="space-y-4">
            {loading ? (
              <Spinner />
            ) : items.length === 0 ? (
              error ? null : (
                <div className="card flex flex-col items-center gap-3 px-6 py-12 text-center">
                  <span className="text-5xl" aria-hidden>
                    {empty.icon}
                  </span>
                  <h2 className="text-lg font-bold text-slate-800">{empty.title}</h2>
                  <p className="max-w-sm text-sm text-slate-500">{empty.text}</p>
                  {filtered ? (
                    <button
                      type="button"
                      className="btn-outline"
                      onClick={() => {
                        setSpecies('');
                        setTag('');
                        setSearch('');
                      }}
                    >
                      Clear filters
                    </button>
                  ) : (
                    tab !== 'saved' && (
                      <Link href="/posts/new" className="btn-primary">
                        Create your first post
                      </Link>
                    )
                  )}
                </div>
              )
            ) : (
              <>
                <p className="text-xs text-slate-400" aria-live="polite">
                  {total} post{total === 1 ? '' : 's'}
                </p>
                {items.map((p) => (
                  <PostCard
                    key={p.id}
                    post={p}
                    onChange={(fn) => updatePost(p.id, fn)}
                    onDeleted={removePost}
                    onTagClick={(t) => setTag(t)}
                  />
                ))}
                {page + 1 < totalPages && (
                  <div className="flex justify-center pt-2">
                    <button type="button" className="btn-outline" onClick={loadMore} disabled={loadingMore}>
                      {loadingMore ? 'Loading…' : 'Load more posts'}
                    </button>
                  </div>
                )}
              </>
            )}
          </div>
        </div>

        <aside className="space-y-4 lg:sticky lg:top-20 lg:self-start" aria-label="Filters">
          <div className="card space-y-4 p-4">
            <div>
              <label htmlFor="post-search" className="label">
                Search captions
              </label>
              <input
                id="post-search"
                type="search"
                className="input"
                value={search}
                maxLength={100}
                onChange={(e) => setSearch(e.target.value)}
                placeholder="birthday, beach, Luna…"
              />
            </div>
            <div>
              <p className="label" id="species-label">
                Species
              </p>
              <div className="flex flex-wrap gap-1.5" role="group" aria-labelledby="species-label">
                <Chip active={!species} onClick={() => setSpecies('')}>
                  All
                </Chip>
                {SPECIES.map((s) => (
                  <Chip key={s} active={species === s} onClick={() => setSpecies(species === s ? '' : s)}>
                    <span aria-hidden className="mr-1">
                      {speciesMeta(s).icon}
                    </span>
                    {s}
                  </Chip>
                ))}
              </div>
            </div>
            <div>
              <p className="label" id="tags-label">
                Tags
              </p>
              {tagChips.length === 0 ? (
                <p className="text-xs text-slate-400">Tags from posts appear here.</p>
              ) : (
                <div className="flex flex-wrap gap-1.5" role="group" aria-labelledby="tags-label">
                  {tagChips.map((t) => (
                    <Chip key={t} active={tag === t} onClick={() => setTag(tag === t ? '' : t)} label={`Filter by tag ${t}`}>
                      #{t}
                    </Chip>
                  ))}
                </div>
              )}
            </div>
            {(species || tag || search) && (
              <button
                type="button"
                className="text-xs font-semibold text-brand-700 hover:underline"
                onClick={() => {
                  setSpecies('');
                  setTag('');
                  setSearch('');
                }}
              >
                Clear all filters
              </button>
            )}
          </div>
          <div className="card space-y-1 p-4 text-xs text-slate-500">
            <p className="font-semibold text-slate-700">Community guidelines</p>
            <p>Be kind, share your own photos and keep it about pets. Posts reported by several people are hidden while they are reviewed.</p>
          </div>
        </aside>
      </div>
    </div>
  );
}

/** useSearchParams needs a Suspense boundary in the Next.js App Router. */
export default function PostsPage() {
  return (
    <Suspense fallback={<Spinner />}>
      <Feed />
    </Suspense>
  );
}
