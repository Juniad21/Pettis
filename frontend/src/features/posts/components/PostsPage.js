// The feed of pet posts.
// Feature: Pet Posts.
'use client';

import { Suspense, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useRouter, useSearchParams } from 'next/navigation';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import Emoji from '@/components/ui/Emoji';
import EmptyState from '@/components/ui/EmptyState';
import { Skeleton } from '@/components/ui/Skeleton';
import Spinner from '@/components/ui/Spinner';
import Tabs from '@/components/ui/Tabs';
import MomentsRow from '@/features/posts/components/MomentsRow';
import PhotoWall from '@/features/posts/components/PhotoWall';
import PostCard from '@/features/posts/components/PostCard';
import ShareBox from '@/features/posts/components/ShareBox';
import useEndlessScroll from '@/features/posts/hooks/useEndlessScroll';
import useMasonry from '@/features/posts/hooks/useMasonry';
import { momentsFrom } from '@/features/posts/utils/moments';
import { PAGE_SIZE, POSTS_API, SPECIES, normaliseTag, speciesMeta } from '@/features/posts/utils/postFormat';

const TABS = [
  { value: 'all', label: 'All', icon: 'world' },
  { value: 'mine', label: 'My posts', icon: 'paw' },
  { value: 'saved', label: 'Saved', icon: 'bookmark' },
];

const EMPTY = {
  all: { icon: 'camera-flash', title: 'No pet posts yet', text: 'Be the first to share a photo or video of your pet with the community.' },
  mine: { icon: 'dog', title: 'You have not posted yet', text: 'Share a moment with your pet: a walk, a nap, a new trick.' },
  saved: { icon: 'bookmark', title: 'Nothing saved yet', text: 'Tap Save on any post to keep it here for later.' },
  filtered: { icon: 'search', title: 'No posts match', text: 'Try another species, tag or search word.' },
};

function Chip({ active, onClick, icon, children }) {
  return (
    <button
      type="button"
      onClick={onClick}
      aria-pressed={active}
      className={`inline-flex min-h-[44px] shrink-0 items-center gap-2 whitespace-nowrap rounded-full px-4 text-sm font-bold transition ${
        active ? 'bg-brand-700 text-white' : 'bg-slate-100 text-slate-700 hover:bg-slate-200'
      }`}
    >
      {icon && <Emoji name={icon} size={18} decorative />}
      {children}
    </button>
  );
}

function Feed() {
  const { user } = useAuth();
  const router = useRouter();
  const params = useSearchParams();
  // The tab is part of the address (?tab=saved), so the shortcuts on the left and the Back button work with it
  const tab = TABS.some((t) => t.value === params.get('tab')) ? params.get('tab') : 'all';
  const [species, setSpecies] = useState('');
  const [tag, setTag] = useState(() => normaliseTag(params.get('tag') || '') || '');
  const [search, setSearch] = useState('');
  const [q, setQ] = useState('');
  const [wall, setWall] = useState(false);
  const [items, setItems] = useState([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [total, setTotal] = useState(0);
  const [loading, setLoading] = useState(true);
  const [loadingMore, setLoadingMore] = useState(false);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);
  const [seenTags, setSeenTags] = useState([]);
  const [moments, setMoments] = useState([]);
  const filtered = Boolean(species || tag || q);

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

  const latestQuery = useRef(query);
  latestQuery.current = query;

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
        // The stories come from the plain feed and stay the same while you filter
        if (tab === 'all' && !filtered) setMoments(momentsFrom(res.items));
      })
      .catch((e) => !cancelled && setError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [query, reloadKey, tab, filtered]);

  // Tag chips: the most used tags among the loaded posts (no extra request)
  useEffect(() => {
    setSeenTags((prev) => {
      const counts = new Map(prev.map((t, i) => [t, prev.length - i]));
      items.forEach((p) => p.tags.forEach((t) => counts.set(t, (counts.get(t) || 0) + 10)));
      return [...counts.entries()].sort((a, b) => b[1] - a[1]).map(([t]) => t).slice(0, 10);
    });
  }, [items]);

  async function loadMore() {
    if (loadingMore) return;
    setLoadingMore(true);
    const asked = query(page + 1);
    try {
      const res = await api(asked);
      if (asked !== latestQuery.current(page + 1)) return; // the filters changed while we waited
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

  const hasMore = page + 1 < totalPages;
  const endRef = useEndlessScroll(loadMore, hasMore && !loading && !loadingMore && !error);
  const { ref: boxRef, columns } = useMasonry(items);
  const empty = filtered ? EMPTY.filtered : EMPTY[tab];
  const tagChips = useMemo(() => (tag && !seenTags.includes(tag) ? [tag, ...seenTags] : seenTags), [tag, seenTags]);
  const openTab = (next) => router.replace(next === 'all' ? '/posts' : `/posts?tab=${next}`, { scroll: false });

  function clearFilters() {
    setSpecies('');
    setTag('');
    setSearch('');
  }

  return (
    <div className="space-y-4">
      <h1 className="sr-only">Pet posts</h1>
      <MomentsRow groups={moments} />
      <ShareBox user={user} />

      <section aria-label="Filters" className="card space-y-3 p-4">
        <div className="flex flex-wrap items-center gap-3">
          <Tabs label="Which posts" value={tab} onChange={openTab} tabs={TABS} />
          <label htmlFor="post-search" className="sr-only">
            Search captions
          </label>
          <input
            id="post-search"
            type="search"
            className="input !w-auto min-w-[180px] flex-1"
            value={search}
            maxLength={100}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search captions"
          />
          <button type="button" onClick={() => setWall((w) => !w)} aria-pressed={wall} className="btn-outline">
            <Emoji name={wall ? 'page' : 'picture'} size={20} decorative /> {wall ? 'Show as feed' : 'Show as photo wall'}
          </button>
        </div>
        <div className="no-scrollbar flex gap-2 overflow-x-auto" role="group" aria-label="Filter by pet or tag">
          <Chip icon="world" active={!species} onClick={() => setSpecies('')}>
            All pets
          </Chip>
          {SPECIES.map((s) => (
            <Chip key={s} icon={speciesMeta(s).icon} active={species === s} onClick={() => setSpecies(species === s ? '' : s)}>
              {s}
            </Chip>
          ))}
          {tagChips.map((t) => (
            <Chip key={t} active={tag === t} onClick={() => setTag(tag === t ? '' : t)}>
              #{t}
            </Chip>
          ))}
        </div>
        {(filtered || search) && (
          <button type="button" className="text-btn" onClick={clearFilters}>
            Clear all filters
          </button>
        )}
      </section>

      {error && (
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700" role="alert">
          <span>{error}</span>
          <button type="button" onClick={() => setReloadKey((k) => k + 1)} className="text-btn !text-danger-700 underline">
            Try again
          </button>
        </div>
      )}

      <div ref={boxRef} aria-busy={loading} className="space-y-4">
        {loading ? (
          <div className="grid gap-4 md:grid-cols-2">
            <Skeleton className="h-96" />
            <Skeleton className="h-96" />
          </div>
        ) : items.length === 0 ? (
          !error && (
            <EmptyState
              icon={empty.icon}
              title={empty.title}
              actionLabel={filtered ? 'Clear filters' : tab === 'saved' ? 'See all posts' : 'Create your first post'}
              actionIcon={filtered ? 'repeat' : tab === 'saved' ? 'world' : 'camera'}
              actionHref={filtered || tab === 'saved' ? undefined : '/posts/new'}
              onAction={filtered ? clearFilters : tab === 'saved' ? () => openTab('all') : undefined}
            >
              {empty.text}
            </EmptyState>
          )
        ) : (
          <>
            <p className="sr-only" aria-live="polite">
              {total} post{total === 1 ? '' : 's'}
            </p>
            {wall ? (
              <PhotoWall posts={items} />
            ) : (
              <div className="flex items-start gap-4">
                {columns.map((posts, i) => (
                  <div key={i} className="min-w-0 flex-1 space-y-4">
                    {posts.map((p) => (
                      <PostCard key={p.id} post={p} onChange={(fn) => updatePost(p.id, fn)} onDeleted={removePost} onTagClick={setTag} />
                    ))}
                  </div>
                ))}
              </div>
            )}
            {hasMore ? (
              // The key makes a new end marker after every page, so a tall screen keeps loading until it is full
              <div key={page} ref={endRef} className="flex justify-center pt-2">
                <button type="button" className="btn-outline" onClick={loadMore} disabled={loadingMore}>
                  {loadingMore ? 'Loading' : 'Load more posts'}
                </button>
              </div>
            ) : (
              <p className="flex items-center justify-center gap-2 py-6 text-base font-semibold text-slate-600">
                <Emoji name="paw" size={22} decorative /> You have seen every post.
              </p>
            )}
          </>
        )}
      </div>
      <p className="text-center text-sm text-slate-600">
        Be kind, share your own photos and keep it about pets. Posts reported by several people are hidden while they are reviewed.
      </p>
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
