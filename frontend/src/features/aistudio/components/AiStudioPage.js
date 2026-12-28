// Make and keep AI pictures of a pet.
// Feature: AI Pet Images.
'use client';

import { useCallback, useEffect, useState } from 'react';
import { useRouter, useSearchParams } from 'next/navigation';
import { api } from '@/lib/api';
import { EmptyState, ErrorBanner, FieldError, ModuleHeader, Pager } from '@/components/ui/CareUi';
import Spinner from '@/components/ui/Spinner';
import { confirmAction } from '@/components/ui/Modal';
import Button from '@/components/ui/Button';
import Emoji from '@/components/ui/Emoji';
import OptionCards from '@/components/ui/OptionCards';
import PhotoPicker from '@/components/ui/PhotoPicker';
import { mediaUrl, speciesEmoji } from '@/lib/media';
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import SafeImage from '@/components/ui/SafeImage';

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
  const src = mediaUrl(img.resultUrl); // the saved link can hold an old tunnel address
  try {
    const res = await fetch(src);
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
    window.open(src, '_blank', 'noopener');
  }
}

const CUSTOM = 'CUSTOM'; // the style that only follows the words of the owner
const TITLES = {
  style: ['Create with a style', 'Pick a photo and a style. We turn your pet into a cartoon, a royal portrait or a sticker.'],
  custom: ['Create with your idea', 'Describe the picture you want. A photo of your pet makes it look more like them.'],
  gallery: ['My gallery', 'Every picture you made. Open one to see it large, download it or delete it.'],
};

export default function AiStudioPage() {
  const router = useRouter();
  // What to show is part of the address (?view=custom or gallery): the tabs choose it
  const asked = useSearchParams().get('view');
  const view = TITLES[asked] ? asked : 'style';
  const [styles, setStyles] = useState([]);
  const [quota, setQuota] = useState(null);
  const [pets, setPets] = useState([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  const [file, setFile] = useState(null);

  const [petId, setPetId] = useState('');
  const [pickedStyle, setStyle] = useState('CARTOON');
  const style = view === 'custom' ? CUSTOM : pickedStyle;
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

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  function pick(f) {
    setErrors((e) => ({ ...e, photo: undefined }));
    setFile(f);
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
    if (selectedStyle?.requiresPrompt && !prompt.trim()) local.prompt = 'Describe the picture you want';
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
    if (!(await confirmAction('Delete this picture from your gallery?'))) return;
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

  /** The large view, with its Download button, is next to the form. */
  function openLarge(img) {
    setResult(img);
    router.push('/ai-studio');
  }

  function another() {
    setResult(null);
    setError('');
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  return (
    <div className="space-y-6">
      <ModuleHeader
        icon="art"
        pets={['cat', 'dog', 'rabbit']}
        title={TITLES[view][0]}
        subtitle={TITLES[view][1]}
      />

      <p className="rounded-lg bg-slate-50 px-3 py-2 text-sm text-slate-600">
        <Emoji name="idea" decorative /> Pictures are made by AI, so they can look a little different from your pet. Only upload photos you own.
      </p>

      <ErrorBanner message={loadError} onRetry={reload} />

      {view === 'gallery' ? null : loading && !quota ? (
        <Spinner />
      ) : (
        <div className="grid gap-6 lg:grid-cols-2">
          {/* creator */}
          <form onSubmit={generate} className="card space-y-5 p-5">
            <PhotoPicker
              label="Photo of your pet (optional)"
              fallbackEmoji="art"
              onFile={pick}
              onRemove={() => setFile(null)}
              error={errors.photo}
            />

            <OptionCards
              legend="Which pet is it?"
              hint="We add your pet's name, species and breed to the picture."
              options={[
                { value: '', label: 'No pet selected', icon: 'paw' },
                ...pets.map((p) => ({ value: String(p.id), label: p.name, hint: p.species, icon: speciesEmoji(p.species) })),
              ]}
              value={petId}
              onChange={setPetId}
              error={errors.petId}
            />

            {view === 'style' && (
              <OptionCards
                legend="Pick a style"
                required
                columns={2}
                options={styles
                  .filter((s) => s.id !== CUSTOM)
                  .map((s) => ({ value: s.id, label: s.label, hint: s.description, icon: s.emoji }))}
                value={style}
                onChange={setStyle}
                error={errors.style}
              />
            )}

            <div>
              <label className="label" htmlFor="studio-prompt">
                {view === 'custom' ? 'Your idea (required)' : 'Extra details (optional)'}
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
              <div className="mt-1 flex justify-between text-sm">
                <FieldError errors={errors} name="prompt" />
                <span className={`ml-auto ${prompt.length >= 280 ? 'font-bold text-sun-700' : 'text-slate-600'}`}>
                  {prompt.length}/300
                </span>
              </div>
            </div>

            {error && !Object.keys(errors).some((k) => errors[k]) && (
              <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>
            )}

            {blockedReason && (
              <p className="rounded-lg bg-sun-50 px-3 py-2 text-sm text-sun-700">{blockedReason}</p>
            )}

            <div className="space-y-2">
              <Button type="submit" variant="accent" icon="sparkles" full loading={busy} disabled={!!blockedReason}>
                {busy ? 'Making your picture…' : 'Make my picture'}
              </Button>
              {busy && <p className="text-center text-sm text-slate-600">This can take up to a minute</p>}
              {quota?.configured && (
                <p className="text-center text-sm text-slate-600">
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
                <p className="text-sm text-slate-600">Painting your pet… This can take up to a minute.</p>
              </div>
            ) : result ? (
              <>
                <SafeImage src={result.resultUrl} alt={`${result.styleLabel} picture of your pet`} className="aspect-square w-full max-w-md rounded-2xl" fallbackEmoji="art" fit="contain" />
                <p className="text-sm text-slate-600">{result.styleLabel}</p>
                <div className="flex flex-wrap justify-center gap-2">
                  <button type="button" className="btn-primary" onClick={() => download(result)}>
                    <Emoji name="download" decorative /> Download
                  </button>
                  <button type="button" className="btn-outline" onClick={another}>
                    <Emoji name="repeat" decorative /> Make another
                  </button>
                </div>
              </>
            ) : (
              <div className="py-16 text-center text-slate-600">
                <div className="text-5xl" aria-hidden="true">
                  <Emoji name="picture" decorative />
                </div>
                <p className="mt-2 text-sm">Your picture will appear here.</p>
              </div>
            )}
          </section>
        </div>
      )}

      {view === 'gallery' && (
        <section aria-label="My gallery" className="space-y-3">
          <ErrorBanner message={galleryError} onRetry={() => setGalleryKey((k) => k + 1)} />
          {!gallery && !galleryError ? (
            <Spinner />
          ) : gallery && gallery.items.length === 0 ? (
            <EmptyState emoji="art" title="No pictures yet" action={{ label: 'Make a picture', href: '/ai-studio', icon: 'sparkles' }}>
              Choose a style and make your first one.
            </EmptyState>
          ) : (
            gallery && (
              <>
                <ul className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4">
                  {gallery.items.map((img) => (
                    <li key={img.id} className="card overflow-hidden">
                      <button type="button" className="block w-full" onClick={() => openLarge(img)}>
                        <SafeImage src={img.resultUrl} alt={`${img.styleLabel} picture`} className="aspect-square w-full" fallbackEmoji="art" />
                      </button>
                      <div className="flex items-center justify-between gap-2 px-3 py-2">
                        <div className="min-w-0">
                          <p className="truncate text-sm font-semibold text-slate-700">{img.styleLabel}</p>
                          <p className="truncate text-sm text-slate-600"><DateTimeBadge value={img.createdAt} variant="text" /></p>
                        </div>
                        <div className="flex shrink-0 gap-1">
                          <button
                            type="button"
                            className="flex h-11 w-11 items-center justify-center rounded-xl hover:bg-slate-100"
                            onClick={() => download(img)}
                            aria-label="Download"
                            title="Download"
                          >
                            <Emoji name="download" decorative />
                          </button>
                          <button
                            type="button"
                            className="flex h-11 w-11 items-center justify-center rounded-xl hover:bg-danger-50"
                            onClick={() => remove(img)}
                            disabled={deleting === img.id}
                            aria-label="Delete"
                            title="Delete"
                          >
                            <Emoji name="trash" decorative />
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
      )}
    </div>
  );
}
