'use client';

import { forwardRef, useEffect, useImperativeHandle, useRef, useState } from 'react';
import { API_URL, getToken } from '@/lib/api';
import { MESSAGE_MAX, checkFile, previewOf } from '@/lib/messenger/chatFormat';
import { EmojiPicker, StickerPicker } from '@/components/messenger/Pickers';

/** Uploads one file as the raw request body, reporting progress (0..1). Resolves to {type, url, publicId}. */
function uploadMedia(file, onProgress) {
  return new Promise((resolve, reject) => {
    const xhr = new XMLHttpRequest();
    xhr.open('POST', `${API_URL}/api/messenger/media?filename=${encodeURIComponent(file.name || 'file')}`);
    const token = getToken();
    if (token) xhr.setRequestHeader('Authorization', `Bearer ${token}`);
    xhr.setRequestHeader('Content-Type', file.type);
    xhr.upload.onprogress = (e) => e.lengthComputable && onProgress(e.loaded / e.total);
    xhr.onload = () => {
      let data = null;
      try {
        data = JSON.parse(xhr.responseText);
      } catch {
        // not JSON
      }
      if (xhr.status >= 200 && xhr.status < 300 && data) resolve(data);
      else {
        const field = data?.fieldErrors && Object.values(data.fieldErrors)[0];
        reject(new Error(field || data?.message || `Upload failed (${xhr.status})`));
      }
    };
    xhr.onerror = () => reject(new Error('Cannot reach the server. Is the backend running?'));
    xhr.send(file);
  });
}

/**
 * Message box: text with emoji, stickers, one photo or video with an optional caption (button or drag and drop on
 * the chat), and a reply bar. Enter sends, Shift+Enter makes a new line. onSend receives the request body.
 */
const Composer = forwardRef(function Composer({ disabled, replyTo, onCancelReply, onSend, onTyping, placeholder }, ref) {
  const [text, setText] = useState('');
  const [picker, setPicker] = useState(null); // 'emoji' | 'sticker' | null
  const [attachment, setAttachment] = useState(null); // {file, type, url}
  const [progress, setProgress] = useState(null);
  const [error, setError] = useState('');
  const [sending, setSending] = useState(false);
  const inputRef = useRef(null);
  const fileRef = useRef(null);
  const typingTimer = useRef(null);
  const lastTyping = useRef(0);

  useImperativeHandle(ref, () => ({
    attach: (file) => pick(file),
    focus: () => inputRef.current?.focus(),
  }));

  useEffect(() => () => attachment && URL.revokeObjectURL(attachment.url), [attachment]);
  useEffect(() => () => clearTimeout(typingTimer.current), []);
  useEffect(() => {
    if (replyTo) inputRef.current?.focus();
  }, [replyTo]);

  function pick(file) {
    const check = checkFile(file);
    if (check.error) {
      setError(check.error);
      return;
    }
    setError('');
    setAttachment({ file, type: check.type, url: URL.createObjectURL(file) });
    inputRef.current?.focus();
  }

  function typing(value) {
    setText(value);
    const now = Date.now();
    if (value && now - lastTyping.current > 3000) {
      lastTyping.current = now;
      onTyping?.(true);
    }
    clearTimeout(typingTimer.current);
    typingTimer.current = setTimeout(() => {
      lastTyping.current = 0;
      onTyping?.(false);
    }, 4000);
  }

  function insertEmoji(e) {
    const el = inputRef.current;
    const start = el?.selectionStart ?? text.length;
    const end = el?.selectionEnd ?? text.length;
    const next = text.slice(0, start) + e + text.slice(end);
    setText(next);
    requestAnimationFrame(() => {
      el?.focus();
      el?.setSelectionRange(start + e.length, start + e.length);
    });
  }

  const trimmed = text.trim();
  const tooLong = text.length > MESSAGE_MAX;
  const canSend = !disabled && !sending && !tooLong && (trimmed.length > 0 || attachment);

  async function send(extra) {
    if (sending) return;
    setError('');
    setSending(true);
    const reply = replyTo ? { replyToMessageId: replyTo.id } : {};
    try {
      if (extra) {
        await onSend({ ...extra, ...reply });
      } else if (attachment) {
        setProgress(0);
        const up = await uploadMedia(attachment.file, setProgress);
        await onSend({
          messageType: attachment.type,
          body: trimmed,
          mediaUrl: up.url,
          mediaPublicId: up.publicId,
          ...reply,
        });
        setAttachment(null);
        setText('');
      } else {
        await onSend({ messageType: 'TEXT', body: trimmed, ...reply });
        setText('');
      }
      onTyping?.(false);
      lastTyping.current = 0;
    } catch (e) {
      setError(e.message);
    } finally {
      setSending(false);
      setProgress(null);
      inputRef.current?.focus();
    }
  }

  return (
    <div className="border-t border-slate-100 bg-white p-3">
      {error && <p className="mb-2 rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}
      {replyTo && (
        <div className="mb-2 flex items-center gap-2 rounded-lg border-l-4 border-brand-500 bg-brand-50/60 px-3 py-1.5 text-xs">
          <span className="min-w-0 flex-1 truncate">
            Replying to <b>{replyTo.mine ? 'yourself' : replyTo.sender?.displayName}</b>: {previewOf(replyTo)}
          </span>
          <button type="button" className="text-slate-500 hover:text-slate-800" onClick={onCancelReply} aria-label="Cancel reply">
            ×
          </button>
        </div>
      )}
      {attachment && (
        <div className="mb-2 flex items-center gap-3 rounded-lg bg-slate-50 p-2">
          {attachment.type === 'IMAGE' ? (
            // eslint-disable-next-line @next/next/no-img-element
            <img src={attachment.url} alt="Selected photo" className="h-16 w-16 rounded-lg object-cover" />
          ) : (
            <video src={attachment.url} className="h-16 w-24 rounded-lg bg-black object-cover" muted />
          )}
          <div className="min-w-0 flex-1 text-xs text-slate-600">
            <p className="truncate font-semibold">{attachment.file.name}</p>
            <p>{(attachment.file.size / (1024 * 1024)).toFixed(1)} MB · add a caption below (optional)</p>
            {progress !== null && (
              <div className="mt-1 h-1.5 overflow-hidden rounded-full bg-slate-200" role="progressbar"
                aria-valuemin={0} aria-valuemax={100} aria-valuenow={Math.round(progress * 100)}>
                <div className="h-full bg-brand-600 transition-all" style={{ width: `${Math.round(progress * 100)}%` }} />
              </div>
            )}
          </div>
          {!sending && (
            <button type="button" className="text-lg text-slate-400 hover:text-slate-700" onClick={() => setAttachment(null)}
              aria-label="Remove attachment">
              ×
            </button>
          )}
        </div>
      )}
      <form
        className="flex items-end gap-2"
        onSubmit={(e) => {
          e.preventDefault();
          if (canSend) send();
        }}
      >
        <div className="relative flex gap-1">
          <button type="button" className="rounded-lg px-2 py-2 text-lg hover:bg-slate-100" disabled={disabled}
            onClick={() => setPicker(picker === 'emoji' ? null : 'emoji')} aria-label="Emoji" aria-expanded={picker === 'emoji'}>
            🙂
          </button>
          <button type="button" className="rounded-lg px-2 py-2 text-lg hover:bg-slate-100" disabled={disabled}
            onClick={() => setPicker(picker === 'sticker' ? null : 'sticker')} aria-label="Stickers" aria-expanded={picker === 'sticker'}>
            🐾
          </button>
          <button type="button" className="rounded-lg px-2 py-2 text-lg hover:bg-slate-100" disabled={disabled || sending}
            onClick={() => fileRef.current?.click()} aria-label="Attach a photo or video">
            📎
          </button>
          <input
            ref={fileRef}
            type="file"
            className="hidden"
            accept="image/jpeg,image/png,image/webp,video/mp4,video/webm"
            onChange={(e) => {
              if (e.target.files?.[0]) pick(e.target.files[0]);
              e.target.value = '';
            }}
          />
          {picker === 'emoji' && <EmojiPicker onPick={insertEmoji} onClose={() => setPicker(null)} />}
          {picker === 'sticker' && (
            <StickerPicker
              onClose={() => setPicker(null)}
              onPick={(key) => {
                setPicker(null);
                send({ messageType: 'STICKER', stickerKey: key });
              }}
            />
          )}
        </div>
        <div className="min-w-0 flex-1">
          <label htmlFor="chat-input" className="sr-only">
            Message
          </label>
          <textarea
            id="chat-input"
            ref={inputRef}
            rows={1}
            className="input max-h-32 resize-none"
            placeholder={placeholder || 'Write a message… (Enter to send)'}
            value={text}
            disabled={disabled}
            onChange={(e) => typing(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter' && !e.shiftKey && !e.nativeEvent.isComposing) {
                e.preventDefault();
                if (canSend) send();
              }
            }}
            onPaste={(e) => {
              const file = e.clipboardData?.files?.[0];
              if (file) {
                e.preventDefault();
                pick(file);
              }
            }}
          />
          {text.length > MESSAGE_MAX * 0.8 && (
            <p className={`mt-1 text-right text-[11px] ${tooLong ? 'font-bold text-red-600' : 'text-slate-400'}`}>
              {text.length}/{MESSAGE_MAX}
            </p>
          )}
        </div>
        <button type="submit" className="btn-primary" disabled={!canSend} aria-label="Send message">
          {sending ? (progress !== null ? `${Math.round(progress * 100)}%` : 'Sending…') : 'Send'}
        </button>
      </form>
    </div>
  );
});

export default Composer;
