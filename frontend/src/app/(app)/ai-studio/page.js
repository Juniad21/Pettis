'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import { api } from '@/lib/api';
import { formatDateTime } from '@/lib/format';
import { EmptyState, ErrorBanner, FieldError, ModuleHeader, Pager } from '@/components/care/CareUi';
import { MAX_PHOTO_BYTES, photoProblem } from '@/components/play/PlayUi';
import Spinner from '@/components/Spinner';

const PAGE_SIZE = 12;

function waitText(seconds) {
  if (!seconds) return '';
  if (seconds <= 60) return 'about a minute';
  const m = Math.ceil(seconds / 60);
  if (m < 60) return `${m} minutes`;
  const h = Math.floor(m / 60);
  return `${h} hour${h > 1 ? 's' : ''}${m % 60 ? ` ${m % 60} min` : ''}`;
}

async function download(img) {
  try {
    const res = await fetch(img.resultUrl);
    if (!res.ok) throw new Error('fetch failed');
    const blob = await res.blob();
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    const ext = blob.type.includes('jpeg') ? 'jpg' : blob.type.includes('webp') ? 'webp' : 'png';
    a.href = url;
    a.download = `pettis-${img.style.toLowerCase()}-${img.id}.${ext}`;
    document.body.appendChild(a);
    a.click();
    a.remove();
    URL.revokeObjectURL(url);
  } catch {
    window.open(img.resultUrl, '_blank', 'noopener');
  }
}

export default function AiStudioPage() {
  const [styles, setStyles] = useState([]);
  const [quota, setQuota] = useState(null);
  const [pets, setPets] = useState([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  const [file, setFile] = useState(null);
  const [preview, setPreview] = useState('');
  const [dragging, setDragging] = useState(false);
  const [petId, setPetId] = useState('');
  const [style, setStyle] = useState('CARTOON');
  const [prompt, setPrompt] = useState('');
  const [errors, setErrors] = useState({});
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [result, setResult] = useState(null);

  const [gallery, setGallery] = useState(null);
  const [page, setPage] = useState(0);
  const [galleryError, setGalleryError] = useState('');
  const [galleryKey, setGalleryKey] = useState(0);
  const [deleting, setDeleting] = useState(null);
  const inputRef = useRef(null);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    Promise.all([api('/api/ai-studio/styles'), api('/api/ai-studio/quota')])
      .then(([s, q]) => {
        if (cancelled) return;
        setStyles(s || []);
        setQuota(q);
        setLoadError('');
      })
      .catch((e) => !cancelled && setLoadError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [reloadKey]);

  useEffect(() => {
    api('/api/pets')
      .then((l) => setPets(l || []))
      .catch(() => setPets([]));
  }, []);

  useEffect(() => {
    let cancelled = false;
    api(`/api/ai-studio/images?page=${page}&size=${PAGE_SIZE}`)
      .then((g) => {
        if (cancelled) return;
        setGallery(g);
        setGalleryError('');
      })
      .catch((e) => !cancelled && setGalleryError(e.message));
    return () => {
      cancelled = true;
    };
  }, [page, galleryKey]);

  useEffect(() => {
    if (!file) {
      setPreview('');
      return undefined;
    }
    const url = URL.createObjectURL(file);
    setPreview(url);
    return () => URL.revokeObjectURL(url);
  }, [file]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  function pick(f) {
    if (!f) return;
    const problem = photoProblem(f);
    setErrors((e) => ({ ...e, photo: problem || undefined }));
    setFile(problem ? null : f);
  }

  function onDrop(e) {
    e.preventDefault();
    setDragging(false);
    pick(e.dataTransfer.files?.[0]);
  }

  const selectedStyle = styles.find((s) => s.id === style);
  const exhausted = quota && (quota.hourlyRemaining === 0 || quota.dailyRemaining === 0);
  const blockedReason = !quota
    ? ''
    : !quota.configured
      ? 'Image generation is not set up on this server yet.'
      : exhausted
        ? `You have used all your pictures for now. Try again in ${waitText(quota.retryAfterSeconds)}.`
        : '';

  async function generate(e) {
    e.preventDefault();
    const local = {};
    if (!style) local.style = 'Please choose a style';
    if (prompt.length > 300) local.prompt = 'Keep the description under 300 characters';
    if (selectedStyle?.requiresPrompt && !prompt.trim()) local.prompt = 'Describe the picture you want for the Custom style';
    if (Object.keys(local).length) {
      setErrors(local);
      return;
    }
    setBusy(true);
    setErrors({});
    setError('');
    const form = new FormData();
    if (file) form.append('photo', file);
    if (petId) form.append('petId', petId);
    form.append('style', style);
    if (prompt.trim()) form.append('prompt', prompt.trim());
    try {
      const img = await api('/api/ai-studio/images', { method: 'POST', body: form });
      setResult(img);
      if (page === 0) setGalleryKey((k) => k + 1);
      else setPage(0);
    } catch (err) {
      setErrors(err.fieldErrors || {});
      setError(err.message);
    } finally {
      setBusy(false);
      api('/api/ai-studio/quota')
        .then(setQuota)
        .catch(() => {});
    }
  }

  async function remove(img) {
    if (!window.confirm('Delete this picture from your gallery?')) return;
    setDeleting(img.id);
    try {
      await api(`/api/ai-studio/images/${img.id}`, { method: 'DELETE' });
      if (result?.id === img.id) setResult(null);
      setGalleryKey((k) => k + 1);
    } catch (e) {
      setGalleryError(e.message);
    } finally {
      setDeleting(null);
    }
  }

  function another() {
    setResult(null);
    setError('');
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  return (
    <div className="space-y-6">
      <ModuleHeader
        badge="Module 3 · AI Pet Studio"
        title="AI Pet Studio"
        subtitle="Turn your pet into a cartoon, a royal portrait, a sticker and more."
      />

      <p className="rounded-lg bg-slate-50 px-3 py-2 text-xs text-slate-500">
        ℹ️ Images are made by AI and carry an invisible watermark. Only upload photos you own.
      </p>

      <ErrorBanner message={loadError} onRetry={reload} />

      {loading && !quota ? (
        <Spinner />
      ) : (
        <div className="grid gap-6 lg:grid-cols-2">
          {/* creator */}
          <form onSubmit={generate} className="card space-y-5 p-5">
            <div>
              <span className="label">Photo of your pet (optional)</span>
              <div
                role="button"
                tabIndex={0}
                onClick={() => inputRef.current?.click()}
                onKeyDown={(e) => (e.key === 'Enter' || e.key === ' ') && inputRef.current?.click()}
                onDragOver={(e) => {
                  e.preventDefault();
                  setDragging(true);
                }}
                onDragLeave={() => setDragging(false)}
                onDrop={onDrop}
                className={`flex min-h-[140px] cursor-pointer flex-col items-center justify-center gap-2 rounded-xl border-2 border-dashed p-4 text-center text-sm transition ${
                  dragging ? 'border-brand-500 bg-brand-50' : 'border-slate-200 hover:border-brand-300'
                }`}
              >
                {preview ? (
                  // eslint-disable-next-line @next/next/no-img-element
                  <img src={preview} alt="Your upload" className="max-h-48 rounded-lg object-contain" />
                ) : (
                  <>
                    <span className="text-3xl" aria-hidden="true">
                      📷
                    </span>
                    <span className="text-slate-600">Drag a photo here or tap to choose</span>
                    <span className="text-xs text-slate-400">
                      JPG, PNG or WEBP, up to {Math.round(MAX_PHOTO_BYTES / 1024 / 1024)} MB
                    </span>
                  </>
                )}
              </div>
              <input
                ref={inputRef}
                type="file"
                accept="image/jpeg,image/png,image/webp"
                className="hidden"
                onChange={(e) => {
                  pick(e.target.files?.[0]);
                  e.target.value = '';
                }}
              />
              {file && (
                <button
                  type="button"
                  className="mt-1 text-xs font-semibold text-slate-500 underline"
                  onClick={() => setFile(null)}
                >
                  Remove photo
                </button>
              )}
              <FieldError errors={errors} name="photo" />
            </div>

            <div>
              <label className="label" htmlFor="studio-pet">
                Pet (optional)
              </label>
              <select id="studio-pet" className="input" value={petId} onChange={(e) => setPetId(e.target.value)}>
                <option value="">No pet selected</option>
                {pets.map((p) => (
                  <option key={p.id} value={p.id}>
                    {p.name} ({p.species})
                  </option>
                ))}
              </select>
              <p className="mt-1 text-[11px] text-slate-400">Adds your pet's name, species and breed to the picture.</p>
              <FieldError errors={errors} name="petId" />
            </div>

            <div>
              <span className="label">Style</span>
              <div className="grid grid-cols-2 gap-2 sm:grid-cols-3" role="radiogroup" aria-label="Style">
                {styles.map((s) => (
                  <button
                    key={s.id}
                    type="button"
                    role="radio"
                    aria-checked={style === s.id}
                    onClick={() => setStyle(s.id)}
                    className={`rounded-xl border-2 p-3 text-left transition ${
                      style === s.id ? 'border-brand-600 bg-brand-50' : 'border-slate-200 hover:border-brand-300'
                    }`}
                  >
                    <span className="text-xl" aria-hidden="true">
                      {s.emoji}
                    </span>
                    <span className="block text-sm font-bold text-slate-800">{s.label}</span>
                    <span className="block text-[11px] leading-snug text-slate-500">{s.description}</span>
                  </button>
                ))}
              </div>
              <FieldError errors={errors} name="style" />
            </div>

            <div>
              <label className="label" htmlFor="studio-prompt">
                Extra details {selectedStyle?.requiresPrompt ? '(required)' : '(optional)'}
              </label>
              <textarea
                id="studio-prompt"
                className="input"
                rows={3}
                maxLength={300}
                value={prompt}
                onChange={(e) => setPrompt(e.target.value)}
                placeholder="For example: wearing a tiny party hat on a sunny beach"
              />
              <div className="mt-1 flex justify-between text-[11px]">
                <FieldError errors={errors} name="prompt" />
                <span className={`ml-auto ${prompt.length >= 280 ? 'text-amber-600' : 'text-slate-400'}`}>
                  {prompt.length}/300
                </span>
              </div>
            </div>

            {error && !Object.keys(errors).some((k) => errors[k]) && (
              <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>
            )}

            {blockedReason && (
              <p className="rounded-lg bg-amber-50 px-3 py-2 text-sm text-amber-800">{blockedReason}</p>
            )}

            <div className="space-y-2">
              <button type="submit" className="btn-primary w-full" disabled={busy || !!blockedReason}>
                {busy ? (
                  <span className="inline-flex items-center gap-2">
                    <span className="h-4 w-4 animate-spin rounded-full border-2 border-white/40 border-t-white" />
                    Generating…
                  </span>
                ) : (
                  '✨ Generate'
                )}
              </button>
              {busy && <p className="text-center text-xs text-slate-500">This can take up to a minute</p>}
              {quota?.configured && (
                <p className="text-center text-[11px] text-slate-400">
                  {quota.hourlyRemaining} of {quota.hourlyLimit} left this hour · {quota.dailyRemaining} of{' '}
                  {quota.dailyLimit} left today
                </p>
              )}
            </div>
          </form>

          {/* result */}
          <section className="card flex flex-col items-center justify-center gap-4 p-5">
            {busy ? (
              <div className="flex flex-col items-center gap-3 py-16 text-center">
                <div className="h-10 w-10 animate-spin rounded-full border-4 border-brand-100 border-t-brand-700" />
                <p className="text-sm text-slate-500">Painting your pet… This can take up to a minute.</p>
              </div>
            ) : result ? (
              <>
                {/* eslint-disable-next-line @next/next/no-img-element */}
                <img
                  src={result.resultUrl}
                  alt={`${result.styleLabel} picture of your pet`}
                  className="w-full max-w-md rounded-xl object-contain shadow"
                />
                <p className="text-sm text-slate-500">{result.styleLabel}</p>
                <div className="flex flex-wrap justify-center gap-2">
                  <button type="button" className="btn-primary" onClick={() => download(result)}>
                    ⬇️ Download
                  </button>
                  <button type="button" className="btn-outline" onClick={another}>
                    Generate another
                  </button>
                </div>
              </>
            ) : (
              <div className="py-16 text-center text-slate-400">
                <div className="text-5xl" aria-hidden="true">
                  🖼️
                </div>
                <p className="mt-2 text-sm">Your picture will appear here.</p>
              </div>
            )}
          </section>
        </div>
      )}

      {/* gallery */}
      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900">My gallery</h2>
        <ErrorBanner message={galleryError} onRetry={() => setGalleryKey((k) => k + 1)} />
        {!gallery && !galleryError ? (
          <Spinner />
        ) : gallery && gallery.items.length === 0 ? (
          <EmptyState emoji="🎨" title="No pictures yet">
            Choose a style and press Generate to make your first one.
          </EmptyState>
        ) : (
          gallery && (
            <>
              <ul className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4">
                {gallery.items.map((img) => (
                  <li key={img.id} className="card overflow-hidden">
                    <button type="button" className="block w-full" onClick={() => setResult(img)}>
                      {/* eslint-disable-next-line @next/next/no-img-element */}
                      <img
                        src={img.resultUrl}
                        alt={`${img.styleLabel} picture`}
                        className="aspect-square w-full object-cover"
                        loading="lazy"
                      />
                    </button>
                    <div className="flex items-center justify-between gap-2 px-3 py-2">
                      <div className="min-w-0">
                        <p className="truncate text-xs font-semibold text-slate-700">{img.styleLabel}</p>
                        <p className="truncate text-[11px] text-slate-400">{formatDateTime(img.createdAt)}</p>
                      </div>
                      <div className="flex shrink-0 gap-1">
                        <button
                          type="button"
                          className="rounded p-1 text-sm hover:bg-slate-100"
                          onClick={() => download(img)}
                          aria-label="Download"
                          title="Download"
                        >
                          ⬇️
                        </button>
                        <button
                          type="button"
                          className="rounded p-1 text-sm hover:bg-red-50"
                          onClick={() => remove(img)}
                          disabled={deleting === img.id}
                          aria-label="Delete"
                          title="Delete"
                        >
                          🗑️
                        </button>
                      </div>
                    </div>
                  </li>
                ))}
              </ul>
              <Pager page={page} totalPages={gallery.totalPages} onChange={setPage} />
            </>
          )
        )}
      </section>
    </div>
  );
}
