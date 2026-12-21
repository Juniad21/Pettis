// Photos from finders that could be the user's lost pet.
// Feature: Lost and Found.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import { toast } from '@/lib/toast';
import { PhotoPair, ReasonChips, ScoreRing } from '@/features/lostfound/components/PhotoMatchParts';
import Badge from '@/components/ui/Badge';
import Button from '@/components/ui/Button';
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import Emoji from '@/components/ui/Emoji';
import EmptyState from '@/components/ui/EmptyState';
import { confirmAction } from '@/components/ui/Modal';
import PageHeader from '@/components/ui/PageHeader';
import Spinner from '@/components/ui/Spinner';

const STATUS = {
  NEW: { tone: 'blue', label: 'New' },
  CONFIRMED: { tone: 'green', label: 'Confirmed' },
  DISMISSED: { tone: 'grey', label: 'Not my pet' },
};

export default function MyPhotoMatchesPage() {
  const router = useRouter();
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(null); // id of the match being answered

  const load = useCallback(() => {
    setError('');
    setData(null);
    api(`/api/lost-found/match/mine?page=${page}`).then(setData).catch((e) => setError(e.message));
  }, [page]);

  useEffect(load, [load]);

  async function answer(match, action, success) {
    setBusy(match.id);
    try {
      const res = await api(`/api/lost-found/match/candidates/${match.id}/${action}`, { method: 'PATCH', success });
      setData((d) => ({ ...d, items: d.items.map((x) => (x.id === match.id ? res.candidate : x)) }));
      return res;
    } catch (e) {
      toast.error(e.message);
      return null;
    } finally {
      setBusy(null);
    }
  }

  async function confirmMatch(match) {
    const sure = await confirmAction({
      title: 'Is this your pet?',
      message: 'We tell the finder and open a chat between you two, with a first hello from you. Your phone and email stay private.',
      confirmLabel: 'Yes, that is my pet',
      danger: false,
    });
    if (sure) answer(match, 'confirm', 'Great news. The finder was told');
  }

  // Confirming again changes nothing and returns the chat
  async function openChat(match) {
    const res = await answer(match, 'confirm', '');
    if (res?.conversationId) router.push(`/communities/messages?c=${res.conversationId}`);
    else if (res) toast.error('The chat could not be opened. Please try again.');
  }

  return (
    <div className="space-y-6 pb-20">
      <Link href="/lost-found" className="back-link">
        Back to Lost and Found
      </Link>
      <PageHeader icon="search" tone="blue" title="Possible matches" subtitle="People found these pets and think one may be yours. Compare the photos and answer." />

      {error && (
        <div role="alert" className="flex flex-wrap items-center gap-3 rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">
          {error}
          <Button size="sm" variant="secondary" onClick={load}>
            Try again
          </Button>
        </div>
      )}
      {!data && !error && <Spinner />}

      {data && data.items.length === 0 && (
        <EmptyState icon="paw" title="No possible matches yet" actionLabel="Report a missing pet" actionHref="/lost-found/new" actionIcon="megaphone">
          When someone finds a pet that looks like yours, it shows here and you get a notification. A clear photo in your report helps a lot.
        </EmptyState>
      )}

      {data?.items.map((m) => (
        <article key={m.id} className="card space-y-4 p-5">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h2 className="section-title">{m.petName}</h2>
            <Badge tone={STATUS[m.status].tone}>{STATUS[m.status].label}</Badge>
          </div>
          <div className="grid items-center gap-5 sm:grid-cols-[minmax(0,1fr)_auto]">
            <PhotoPair left={{ src: m.finderPhotoUrl, caption: "The finder's photo" }} right={{ src: m.petPhotoUrl, caption: 'Your pet' }} />
            <ScoreRing score={m.score} label={m.label} />
          </div>
          <ReasonChips reasons={m.reasons} />
          {m.finderNote && <p className="whitespace-pre-line break-words rounded-2xl bg-mint-50 px-4 py-3 text-base text-slate-800">{m.finderNote}</p>}
          <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-sm text-slate-700">
            <DateTimeBadge value={m.createdAt} column />
            <span className="inline-flex items-center gap-1.5">
              <Emoji name="pin" decorative /> {m.approxArea || 'Area not given'}
            </span>
          </div>

          {m.status === 'CONFIRMED' ? (
            <Button icon="chat" loading={busy === m.id} onClick={() => openChat(m)}>
              Open the chat
            </Button>
          ) : (
            <div className="flex flex-col gap-3 sm:flex-row">
              <Button icon="heart" loading={busy === m.id} onClick={() => confirmMatch(m)}>
                Yes, that is my pet
              </Button>
              {m.status === 'NEW' && (
                <Button variant="secondary" disabled={busy === m.id} onClick={() => answer(m, 'dismiss', 'Thank you. Marked as not your pet')}>
                  Not my pet
                </Button>
              )}
            </div>
          )}
        </article>
      ))}

      {data && data.totalPages > 1 && (
        <nav className="flex items-center justify-center gap-3" aria-label="Pagination">
          <button type="button" className="btn-outline" disabled={page === 0} onClick={() => setPage(page - 1)}>
            Previous
          </button>
          <span className="text-sm text-slate-600">
            Page {page + 1} of {data.totalPages}
          </span>
          <button type="button" className="btn-outline" disabled={page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>
            Next
          </button>
        </nav>
      )}
    </div>
  );
}
