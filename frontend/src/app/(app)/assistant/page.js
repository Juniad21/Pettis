'use client';

import { useEffect, useRef, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import RichText from '@/components/RichText';
import Spinner from '@/components/Spinner';

const MAX_LENGTH = 1000;

function suggestionsFor(name) {
  const pet = name || 'my pet';
  return [
    `What should I feed ${pet}?`,
    `How much exercise does ${pet} need?`,
    `How often should I groom ${pet}?`,
    `How do I protect ${pet} from fleas and ticks?`,
  ];
}

function formatTime(iso) {
  if (!iso) return '';
  return new Date(iso).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
}

export default function AssistantPage() {
  const { user } = useAuth();
  const [status, setStatus] = useState(null);
  const [pets, setPets] = useState([]);
  const [petId, setPetId] = useState('');
  const [messages, setMessages] = useState([]);
  const [input, setInput] = useState('');
  const [loading, setLoading] = useState(true);
  const [sending, setSending] = useState(false);
  const [clearing, setClearing] = useState(false);
  const [error, setError] = useState('');
  const scrollRef = useRef(null);
  const inputRef = useRef(null);

  useEffect(() => {
    api('/api/assistant/status')
      .then(setStatus)
      .catch(() => setStatus({ aiConfigured: false, model: null }));
    api('/api/pets')
      .then(setPets)
      .catch((e) => setError(e.message));
    api('/api/assistant/history')
      .then(setMessages)
      .catch((e) => setError(e.message))
      .finally(() => setLoading(false));
  }, []);

  // Keep the newest message in view (scrolls the chat box, not the page)
  useEffect(() => {
    const box = scrollRef.current;
    if (box) box.scrollTop = box.scrollHeight;
  }, [messages, sending]);

  const selectedPet = pets.find((p) => String(p.id) === petId);
  const trimmed = input.trim();
  const tooLong = input.length > MAX_LENGTH;
  const canSend = !sending && trimmed.length > 0 && !tooLong;

  async function send(text) {
    const question = (text ?? input).trim();
    if (sending || !question || question.length > MAX_LENGTH) return;

    const pending = {
      id: `pending-${Date.now()}`,
      role: 'USER',
      content: question,
      petId: selectedPet?.id ?? null,
      petName: selectedPet?.name ?? null,
      fallback: false,
      createdAt: new Date().toISOString(),
      pending: true,
    };
    setMessages((list) => [...list, pending]);
    setInput('');
    setError('');
    setSending(true);
    try {
      const res = await api('/api/assistant/chat', {
        method: 'POST',
        body: { message: question, petId: selectedPet ? selectedPet.id : null },
      });
      setMessages((list) => [...list.filter((m) => m.id !== pending.id), res.userMessage, res.reply]);
    } catch (e) {
      setMessages((list) => list.filter((m) => m.id !== pending.id));
      setInput(question);
      setError(e.message || 'The assistant could not answer. Please try again.');
    } finally {
      setSending(false);
      inputRef.current?.focus();
    }
  }

  function onKeyDown(e) {
    if (e.key === 'Enter' && !e.shiftKey && !e.nativeEvent.isComposing) {
      e.preventDefault();
      if (canSend) send();
    }
  }

  async function clearChat() {
    if (!window.confirm('Clear the whole chat history? This cannot be undone.')) return;
    setClearing(true);
    setError('');
    try {
      await api('/api/assistant/history', { method: 'DELETE' });
      setMessages([]);
    } catch (e) {
      setError(e.message);
    } finally {
      setClearing(false);
    }
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div className="min-w-0">
          <span className="badge bg-brand-50 text-brand-700">Module · AI Pet Assistant</span>
          <h1 className="mt-2 text-3xl font-extrabold text-slate-900">AI Pet Assistant</h1>
          <p className="text-sm text-slate-500">
            Hi {user.fullName.split(' ')[0]}! Ask anything about caring for your pets. Answers use your saved pet
            profiles.
          </p>
        </div>
        <StatusBadge status={status} />
      </div>

      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex min-w-0 flex-wrap items-center gap-2">
          <label htmlFor="pet-select" className="text-xs font-semibold text-slate-600">
            Asking about
          </label>
          <select
            id="pet-select"
            className="input !w-auto max-w-full !py-2"
            value={petId}
            onChange={(e) => setPetId(e.target.value)}
            disabled={sending}
          >
            <option value="">All my pets</option>
            {pets.map((p) => (
              <option key={p.id} value={String(p.id)}>
                {p.name} ({p.species})
              </option>
            ))}
          </select>
        </div>
        <button
          type="button"
          className="btn-outline !py-2 text-xs"
          onClick={clearChat}
          disabled={clearing || sending || messages.length === 0}
        >
          {clearing ? 'Clearing…' : 'Clear chat'}
        </button>
      </div>

      <section className="card flex flex-col overflow-hidden">
        <div
          ref={scrollRef}
          className="h-[60vh] min-h-[320px] space-y-4 overflow-y-auto bg-slate-50/60 p-3 sm:p-5"
          aria-live="polite"
        >
          {loading ? (
            <Spinner />
          ) : messages.length === 0 && !sending ? (
            <EmptyState hasPets={pets.length > 0} />
          ) : (
            messages.map((m) => <Bubble key={m.id} message={m} />)
          )}
          {sending && <TypingIndicator />}
        </div>

        <div className="border-t border-slate-100 bg-white p-3 sm:p-4">
          <div className="mb-3 flex flex-wrap gap-2">
            {suggestionsFor(selectedPet?.name).map((q) => (
              <button
                key={q}
                type="button"
                onClick={() => send(q)}
                disabled={sending}
                className="rounded-full border border-brand-100 bg-brand-50 px-3 py-1 text-left text-xs font-semibold text-brand-700 transition hover:bg-brand-100 disabled:opacity-60"
              >
                {q}
              </button>
            ))}
          </div>

          {error && <p className="mb-3 rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}

          <form
            className="flex flex-col gap-2 sm:flex-row sm:items-end"
            onSubmit={(e) => {
              e.preventDefault();
              if (canSend) send();
            }}
          >
            <div className="min-w-0 flex-1">
              <label htmlFor="question" className="sr-only">
                Your question
              </label>
              <textarea
                id="question"
                ref={inputRef}
                rows={2}
                className="input resize-none"
                placeholder={
                  selectedPet ? `Ask about ${selectedPet.name}… (Enter to send)` : 'Ask a pet-care question… (Enter to send)'
                }
                value={input}
                onChange={(e) => setInput(e.target.value)}
                onKeyDown={onKeyDown}
              />
              <div className="mt-1 flex justify-between gap-2 text-[11px] text-slate-400">
                <span className="hidden sm:inline">Shift+Enter for a new line</span>
                <span className={tooLong ? 'font-bold text-red-600' : ''}>
                  {input.length}/{MAX_LENGTH}
                </span>
              </div>
            </div>
            <button type="submit" className="btn-primary sm:mb-5" disabled={!canSend}>
              {sending ? 'Sending…' : 'Send'}
            </button>
          </form>
        </div>
      </section>

      <p className="text-center text-xs text-slate-500">
        ⚠️ AI replies are not veterinary advice. In an emergency, contact a vet immediately.
      </p>
    </div>
  );
}

function StatusBadge({ status }) {
  if (!status) {
    return <span className="badge bg-slate-100 text-slate-500">Checking…</span>;
  }
  return status.aiConfigured ? (
    <span className="badge bg-brand-700 text-white" title="Answers come from Google Gemini">
      ● AI on{status.model ? ` · ${status.model}` : ''}
    </span>
  ) : (
    <span className="badge bg-sun-50 text-sun-600" title="Add GEMINI_API_KEY to backend/.env to turn on AI replies">
      Offline tips mode
    </span>
  );
}

function Bubble({ message }) {
  const mine = message.role === 'USER';
  return (
    <div className={`flex ${mine ? 'justify-end' : 'justify-start'}`}>
      <div className={`flex max-w-[88%] gap-2 sm:max-w-[75%] ${mine ? 'flex-row-reverse' : ''}`}>
        {!mine && (
          <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-xl bg-brand-50 text-base">🐾</span>
        )}
        <div className="min-w-0">
          <div
            className={`rounded-2xl px-4 py-2.5 text-sm leading-relaxed shadow-sm ${
              mine
                ? 'rounded-br-md bg-brand-700 text-white'
                : 'rounded-bl-md bg-white text-slate-700 ring-1 ring-black/5'
            } ${message.pending ? 'opacity-70' : ''}`}
          >
            {mine ? <p className="whitespace-pre-wrap break-words">{message.content}</p> : <RichText text={message.content} />}
          </div>
          <div
            className={`mt-1 flex flex-wrap items-center gap-1.5 text-[11px] text-slate-400 ${mine ? 'justify-end' : ''}`}
          >
            {!mine && message.fallback && <span className="badge bg-sun-50 text-sun-600">Offline tip</span>}
            {mine && message.petName && <span>About {message.petName} ·</span>}
            <span>{message.pending ? 'Sending…' : formatTime(message.createdAt)}</span>
          </div>
        </div>
      </div>
    </div>
  );
}

function TypingIndicator() {
  return (
    <div className="flex items-center gap-2" aria-label="Assistant is typing">
      <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-xl bg-brand-50 text-base">🐾</span>
      <div className="flex gap-1 rounded-2xl rounded-bl-md bg-white px-4 py-3 shadow-sm ring-1 ring-black/5">
        <span className="h-2 w-2 animate-bounce rounded-full bg-brand-400 [animation-delay:-0.3s]" />
        <span className="h-2 w-2 animate-bounce rounded-full bg-brand-400 [animation-delay:-0.15s]" />
        <span className="h-2 w-2 animate-bounce rounded-full bg-brand-400" />
      </div>
    </div>
  );
}

function EmptyState({ hasPets }) {
  return (
    <div className="flex h-full flex-col items-center justify-center gap-3 px-4 py-10 text-center">
      <span className="text-5xl">🐶</span>
      <h3 className="text-lg font-bold text-slate-800">Ask your first question</h3>
      <p className="max-w-sm text-sm text-slate-500">
        Feeding, grooming, exercise, vaccines, training: pick a suggestion below or type your own question.
      </p>
      {!hasPets && (
        <p className="max-w-sm text-xs text-slate-500">
          Tip:{' '}
          <Link href="/pets/new" className="font-semibold text-brand-700 underline">
            create a pet profile
          </Link>{' '}
          so answers can use your pet&apos;s name, age and care notes.
        </p>
      )}
    </div>
  );
}
