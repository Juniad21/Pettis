'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams } from 'next/navigation';
import { api } from '@/lib/api';
import { SOURCE_BADGES, categoryMeta, readSavedLang, saveLang, youtubeSearchUrl } from '@/lib/educationFormat';
import BookmarkButton from '@/components/BookmarkButton';
import LanguageSwitcher from '@/components/LanguageSwitcher';
import RichText from '@/components/RichText';
import Spinner from '@/components/Spinner';

export default function EducationGuidePage() {
  const { id } = useParams();
  const [lang, setLang] = useState(null);
  const [guide, setGuide] = useState(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [videos, setVideos] = useState(null); // null while loading

  useEffect(() => {
    setLang(readSavedLang());
  }, []);

  useEffect(() => {
    if (!lang) return;
    let cancelled = false;
    setLoading(true);
    api(`/api/education/resources/${id}?lang=${lang}`)
      .then((g) => {
        if (cancelled) return;
        setGuide(g);
        setError('');
      })
      .catch((e) => !cancelled && setError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [id, lang]);

  // Videos load on their own so a slow or failing YouTube call never blocks the guide
  useEffect(() => {
    if (!lang) return;
    let cancelled = false;
    setVideos(null);
    api(`/api/education/videos?resourceId=${id}&lang=${lang}`)
      .then((v) => !cancelled && setVideos(v))
      .catch(() => !cancelled && setVideos({ videos: [], available: false }));
    return () => {
      cancelled = true;
    };
  }, [id, lang]);

  function changeLang(code) {
    saveLang(code);
    setLang(code);
  }

  async function toggleBookmark() {
    setBusy(true);
    try {
      const res = await api(`/api/education/bookmarks/${guide.id}`, { method: guide.bookmarked ? 'DELETE' : 'POST' });
      setGuide((g) => ({ ...g, bookmarked: res.bookmarked }));
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  const cat = guide && categoryMeta(guide.category);
  const source = guide && (SOURCE_BADGES[guide.source] || SOURCE_BADGES.ORIGINAL);
  const searchQuery = videos?.query || guide?.videoQuery || guide?.title;

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <Link href="/education" className="text-sm font-semibold text-brand-700 hover:underline">
          ← Back to Education Hub
        </Link>
        <LanguageSwitcher value={lang || 'en'} onChange={changeLang} />
      </div>

      {error && <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}
      {!guide && loading && <Spinner />}

      {guide && (
        <>
          <article className={`card p-5 sm:p-7 ${loading ? 'opacity-60' : ''}`}>
            <div className="flex flex-wrap items-center gap-1.5">
              <span className={`badge ${cat.className}`}>
                <span aria-hidden="true" className="mr-1">
                  {cat.icon}
                </span>
                {cat.label}
              </span>
              <span className="badge bg-slate-100 text-slate-600">
                {guide.species === 'All' ? 'All pets' : guide.species}
              </span>
              <span className={`badge ${source.className}`}>{source.label}</span>
            </div>

            <div className="mt-3 flex items-start justify-between gap-3">
              <h1 lang={guide.lang} className="min-w-0 break-words text-2xl font-extrabold text-slate-900 sm:text-3xl">
                {guide.title}
              </h1>
              <BookmarkButton saved={guide.bookmarked} busy={busy} onToggle={toggleBookmark} />
            </div>
            <p lang={guide.lang} className="mt-2 break-words text-base text-slate-500">
              {guide.summary}
            </p>

            {guide.note && (
              <p className="mt-4 rounded-lg bg-sun-50 px-3 py-2 text-sm text-sun-600" role="status">
                {guide.note}
              </p>
            )}

            <div lang={guide.lang} className="mt-5 border-t border-slate-100 pt-5 text-[15px] text-slate-700">
              <RichText text={guide.content} />
            </div>

            <p className="mt-6 rounded-lg bg-slate-50 px-3 py-2 text-xs text-slate-500">
              General information only, not a diagnosis. In an emergency, contact your vet immediately.
            </p>
          </article>

          <section className="card p-5">
            <h2 className="text-lg font-extrabold text-slate-900">Related videos</h2>
            <p className="mb-4 text-xs text-slate-500">Opens YouTube in a new tab.</p>

            {videos === null ? (
              <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3" aria-busy="true">
                {Array.from({ length: 3 }).map((_, i) => (
                  <div key={i} className="animate-pulse">
                    <div className="aspect-video rounded-lg bg-slate-100" />
                    <div className="mt-2 h-3 w-3/4 rounded bg-slate-100" />
                  </div>
                ))}
              </div>
            ) : videos.videos?.length ? (
              <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
                {videos.videos.map((v) => (
                  <a
                    key={v.videoId}
                    href={v.watchUrl}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="group block rounded-lg p-1 transition hover:bg-slate-50"
                  >
                    <div className="relative overflow-hidden rounded-lg bg-slate-100">
                      {/* eslint-disable-next-line @next/next/no-img-element */}
                      <img
                        src={v.thumbnailUrl}
                        alt=""
                        loading="lazy"
                        referrerPolicy="no-referrer"
                        className="aspect-video w-full object-cover"
                      />
                      <span className="absolute inset-0 flex items-center justify-center">
                        <span className="flex h-10 w-10 items-center justify-center rounded-full bg-black/60 text-white">
                          ▶
                        </span>
                      </span>
                    </div>
                    <p className="mt-2 line-clamp-2 break-words text-sm font-semibold text-slate-800 group-hover:text-brand-700">
                      {v.title}
                    </p>
                    <p className="text-xs text-slate-500">{v.channelTitle}</p>
                  </a>
                ))}
              </div>
            ) : (
              <div className="flex flex-col items-start gap-2 rounded-xl border-2 border-dashed border-brand-100 px-4 py-6">
                <p className="text-sm text-slate-500">No videos to show here right now.</p>
                <a
                  href={youtubeSearchUrl(searchQuery)}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="btn-outline"
                >
                  ▶ Search on YouTube
                </a>
              </div>
            )}
          </section>
        </>
      )}
    </div>
  );
}
