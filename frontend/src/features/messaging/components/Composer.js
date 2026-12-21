// Box to write a message or add a photo.
// Feature: Messages and group chat.
'use client';

import { forwardRef, useEffect, useImperativeHandle, useRef, useState } from 'react';
import { API_URL, getToken } from '@/lib/api';
import { MESSAGE_MAX, checkFile, previewOf } from '@/features/messaging/utils/chatFormat';
import { EmojiPicker, StickerPicker } from '@/features/messaging/components/Pickers';
import CloseButton from '@/components/ui/CloseButton';
import Emoji from '@/components/ui/Emoji';
import SafeImage from '@/components/ui/SafeImage';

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
      {error && <p role="alert" className="mb-2 rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>}
      {replyTo && (
        <div className="mb-2 flex items-center gap-2 rounded-lg border-l-4 border-brand-500 bg-mint-100 px-3 py-1.5 text-sm">
          <span className="min-w-0 flex-1 truncate">
            Replying to <b>{replyTo.mine ? 'yourself' : replyTo.sender?.displayName}</b>: {previewOf(replyTo)}
          </span>
          <CloseButton label="Cancel reply" onClick={onCancelReply} />
        </div>
      )}
      {attachment && (
        <div className="mb-2 flex items-center gap-3 rounded-lg bg-slate-50 p-2">
          {attachment.type === 'IMAGE' ? (
            <SafeImage src={attachment.url} alt="Selected photo" className="h-16 w-16 rounded-2xl" fallbackEmoji="picture" />
          ) : (
            <video src={attachment.url} className="h-16 w-24 rounded-lg bg-black object-cover" muted />
          )}
          <div className="min-w-0 flex-1 text-sm text-slate-600">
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
            <CloseButton label="Remove attachment" onClick={() => setAttachment(null)} />
          )}
        </div>
      )}
      <form
        className="flex flex-wrap items-end gap-2 sm:flex-nowrap"
        onSubmit={(e) => {
          e.preventDefault();
          if (canSend) send();
        }}
      >
        <div className="relative order-2 flex gap-1 sm:order-none">
          <button type="button" className="icon-btn" disabled={disabled}
            onClick={() => setPicker(picker === 'emoji' ? null : 'emoji')} aria-label="Emoji" aria-expanded={picker === 'emoji'}>
            <Emoji name="smile" decorative />
          </button>
          <button type="button" className="icon-btn" disabled={disabled}
            onClick={() => setPicker(picker === 'sticker' ? null : 'sticker')} aria-label="Stickers" aria-expanded={picker === 'sticker'}>
            <Emoji name="paw" decorative />
          </button>
          <button type="button" className="icon-btn" disabled={disabled || sending}
            onClick={() => fileRef.current?.click()} aria-label="Attach a photo or video">
            <Emoji name="paperclip" decorative />
          </button>
          <input
            ref={fileRef}
            type="file"
            className="hidden"
            aria-label="Photo or video"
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
        <div className="order-1 w-full min-w-0 sm:order-none sm:w-auto sm:flex-1">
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
            <p className={`mt-1 text-right text-sm ${tooLong ? 'font-bold text-danger-700' : 'text-slate-600'}`}>
              {text.length}/{MESSAGE_MAX}
            </p>
          )}
        </div>
        <button type="submit" className="btn-primary order-3 ml-auto sm:order-none" disabled={!canSend} aria-label="Send message">
          {sending ? (progress !== null ? `${Math.round(progress * 100)}%` : 'Sending…') : 'Send'}
        </button>
      </form>
    </div>
  );
});

export default Composer;
