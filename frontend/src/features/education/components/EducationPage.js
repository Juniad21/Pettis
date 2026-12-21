// Search and read pet care guides.
// Feature: Education Hub.
'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import { api } from '@/lib/api';
import { ModuleHeader } from '@/components/ui/CareUi';
import ModuleTiles from '@/components/ModuleTiles';
import Tabs from '@/components/ui/Tabs';
import { CATEGORIES, SPECIES, readSavedLang, saveLang } from '@/features/education/utils/educationFormat';
import EducationResourceCard from '@/features/education/components/EducationResourceCard';
import LanguageSwitcher from '@/features/education/components/LanguageSwitcher';
import EmptyState from '@/components/ui/EmptyState';
import OptionCards from '@/components/ui/OptionCards';
import { speciesEmoji } from '@/lib/media';

const SPECIES_OPTIONS = SPECIES.map((s) => ({
  value: s,
  label: s === 'All' ? 'All pets' : s,
  icon: s === 'All' ? 'paw' : speciesEmoji(s),
}));
const TOPIC_OPTIONS = [
  { value: '', label: 'All topics', icon: 'books' },
  ...CATEGORIES.map((c) => ({ value: c.value, label: c.label, icon: c.icon })),
];

export default function EducationHubPage() {
  const [lang, setLang] = useState(null); // null until the remembered language is read
  const [tab, setTab] = useState('all'); // 'all' | 'saved'
  const [category, setCategory] = useState('');
  const [species, setSpecies] = useState('All');
  const [search, setSearch] = useState('');
  const [query, setQuery] = useState(''); // debounced search
  const [items, setItems] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [busyId, setBusyId] = useState(null);
  const latest = useRef(0); // ignore answers to older requests when filters change quickly

  useEffect(() => {
    setLang(readSavedLang());
  }, []);

  useEffect(() => {
    const t = setTimeout(() => setQuery(search.trim().slice(0, 100)), 300);
    return () => clearTimeout(t);
  }, [search]);

  const load = useCallback(async () => {
    if (!lang) return;
    const requestId = ++latest.current;
    setLoading(true);
    try {
      let list;
      if (tab === 'saved') {
        list = await api(`/api/education/bookmarks?lang=${lang}`);
      } else {
        const params = new URLSearchParams({ lang });
        if (category) params.set('category', category);
        if (species !== 'All') params.set('species', species);
        if (query) params.set('q', query);
        list = await api(`/api/education/resources?${params}`);
      }
      if (requestId !== latest.current) return;
      setItems(list);
      setError('');
    } catch (e) {
      if (requestId === latest.current) setError(e.message);
    } finally {
      if (requestId === latest.current) setLoading(false);
    }
  }, [lang, tab, category, species, query]);

  useEffect(() => {
    load();
  }, [load]);

  function changeLang(code) {
    saveLang(code);
    setLang(code);
  }

  async function toggleBookmark(resource) {
    setBusyId(resource.id);
    try {
      const res = await api(`/api/education/bookmarks/${resource.id}`, {
        method: resource.bookmarked ? 'DELETE' : 'POST',
      });
      setItems((list) =>
        tab === 'saved' && !res.bookmarked
          ? list.filter((r) => r.id !== resource.id)
          : list.map((r) => (r.id === resource.id ? { ...r, bookmarked: res.bookmarked } : r)),
      );
      setError('');
    } catch (e) {
      setError(e.message);
    } finally {
      setBusyId(null);
    }
  }

  // The saved list comes unfiltered from the server; apply the same filters here
  const needle = query.toLowerCase();
  const visible =
    tab === 'saved'
      ? items.filter(
          (r) =>
            (!category || r.category === category) &&
            (species === 'All' || r.species === 'All' || r.species.toLowerCase() === species.toLowerCase()) &&
            (!needle || r.title.toLowerCase().includes(needle) || r.summary.toLowerCase().includes(needle)),
        )
      : items;
  const filtered = Boolean(category || species !== 'All' || query);

  function clearFilters() {
    setCategory('');
    setSpecies('All');
    setSearch('');
    setQuery('');
  }

  return (
    <div className="space-y-6">
      <ModuleHeader
        icon="books"
        tone="blue"
        title="Learn about pet care"
        subtitle="Short, simple guides in English, বাংলা and हिन्दी. Pick your language, then open a guide."
      >
        <LanguageSwitcher value={lang || 'en'} onChange={changeLang} />
      </ModuleHeader>

      <ModuleTiles of="education" />

      <section className="card space-y-4 p-4 sm:p-5">
        <div className="flex flex-wrap items-center gap-2">
          <Tabs
            label="Guides"
            value={tab}
            onChange={setTab}
            tabs={[
              { value: 'all', label: 'All guides', icon: 'books' },
              { value: 'saved', label: 'Saved', icon: 'star' },
            ]}
          />

          <div className="flex min-w-0 flex-1 basis-56 items-center gap-2">
            <label htmlFor="edu-search" className="sr-only">
              Search guides
            </label>
            <input
              id="edu-search"
              type="search"
              className="input"
              placeholder="Search guides…"
              value={search}
              maxLength={100}
              onChange={(e) => setSearch(e.target.value)}
            />
          </div>

        </div>

        <OptionCards legend="Which pet?" compact columns={5} options={SPECIES_OPTIONS} value={species} onChange={setSpecies} />
        <OptionCards legend="What do you want to learn?" compact columns={4} options={TOPIC_OPTIONS} value={category} onChange={setCategory} />
      </section>

      {error && <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>}

      {loading && items.length === 0 ? (
        <SkeletonGrid />
      ) : visible.length === 0 ? (
        <EmptyState
          icon={tab === 'saved' ? 'star' : 'books'}
          title={tab === 'saved' ? (filtered ? 'No saved guides match' : 'No saved guides yet') : 'No guides found'}
          actionLabel={filtered ? 'Clear filters' : tab === 'saved' ? 'See all guides' : undefined}
          actionIcon={filtered ? 'repeat' : 'books'}
          onAction={filtered ? clearFilters : () => setTab('all')}
        >
          {tab === 'saved' && !filtered
            ? 'Tap the star on any guide to keep it here for later.'
            : 'Try another search word, topic or pet type.'}
        </EmptyState>
      ) : (
        <div className={`auto-grid ${loading ? 'opacity-60' : ''}`}>
          {visible.map((r) => (
            <EducationResourceCard
              key={r.id}
              resource={r}
              busy={busyId === r.id}
              onToggleBookmark={toggleBookmark}
            />
          ))}
        </div>
      )}
    </div>
  );
}


function SkeletonGrid() {
  return (
    <div className="auto-grid" aria-busy="true" aria-label="Loading guides">
      {Array.from({ length: 6 }).map((_, i) => (
        <div key={i} className="animate-pulse rounded-xl border border-slate-100 bg-white p-4">
          <div className="flex gap-2">
            <div className="h-4 w-16 rounded-full bg-slate-100" />
            <div className="h-4 w-12 rounded-full bg-slate-100" />
          </div>
          <div className="mt-3 h-5 w-3/4 rounded bg-slate-200" />
          <div className="mt-2 h-3 w-full rounded bg-slate-100" />
          <div className="mt-1.5 h-3 w-5/6 rounded bg-slate-100" />
        </div>
      ))}
    </div>
  );
}
