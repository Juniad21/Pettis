// Chat with the AI assistant.
// Feature: AI Pet Assistant.
'use client';

import { useEffect, useRef, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { ModuleHeader } from '@/components/ui/CareUi';
import ModuleTiles from '@/components/ModuleTiles';
import { useAuth } from '@/lib/AuthContext';
import { formatTime } from '@/lib/dateFormat';
import RichText from '@/components/ui/RichText';
import Spinner from '@/components/ui/Spinner';
import Button from '@/components/ui/Button';
import Emoji from '@/components/ui/Emoji';
import OptionCards from '@/components/ui/OptionCards';
import { speciesEmoji } from '@/lib/media';
import { confirmAction } from '@/components/ui/Modal';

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
    if (!(await confirmAction('Clear the whole chat history? This cannot be undone.'))) return;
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
      <ModuleHeader
        icon="sparkles"
        title="Ask the AI"
        subtitle={`Hi ${user.fullName.split(' ')[0]}! Type a question about caring for your pet. The answer uses your pet profiles.`}
      >
        <StatusBadge status={status} />
      </ModuleHeader>

      <div className="flex flex-wrap items-end justify-between gap-3">
        <div className="min-w-0 flex-1 basis-80">
          <OptionCards
            legend="Who is your question about?"
            compact
            columns={4}
            options={[
              { value: '', label: 'All my pets', icon: 'paw' },
              ...pets.map((p) => ({ value: String(p.id), label: p.name, hint: p.species, icon: speciesEmoji(p.species) })),
            ]}
            value={petId}
            onChange={setPetId}
            disabled={sending}
          />
        </div>
        <button
          type="button"
          className="btn-outline"
          onClick={clearChat}
          disabled={clearing || sending || messages.length === 0}
        >
          <Emoji name="trash" decorative /> {clearing ? 'Clearing…' : 'Clear chat'}
        </button>
      </div>

      <section className="card flex flex-col overflow-hidden">
        <div
          ref={scrollRef}
          className="h-[60vh] min-h-[320px] space-y-4 overflow-y-auto bg-mint-50 p-3 sm:p-5"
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
                className="min-h-[44px] rounded-2xl border border-brand-100 bg-mint-100 px-4 py-2 text-left text-sm font-semibold text-brand-800 transition hover:bg-brand-100 disabled:opacity-60"
              >
                {q}
              </button>
            ))}
          </div>

          {error && <p className="mb-3 rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>}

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
              <div className="mt-1 flex justify-between gap-2 text-sm text-slate-600">
                <span className="hidden sm:inline">Shift+Enter for a new line</span>
                <span className={tooLong ? 'font-bold text-danger-700' : ''}>
                  {input.length}/{MAX_LENGTH}
                </span>
              </div>
            </div>
            <Button type="submit" variant="accent" icon="chat" className="sm:mb-6" loading={sending} disabled={!canSend}>
              Ask
            </Button>
          </form>
        </div>
      </section>

      <p className="text-center text-sm text-slate-600">
        <Emoji name="warning" decorative /> AI replies are not veterinary advice. In an emergency, contact a vet immediately.
      </p>

      <ModuleTiles of="assistant" />
    </div>
  );
}

function StatusBadge({ status }) {
  if (!status) {
    return <span className="badge bg-slate-100 text-slate-600">Checking…</span>;
  }
  return status.aiConfigured ? (
    <span className="badge bg-brand-700 text-white" title="Answers come from Google Gemini">
      <Emoji name="check" decorative /> AI is on
    </span>
  ) : (
    <span className="badge bg-sun-50 text-sun-700" title="Set GEMINI_API_KEY on the server to turn on AI replies">
      <Emoji name="idea" decorative /> Offline tips
    </span>
  );
}

function Bubble({ message }) {
  const mine = message.role === 'USER';
  return (
    <div className={`flex ${mine ? 'justify-end' : 'justify-start'}`}>
      <div className={`flex max-w-[88%] gap-2 sm:max-w-[75%] ${mine ? 'flex-row-reverse' : ''}`}>
        {!mine && (
          <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-xl bg-mint-100 text-base"><Emoji name="paw" decorative /></span>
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
            className={`mt-1 flex flex-wrap items-center gap-1.5 text-sm text-slate-600 ${mine ? 'justify-end' : ''}`}
          >
            {!mine && message.fallback && <span className="badge bg-sun-50 text-sun-700">Offline tip</span>}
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
      <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-xl bg-mint-100 text-base"><Emoji name="paw" decorative /></span>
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
      <span className="text-5xl"><Emoji name="dog" decorative /></span>
      <h3 className="text-lg font-bold text-brand-900">Ask your first question</h3>
      <p className="max-w-sm text-sm text-slate-600">
        Feeding, grooming, exercise, vaccines, training: pick a suggestion below or type your own question.
      </p>
      {!hasPets && (
        <p className="max-w-sm text-sm text-slate-600">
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
