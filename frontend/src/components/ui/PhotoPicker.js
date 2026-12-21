'use client';

import { useEffect, useRef, useState } from 'react';
import { PHOTO_ACCEPT, PHOTO_HINT, photoProblem } from '@/lib/media';
import Emoji from '@/components/ui/Emoji';
import SafeImage from '@/components/ui/SafeImage';

/**
 * Choose or drop one photo. Checks the type and size, shows the picture straight away (before the upload is done) and
 * calls onFile(file). `photoUrl` is the saved photo; `uploading` and `error` come from the form.
 */
export default function PhotoPicker({ label = 'Photo', photoUrl, onFile, onRemove, uploading = false, error, fallbackEmoji = 'camera' }) {
  const input = useRef(null);
  const [preview, setPreview] = useState('');
  const [problem, setProblem] = useState('');
  const [over, setOver] = useState(false);

  useEffect(() => () => {
    if (preview) URL.revokeObjectURL(preview);
  }, [preview]);

  function take(file) {
    if (!file) return;
    const reason = photoProblem(file);
    setProblem(reason);
    if (reason) return;
    setPreview(URL.createObjectURL(file));
    onFile(file);
  }

  const shown = preview || photoUrl;
  const message = problem || error;
  return (
    <div>
      <span className="label">{label}</span>
      <div
        onDragOver={(e) => {
          e.preventDefault();
          setOver(true);
        }}
        onDragLeave={() => setOver(false)}
        onDrop={(e) => {
          e.preventDefault();
          setOver(false);
          take(e.dataTransfer.files?.[0]);
        }}
        className={`flex flex-wrap items-center gap-4 rounded-2xl border-2 border-dashed p-4 transition ${
          over ? 'border-brand-600 bg-mint-100' : 'border-brand-200 bg-mint-50'
        }`}
      >
        <span className="relative">
          <SafeImage src={shown} alt={shown ? 'Your photo' : ''} fallbackEmoji={fallbackEmoji} className="h-28 w-28 rounded-2xl" />
          {uploading && (
            <span className="absolute inset-0 flex items-center justify-center rounded-2xl bg-white/70">
              <span className="h-8 w-8 animate-spin rounded-full border-4 border-brand-200 border-t-brand-700" />
            </span>
          )}
        </span>
        <div className="min-w-0 flex-1">
          <p className="font-bold text-slate-800" aria-live="polite">
            {uploading ? 'Uploading your photo' : message ? 'Please try again' : shown ? 'Looks great' : 'Add a photo'}
          </p>
          <p className="text-sm text-slate-600">{PHOTO_HINT} You can also drop it here.</p>
          <div className="mt-3 flex flex-wrap gap-2">
            <button type="button" className="btn-outline" onClick={() => input.current?.click()} disabled={uploading}>
              <Emoji name="camera" size={18} decorative />
              {shown ? 'Change photo' : 'Choose photo'}
            </button>
            {shown && onRemove && (
              <button
                type="button"
                className="btn-outline !border-transparent !text-danger-700"
                onClick={() => {
                  setPreview('');
                  onRemove();
                }}
              >
                Remove
              </button>
            )}
          </div>
        </div>
        <input
          ref={input}
          type="file"
          accept={PHOTO_ACCEPT}
          aria-label={label}
          className="sr-only"
          tabIndex={-1}
          onChange={(e) => {
            take(e.target.files?.[0]);
            e.target.value = '';
          }}
        />
      </div>
      {message && (
        <p role="alert" className="field-error">
          {message}
        </p>
      )}
    </div>
  );
}
