'use client';

import { useEffect, useRef, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import {
  ACCEPT,
  LIMITS,
  POSTS_API,
  SPECIES,
  checkFile,
  formatBytes,
  normaliseTag,
  uploadPostMedia,
} from '@/lib/postFormat';
import FieldError from '@/components/communities/FieldError';

let nextKey = 1;

/** An item already on the post (edit) or a file the user just picked. */
function fromExisting(m) {
  return { key: `m${m.id}`, id: m.id, type: m.type, url: m.url, previewUrl: m.url, status: 'done', progress: 100 };
}

/**
 * Create or edit a pet post. Files upload as soon as they are added (with progress), and the post is saved with the
 * uploaded URLs. `initial` is the post when editing. The pet is chosen only when creating.
 */
export default function PostForm({ initial, onSaved }) {
  const editing = Boolean(initial);
  const [caption, setCaption] = useState(initial?.caption || '');
  const [petId, setPetId] = useState('');
  const [petName, setPetName] = useState('');
  const [species, setSpecies] = useState('');
  const [tags, setTags] = useState(initial?.tags || []);
  const [tagInput, setTagInput] = useState('');
  const [items, setItems] = useState(() => (initial?.media || []).map(fromExisting));
  const [pets, setPets] = useState([]);
  const [petsError, setPetsError] = useState('');
  const [dragOver, setDragOver] = useState(false);
  const [fileMessages, setFileMessages] = useState([]);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const fileInput = useRef(null);
  const previews = useRef([]);

  useEffect(() => {
    if (editing) return undefined;
    let cancelled = false;
    api('/api/pets')
      .then((list) => !cancelled && setPets(list || []))
      .catch((e) => !cancelled && setPetsError(e.message));
    return () => {
      cancelled = true;
    };
  }, [editing]);

  // Free the local preview URLs when leaving the page
  useEffect(() => () => previews.current.forEach((u) => URL.revokeObjectURL(u)), []);

  const uploading = items.some((i) => i.status === 'uploading');
  const ready = items.filter((i) => i.status === 'done');
  const videoCount = items.filter((i) => i.type === 'VIDEO' && i.status !== 'error').length;
  const selectedPet = pets.find((p) => String(p.id) === String(petId));

  function update(key, patch) {
    setItems((list) => list.map((i) => (i.key === key ? { ...i, ...patch } : i)));
  }

  function addFiles(fileList) {
    const files = Array.from(fileList || []);
    if (!files.length) return;
    const messages = [];
    let slots = LIMITS.media - items.filter((i) => i.status !== 'error').length;
    let videos = videoCount;
    const accepted = [];
    for (const file of files) {
      const check = checkFile(file);
      if (check.error) {
        messages.push(check.error);
        continue;
      }
      if (slots <= 0) {
        messages.push(`A post can have at most ${LIMITS.media} photos or videos. ${file.name} was not added.`);
        continue;
      }
      if (check.type === 'VIDEO' && videos >= LIMITS.videos) {
        messages.push(`A post can have only one video. ${file.name} was not added.`);
        continue;
      }
      if (check.type === 'VIDEO') videos += 1;
      slots -= 1;
      const previewUrl = URL.createObjectURL(file);
      previews.current.push(previewUrl);
      accepted.push({ key: `f${nextKey++}`, file, type: check.type, previewUrl, status: 'uploading', progress: 0 });
    }
    setFileMessages(messages);
    if (!accepted.length) return;
    setItems((list) => [...list, ...accepted]);
    accepted.forEach(startUpload);
  }

  async function startUpload(item) {
    update(item.key, { status: 'uploading', progress: 0, error: '' });
    try {
      const res = await uploadPostMedia(item.file, (progress) => update(item.key, { progress }));
      update(item.key, { status: 'done', progress: 100, url: res.url, publicId: res.publicId, type: res.type });
    } catch (e) {
      update(item.key, { status: 'error', error: e.fieldErrors?.file || e.message });
    }
  }

  function removeItem(key) {
    setItems((list) => list.filter((i) => i.key !== key));
  }

  function move(key, delta) {
    setItems((list) => {
      const i = list.findIndex((x) => x.key === key);
      const j = i + delta;
      if (i < 0 || j < 0 || j >= list.length) return list;
      const copy = [...list];
      [copy[i], copy[j]] = [copy[j], copy[i]];
      return copy;
    });
  }

  function addTag(raw) {
    const parts = raw.split(/[,\s]+/).filter(Boolean);
    let next = [...tags];
    for (const part of parts) {
      const t = normaliseTag(part);
      if (!t) {
        setFieldErrors((f) => ({ ...f, tags: 'Tags can use letters, numbers and dashes (up to 24 characters each).' }));
        return;
      }
      if (!next.includes(t)) {
        if (next.length >= LIMITS.tags) {
          setFieldErrors((f) => ({ ...f, tags: `Use at most ${LIMITS.tags} tags.` }));
          break;
        }
        next = [...next, t];
      }
    }
    setTags(next);
    setTagInput('');
    setFieldErrors(({ tags: _drop, ...rest }) => rest);
  }

  function validate() {
    const errors = {};
    const text = caption.trim();
    if (!text) errors.caption = 'Caption is required.';
    else if (text.length > LIMITS.caption) errors.caption = `Caption must be at most ${LIMITS.caption} characters.`;
    else if (ready.length === 0 && text.length < LIMITS.captionWithoutMedia)
      errors.caption = `Add a photo or video, or write a caption of at least ${LIMITS.captionWithoutMedia} characters.`;
    if (items.some((i) => i.status === 'error')) errors.media = 'Remove the files that failed to upload, or try them again.';
    return errors;
  }

  async function handleSubmit(e) {
    e.preventDefault();
    if (uploading) return;
    const pendingTag = tagInput.trim();
    const finalTags = pendingTag && normaliseTag(pendingTag) && tags.length < LIMITS.tags
      ? [...new Set([...tags, normaliseTag(pendingTag)])]
      : tags;
    const errors = validate();
    setFieldErrors(errors);
    if (Object.keys(errors).length) {
      setError(Object.values(errors)[0]);
      return;
    }
    setError('');
    setSaving(true);
    const media = ready.map((i) => ({ id: i.id ?? null, type: i.type, url: i.url, publicId: i.publicId ?? null }));
    try {
      const saved = editing
        ? await api(`${POSTS_API}/${initial.id}`, { method: 'PUT', body: { caption: caption.trim(), tags: finalTags, media } })
        : await api(POSTS_API, {
            method: 'POST',
            body: {
              caption: caption.trim(),
              petId: petId ? Number(petId) : null,
              petName: petId ? null : petName.trim() || null,
              species: petId ? null : species || null,
              tags: finalTags,
              media,
            },
          });
      onSaved(saved);
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
      setSaving(false);
    }
  }

  return (
    <form onSubmit={handleSubmit} className="card space-y-5 p-5 sm:p-6" noValidate>
      <div>
        <span className="badge bg-brand-50 text-brand-700">Module 2 · Pet Posts</span>
        <h1 className="mt-2 text-2xl font-extrabold text-slate-900">{editing ? 'Edit your post' : 'Share a moment'}</h1>
        <p className="text-sm text-slate-500">
          Photos, a short video and a few words about your pet. Everyone logged in to Pettis can see it.
        </p>
      </div>

      <div>
        <label htmlFor="post-caption" className="label">
          Caption *
        </label>
        <textarea
          id="post-caption"
          className="input resize-y"
          rows={4}
          value={caption}
          onChange={(e) => setCaption(e.target.value)}
          placeholder="What is your pet up to today?"
          aria-invalid={Boolean(fieldErrors.caption)}
          aria-describedby="post-caption-error"
        />
        <div className="flex justify-between gap-2">
          <FieldError id="post-caption-error" message={fieldErrors.caption} />
          <span className={`ml-auto mt-1 text-[11px] ${caption.length > LIMITS.caption ? 'font-bold text-red-600' : 'text-slate-400'}`}>
            {caption.length}/{LIMITS.caption}
          </span>
        </div>
      </div>

      {editing ? (
        (initial.petName || initial.species) && (
          <p className="rounded-lg bg-slate-50 px-3 py-2 text-sm text-slate-600">
            Pet: <strong>{initial.petName || 'Not named'}</strong>
            {initial.species ? ` · ${initial.species}` : ''}
          </p>
        )
      ) : (
        <div className="grid gap-4 sm:grid-cols-3">
          <div className="sm:col-span-1">
            <label htmlFor="post-pet" className="label">
              Your pet
            </label>
            <select id="post-pet" className="input" value={petId} onChange={(e) => setPetId(e.target.value)}>
              <option value="">Not one of my pets / none</option>
              {pets.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.name} ({p.species})
                </option>
              ))}
            </select>
            {petsError && <p className="mt-1 text-xs text-amber-700">Your pets could not be loaded: {petsError}</p>}
            <FieldError message={fieldErrors.petId} />
          </div>
          {selectedPet ? (
            <p className="self-end rounded-lg bg-brand-50 px-3 py-2.5 text-sm text-brand-800 sm:col-span-2">
              The post will show <strong>{selectedPet.name}</strong> · {selectedPet.species}.
            </p>
          ) : (
            <>
              <div>
                <label htmlFor="post-pet-name" className="label">
                  Pet name
                </label>
                <input
                  id="post-pet-name"
                  className="input"
                  maxLength={60}
                  value={petName}
                  onChange={(e) => setPetName(e.target.value)}
                  placeholder="Optional"
                />
              </div>
              <div>
                <label htmlFor="post-species" className="label">
                  Species
                </label>
                <select id="post-species" className="input" value={species} onChange={(e) => setSpecies(e.target.value)}>
                  <option value="">Not set</option>
                  {SPECIES.map((s) => (
                    <option key={s}>{s}</option>
                  ))}
                </select>
              </div>
            </>
          )}
        </div>
      )}

      <div>
        <label htmlFor="post-tags" className="label">
          Tags <span className="font-normal text-slate-400">(up to {LIMITS.tags}, press Enter or comma)</span>
        </label>
        <div className="flex flex-wrap items-center gap-1.5 rounded-lg border border-slate-200 bg-slate-50 px-2 py-1.5 focus-within:border-brand-500 focus-within:bg-white focus-within:ring-2 focus-within:ring-brand-500/20">
          {tags.map((t) => (
            <span key={t} className="inline-flex items-center gap-1 rounded-full bg-brand-50 px-2 py-0.5 text-xs font-semibold text-brand-700">
              #{t}
              <button
                type="button"
                onClick={() => setTags((list) => list.filter((x) => x !== t))}
                className="text-brand-500 hover:text-brand-800"
                aria-label={`Remove tag ${t}`}
              >
                ×
              </button>
            </span>
          ))}
          <input
            id="post-tags"
            className="min-w-[8rem] flex-1 bg-transparent px-1 py-1 text-sm outline-none placeholder:text-slate-400"
            value={tagInput}
            disabled={tags.length >= LIMITS.tags}
            onChange={(e) => setTagInput(e.target.value)}
            onKeyDown={(e) => {
              if ((e.key === 'Enter' || e.key === ',') && tagInput.trim()) {
                e.preventDefault();
                addTag(tagInput);
              } else if (e.key === 'Backspace' && !tagInput && tags.length) {
                setTags((list) => list.slice(0, -1));
              }
            }}
            onBlur={() => tagInput.trim() && addTag(tagInput)}
            placeholder={tags.length >= LIMITS.tags ? 'Tag limit reached' : 'walk, puppy, birthday'}
            aria-describedby="post-tags-error"
          />
        </div>
        <FieldError id="post-tags-error" message={fieldErrors.tags} />
      </div>

      <div>
        <span className="label" id="post-media-label">
          Photos and video <span className="font-normal text-slate-400">({items.length}/{LIMITS.media})</span>
        </span>
        <div
          role="button"
          tabIndex={0}
          aria-labelledby="post-media-label"
          aria-describedby="post-media-help"
          onClick={() => fileInput.current?.click()}
          onKeyDown={(e) => {
            if (e.key === 'Enter' || e.key === ' ') {
              e.preventDefault();
              fileInput.current?.click();
            }
          }}
          onDragOver={(e) => {
            e.preventDefault();
            setDragOver(true);
          }}
          onDragLeave={() => setDragOver(false)}
          onDrop={(e) => {
            e.preventDefault();
            setDragOver(false);
            addFiles(e.dataTransfer.files);
          }}
          className={`flex cursor-pointer flex-col items-center gap-1 rounded-xl border-2 border-dashed px-4 py-7 text-center transition focus:outline-none focus-visible:ring-2 focus-visible:ring-brand-500/40 ${
            dragOver ? 'border-brand-500 bg-brand-50' : 'border-brand-200 bg-brand-50/40 hover:bg-brand-50'
          }`}
        >
          <span className="text-2xl" aria-hidden>
            📷
          </span>
          <p className="text-sm font-semibold text-slate-700">Drag & drop photos or a video, or click to browse</p>
          <p id="post-media-help" className="text-xs text-slate-500">
            JPG, PNG or WEBP up to 5 MB · one MP4 or WEBM video up to 25 MB · at most {LIMITS.media} files
          </p>
        </div>
        <input
          ref={fileInput}
          type="file"
          accept={ACCEPT}
          multiple
          className="hidden"
          onChange={(e) => {
            addFiles(e.target.files);
            e.target.value = '';
          }}
        />
        {fileMessages.length > 0 && (
          <ul role="alert" className="mt-2 space-y-1 rounded-lg bg-amber-50 px-3 py-2 text-xs text-amber-800">
            {fileMessages.map((m) => (
              <li key={m}>{m}</li>
            ))}
          </ul>
        )}
        <FieldError message={fieldErrors.media} />

        {items.length > 0 && (
          <ul className="mt-3 grid grid-cols-2 gap-3 sm:grid-cols-3">
            {items.map((item, idx) => (
              <li key={item.key} className="relative overflow-hidden rounded-xl bg-slate-100 ring-1 ring-black/5">
                <div className="aspect-square">
                  {item.type === 'VIDEO' ? (
                    <video src={item.previewUrl} muted preload="metadata" className="h-full w-full object-cover" aria-label="Video preview" />
                  ) : (
                    // eslint-disable-next-line @next/next/no-img-element
                    <img src={item.previewUrl} alt={`Preview ${idx + 1}`} className="h-full w-full object-cover" />
                  )}
                </div>
                {item.type === 'VIDEO' && (
                  <span className="absolute left-2 top-2 rounded-full bg-black/60 px-2 py-0.5 text-[10px] font-bold text-white">VIDEO</span>
                )}
                <button
                  type="button"
                  onClick={() => removeItem(item.key)}
                  className="absolute right-2 top-2 flex h-7 w-7 items-center justify-center rounded-full bg-white/90 text-base font-bold text-slate-700 shadow hover:bg-white"
                  aria-label={`Remove item ${idx + 1}`}
                >
                  ×
                </button>
                <div className="absolute bottom-0 left-0 right-0 bg-gradient-to-t from-black/70 to-transparent p-2 text-[11px] text-white">
                  {item.status === 'uploading' && (
                    <div>
                      <div className="mb-1 flex justify-between">
                        <span>Uploading…</span>
                        <span>{item.progress}%</span>
                      </div>
                      <div className="h-1.5 overflow-hidden rounded-full bg-white/30" role="progressbar" aria-valuenow={item.progress} aria-valuemin={0} aria-valuemax={100} aria-label={`Upload progress for item ${idx + 1}`}>
                        <div className="h-full rounded-full bg-white transition-all" style={{ width: `${item.progress}%` }} />
                      </div>
                    </div>
                  )}
                  {item.status === 'done' && (
                    <div className="flex items-center justify-between gap-1">
                      <span>{item.file ? formatBytes(item.file.size) : 'Uploaded'}</span>
                      <span className="flex gap-1">
                        <button type="button" onClick={() => move(item.key, -1)} disabled={idx === 0} className="rounded bg-white/20 px-1.5 disabled:opacity-30" aria-label={`Move item ${idx + 1} earlier`}>
                          ←
                        </button>
                        <button type="button" onClick={() => move(item.key, 1)} disabled={idx === items.length - 1} className="rounded bg-white/20 px-1.5 disabled:opacity-30" aria-label={`Move item ${idx + 1} later`}>
                          →
                        </button>
                      </span>
                    </div>
                  )}
                  {item.status === 'error' && (
                    <div className="space-y-1">
                      <p className="font-semibold text-red-200">{item.error}</p>
                      <button type="button" onClick={() => startUpload(item)} className="rounded bg-white/20 px-2 py-0.5 font-semibold">
                        Try again
                      </button>
                    </div>
                  )}
                </div>
              </li>
            ))}
          </ul>
        )}
      </div>

      {error && (
        <p role="alert" className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">
          {error}
        </p>
      )}

      <div className="flex flex-wrap items-center justify-end gap-2">
        <Link href={editing ? `/posts/${initial.id}` : '/posts'} className="btn-outline">
          Cancel
        </Link>
        <button type="submit" className="btn-primary" disabled={saving || uploading}>
          {uploading ? 'Waiting for uploads…' : saving ? 'Saving…' : editing ? 'Save changes' : 'Share post'}
        </button>
      </div>
    </form>
  );
}
