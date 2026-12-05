'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import { api } from '@/lib/api';
import { CATEGORIES, SPECIES, readSavedLang, saveLang } from '@/lib/educationFormat';
import EducationResourceCard from '@/components/EducationResourceCard';
import LanguageSwitcher from '@/components/LanguageSwitcher';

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
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div className="min-w-0">
          <span className="badge bg-brand-50 text-brand-700">Module · Education Hub</span>
          <h1 className="mt-2 text-3xl font-extrabold text-slate-900">Education Hub</h1>
          <p className="text-sm text-slate-500">Practical pet-care guides in English, বাংলা and हिन्दी.</p>
        </div>
        <LanguageSwitcher value={lang || 'en'} onChange={changeLang} />
      </div>

      <section className="card space-y-4 p-4 sm:p-5">
        <div className="flex flex-wrap items-center gap-2">
          <div className="inline-flex rounded-lg bg-slate-100 p-0.5" role="tablist" aria-label="Guides">
            {[
              { key: 'all', label: 'All guides' },
              { key: 'saved', label: '★ Saved' },
            ].map((t) => (
              <button
                key={t.key}
                type="button"
                role="tab"
                aria-selected={tab === t.key}
                onClick={() => setTab(t.key)}
                className={`rounded-md px-3 py-1.5 text-sm font-semibold transition ${
                  tab === t.key ? 'bg-white text-brand-800 shadow-sm' : 'text-slate-600 hover:text-slate-800'
                }`}
              >
                {t.label}
              </button>
            ))}
          </div>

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

          <label htmlFor="edu-species" className="sr-only">
            Species
          </label>
          <select
            id="edu-species"
            className="input !w-auto !py-2"
            value={species}
            onChange={(e) => setSpecies(e.target.value)}
          >
            {SPECIES.map((s) => (
              <option key={s} value={s}>
                {s === 'All' ? 'All pets' : s}
              </option>
            ))}
          </select>
        </div>

        <div className="-mx-1 flex flex-wrap gap-1.5 px-1" aria-label="Categories">
          <Chip active={!category} onClick={() => setCategory('')}>
            All topics
          </Chip>
          {CATEGORIES.map((c) => (
            <Chip key={c.value} active={category === c.value} onClick={() => setCategory(c.value)}>
              <span aria-hidden="true">{c.icon}</span> {c.label}
            </Chip>
          ))}
        </div>
      </section>

      {error && <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}

      {loading && items.length === 0 ? (
        <SkeletonGrid />
      ) : visible.length === 0 ? (
        <div className="card flex flex-col items-center gap-3 px-4 py-10 text-center">
          <span className="text-5xl">{tab === 'saved' ? '⭐' : '📚'}</span>
          <h3 className="text-lg font-bold text-slate-800">
            {tab === 'saved' ? (filtered ? 'No saved guides match' : 'No saved guides yet') : 'No guides found'}
          </h3>
          <p className="max-w-sm text-sm text-slate-500">
            {tab === 'saved' && !filtered
              ? 'Tap the star on any guide to keep it here for later.'
              : 'Try another search word, topic or pet type.'}
          </p>
          {filtered && (
            <button type="button" className="btn-outline" onClick={clearFilters}>
              Clear filters
            </button>
          )}
        </div>
      ) : (
        <div className={`grid gap-4 sm:grid-cols-2 lg:grid-cols-3 ${loading ? 'opacity-60' : ''}`}>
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

function Chip({ active, onClick, children }) {
  return (
    <button
      type="button"
      aria-pressed={active}
      onClick={onClick}
      className={`rounded-full border px-3 py-1 text-xs font-semibold transition ${
        active
          ? 'border-brand-700 bg-brand-700 text-white'
          : 'border-slate-200 bg-white text-slate-600 hover:border-brand-200 hover:text-brand-700'
      }`}
    >
      {children}
    </button>
  );
}

function SkeletonGrid() {
  return (
    <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3" aria-busy="true" aria-label="Loading guides">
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
