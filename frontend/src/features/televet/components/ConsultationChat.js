// Chat between an owner and a vet.
// Feature: Tele-Vet.
// Patient communication.
// FLOW: Send -> POST /api/consultations/{id}/messages -> ConsultationService.send -> table consultation_messages.
//       The other person's browser asks for new messages every 5 seconds (GET .../messages?afterId=...).
'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import { api } from '@/lib/api';
import { PHOTO_ACCEPT, mediaUrl, photoProblem } from '@/lib/media';
import Emoji from '@/components/ui/Emoji';
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import SafeImage from '@/components/ui/SafeImage';

// MODIFY: how often to look for new messages, and the longest message (also in ConsultationService.send)
const POLL_MS = 5000;
const MAX_LEN = 1000;

/**
 * Consultation chat over REST. While the consultation is ACCEPTED it polls for new messages every 5 seconds (paused
 * while the browser tab is hidden); otherwise it shows the history once and stays read-only.
 */
export default function ConsultationChat({ consultationId, open }) {
  const [messages, setMessages] = useState([]);
  const [loaded, setLoaded] = useState(false);
  const [error, setError] = useState('');
  const [text, setText] = useState('');
  const [sending, setSending] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [preview, setPreview] = useState(''); // the chosen photo, shown at once while it uploads
  const [sendError, setSendError] = useState('');
  const lastIdRef = useRef(0);
  const busyRef = useRef(false);
  const listRef = useRef(null);
  const fileRef = useRef(null);

  // Adds new messages to the list and skips the ones already shown
  const append = useCallback((incoming) => {
    if (!incoming.length) return;
    setMessages((list) => {
      const seen = new Set(list.map((m) => m.id));
      const fresh = incoming.filter((m) => !seen.has(m.id));
      return fresh.length ? [...list, ...fresh] : list;
    });
    lastIdRef.current = Math.max(lastIdRef.current, ...incoming.map((m) => m.id));
  }, []);

  const markRead = useCallback(() => {
    api(`/api/consultations/${consultationId}/read`, { method: 'PATCH' }).catch(() => {});
  }, [consultationId]);

  const fetchNew = useCallback(async () => {
    if (busyRef.current) return;
    busyRef.current = true;
    try {
      const list = await api(`/api/consultations/${consultationId}/messages?afterId=${lastIdRef.current}`);
      append(list);
      setError('');
      if (list.some((m) => !m.mine)) markRead();
    } catch (e) {
      setError(e.message);
    } finally {
      busyRef.current = false;
      setLoaded(true);
    }
  }, [consultationId, append, markRead]);

  // First load (history), and a read marker so the unread badge clears
  useEffect(() => {
    lastIdRef.current = 0;
    setMessages([]);
    setLoaded(false);
    fetchNew().then(markRead);
  }, [consultationId, fetchNew, markRead]);

  // Poll only while the chat is open; pause while the tab is hidden and catch up when it is shown again
  useEffect(() => {
    if (!open) return undefined;
    const tick = () => {
      if (document.visibilityState === 'visible') fetchNew();
    };
    const timer = setInterval(tick, POLL_MS);
    const onVisible = () => document.visibilityState === 'visible' && fetchNew();
    document.addEventListener('visibilitychange', onVisible);
    return () => {
      clearInterval(timer);
      document.removeEventListener('visibilitychange', onVisible);
    };
  }, [open, fetchNew]);

  // Keep the newest message in view
  useEffect(() => {
    const el = listRef.current;
    if (el) el.scrollTop = el.scrollHeight;
  }, [messages.length]);

  // Sends one message, used by the text box and by the photo button
  async function send(body, imageUrl) {
    setSendError('');
    setSending(true);
    try {
      const m = await api(`/api/consultations/${consultationId}/messages`, {
        method: 'POST',
        body: { body, imageUrl: imageUrl || null },
      });
      append([m]);
      return true;
    } catch (e) {
      setSendError(e.fieldErrors?.body || e.fieldErrors?.imageUrl || e.message);
      return false;
    } finally {
      setSending(false);
    }
  }

  async function submit(e) {
    e.preventDefault();
    const body = text.trim();
    if (!body) return;
    if (await send(body, null)) setText('');
  }

  // Uploads the photo first, then sends its address as a message
  async function attach(e) {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    const problem = photoProblem(file);
    if (problem) {
      setSendError(problem);
      return;
    }
    const local = URL.createObjectURL(file);
    setPreview(local);
    setSendError('');
    setUploading(true);
    try {
      const fd = new FormData();
      fd.append('file', file);
      const { url } = await api(`/api/consultations/${consultationId}/photo`, { method: 'POST', body: fd });
      if (await send(text.trim(), url)) setText('');
    } catch (err) {
      setSendError(err.message);
    } finally {
      setUploading(false);
      setPreview('');
      URL.revokeObjectURL(local);
    }
  }

  return (
    <section className="card flex flex-col p-0">
      <div className="flex items-center justify-between border-b border-slate-100 px-4 py-3">
        <h2 className="font-bold text-brand-900">Chat</h2>
        {open ? (
          <span className="flex items-center gap-1 text-sm text-brand-800">
            <span className="h-2 w-2 rounded-full bg-brand-600" aria-hidden="true" /> Live
          </span>
        ) : (
          <span className="text-sm text-slate-600">Read only</span>
        )}
      </div>

      <div ref={listRef} className="h-80 space-y-2 overflow-y-auto bg-mint-50 px-4 py-3" aria-live="polite">
        {!loaded ? (
          <p className="py-10 text-center text-sm text-slate-600">Loading messages...</p>
        ) : messages.length === 0 ? (
          <p className="py-10 text-center text-sm text-slate-600">
            {open ? 'No messages yet. Say hello and share any details or photos.' : 'No messages in this consultation.'}
          </p>
        ) : (
          messages.map((m) => (
            <div key={m.id} className={`flex ${m.mine ? 'justify-end' : 'justify-start'}`}>
              <div
                className={`max-w-[80%] rounded-2xl px-3 py-2 text-sm shadow-sm ${
                  m.mine ? 'bg-brand-700 text-white' : 'bg-white text-slate-800 ring-1 ring-slate-200'
                }`}
              >
                {!m.mine && <p className="text-sm font-semibold text-brand-700">{m.senderName}</p>}
                {m.imageUrl && (
                  <a href={mediaUrl(m.imageUrl)} target="_blank" rel="noopener noreferrer">
                    <SafeImage src={m.imageUrl} alt="Shared photo" className="mt-1 h-48 w-64 max-w-full rounded-2xl" fallbackEmoji="picture" />
                  </a>
                )}
                {m.body && <p className="whitespace-pre-line break-words">{m.body}</p>}
                <p className={`mt-0.5 text-right text-sm ${m.mine ? 'text-brand-100' : 'text-slate-600'}`}>
                  <DateTimeBadge value={m.createdAt} variant="text" />
                </p>
              </div>
            </div>
          ))
        )}
        {preview && (
          <div className="flex justify-end">
            <SafeImage src={preview} alt="Your photo is being sent" className="h-48 w-64 max-w-full rounded-2xl opacity-60" fallbackEmoji="picture" />
          </div>
        )}
      </div>

      {error && <p className="px-4 pt-2 text-sm text-danger-700">{error}</p>}

      {open ? (
        <form onSubmit={submit} className="space-y-2 border-t border-slate-100 p-3">
          <div className="flex items-end gap-2">
            <button
              type="button"
              className="btn-outline"
              onClick={() => fileRef.current?.click()}
              disabled={uploading || sending}
              aria-label="Attach a photo"
              title="Attach a photo"
            >
              {uploading ? '...' : <Emoji name="camera" decorative />}
            </button>
            <input ref={fileRef} type="file" accept={PHOTO_ACCEPT} aria-label="Choose a photo" className="hidden" onChange={attach} />
            <textarea
              className="input min-h-[2.75rem] flex-1 resize-none"
              rows={1}
              value={text}
              maxLength={MAX_LEN}
              onChange={(e) => setText(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter' && !e.shiftKey) {
                  e.preventDefault();
                  submit(e);
                }
              }}
              placeholder="Write a message..."
              aria-label="Message"
            />
            <button type="submit" className="btn-primary" disabled={sending || uploading || !text.trim()}>
              Send
            </button>
          </div>
          {/* MODIFY: new button in the chat, for example a ready-made answer:
              <button type="button" className="btn-outline" onClick={() => send('Thank you!')}>Say thank you</button> */}
          <div className="flex justify-between text-sm">
            <span className="text-danger-700">{sendError}</span>
            <span className="text-slate-600">
              {text.length}/{MAX_LEN}
            </span>
          </div>
        </form>
      ) : (
        <p className="border-t border-slate-100 px-4 py-3 text-sm text-slate-600">
          Chat is open only while the consultation is accepted.
        </p>
      )}
    </section>
  );
}
