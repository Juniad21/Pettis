'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams, useRouter, useSearchParams } from 'next/navigation';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import { formatDateTime } from '@/lib/format';
import { plural } from '@/lib/communityFormat';
import Dialog from '@/components/communities/Dialog';
import MembersPanel from '@/components/communities/MembersPanel';
import NewThreadForm from '@/components/communities/NewThreadForm';
import RoleBadge from '@/components/communities/RoleBadge';
import ThreadListItem from '@/components/communities/ThreadListItem';
import TopicBadge from '@/components/communities/TopicBadge';
import Spinner from '@/components/Spinner';
import ChatPanel from '@/components/messenger/ChatPanel';
import OnlineMembers from '@/components/messenger/OnlineMembers';

const PAGE_SIZE = 20;

export default function CommunityPage() {
  const { id } = useParams();
  const router = useRouter();
  const searchParams = useSearchParams();
  const { user } = useAuth();
  const [community, setCommunity] = useState(null);
  const [threads, setThreads] = useState(null);
  const [members, setMembers] = useState(null);
  const [tab, setTab] = useState(searchParams.get('tab') === 'chat' ? 'chat' : 'discussions');
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [notFound, setNotFound] = useState(false);
  const [error, setError] = useState('');
  const [actionError, setActionError] = useState('');
  const [busy, setBusy] = useState(false);
  const [composing, setComposing] = useState(false);
  const [leaving, setLeaving] = useState(false);
  const [deleting, setDeleting] = useState(false);

  const loadCommunity = useCallback(async () => {
    try {
      setCommunity(await api(`/api/communities/${id}`));
      setError('');
    } catch (e) {
      if (e.status === 404) setNotFound(true);
      else setError(e.message);
    }
  }, [id]);

  const loadThreads = useCallback(async () => {
    try {
      setThreads(await api(`/api/communities/${id}/threads?page=${page}&size=${PAGE_SIZE}`));
    } catch (e) {
      setError(e.message);
    }
  }, [id, page]);

  const loadMembers = useCallback(async () => {
    try {
      setMembers(await api(`/api/communities/${id}/members`));
    } catch (e) {
      setError(e.message);
    }
  }, [id]);

  useEffect(() => {
    setLoading(true);
    loadCommunity().finally(() => setLoading(false));
  }, [loadCommunity]);

  useEffect(() => {
    loadThreads();
  }, [loadThreads]);

  useEffect(() => {
    if (tab === 'members' || leaving) loadMembers();
  }, [tab, leaving, loadMembers]);

  async function join() {
    setBusy(true);
    setActionError('');
    try {
      setCommunity(await api(`/api/communities/${id}/join`, { method: 'POST' }));
      if (members) loadMembers();
    } catch (e) {
      setActionError(e.message);
    } finally {
      setBusy(false);
    }
  }

  async function leave(transferTo) {
    setBusy(true);
    setActionError('');
    try {
      const qs = transferTo ? `?transferTo=${transferTo}` : '';
      await api(`/api/communities/${id}/leave${qs}`, { method: 'DELETE' });
      setLeaving(false);
      await loadCommunity();
      if (members) loadMembers();
    } catch (e) {
      setActionError(e.message);
    } finally {
      setBusy(false);
    }
  }

  async function deleteCommunity() {
    setBusy(true);
    setActionError('');
    try {
      await api(`/api/communities/${id}?confirm=true`, { method: 'DELETE' });
      router.push('/communities');
    } catch (e) {
      setActionError(e.message);
      setBusy(false);
    }
  }

  if (loading && !community) return <Spinner />;

  if (notFound) {
    return (
      <div className="card flex flex-col items-center gap-3 px-4 py-12 text-center">
        <span className="text-5xl" aria-hidden>
          🧭
        </span>
        <h1 className="text-lg font-bold text-slate-800">Community not found</h1>
        <p className="text-sm text-slate-500">It may have been deleted by its owner.</p>
        <Link href="/communities" className="btn-primary">
          Back to communities
        </Link>
      </div>
    );
  }

  if (!community) {
    return (
      <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">
        <span>{error || 'The community could not be loaded.'}</span>
        <button type="button" onClick={loadCommunity} className="font-semibold underline">
          Try again
        </button>
      </div>
    );
  }

  const items = threads?.items || [];
  const otherMembers = (members || []).filter((m) => !m.me);

  return (
    <div className="space-y-6">
      <Link href="/communities" className="text-sm font-semibold text-brand-700 hover:underline">
        ← All communities
      </Link>

      <header className="card overflow-hidden">
        <div className="h-2 bg-gradient-to-r from-brand-500 to-brand-300" aria-hidden />
        <div className="flex flex-wrap items-start justify-between gap-4 p-5">
          <div className="min-w-0 max-w-2xl">
            <div className="flex flex-wrap items-center gap-2">
              <TopicBadge topic={community.topic} />
              <RoleBadge role={community.myRole} />
            </div>
            <h1 className="mt-2 text-3xl font-extrabold text-slate-900">{community.name}</h1>
            {community.description && (
              <p className="mt-1 whitespace-pre-wrap text-sm text-slate-600">{community.description}</p>
            )}
            <p className="mt-2 text-xs text-slate-400">
              <span aria-hidden>👥</span> {plural(community.memberCount, 'member')} ·{' '}
              {plural(community.threadCount, 'discussion')}
              {community.createdBy ? ` · created by ${community.createdBy.displayName}` : ''} on{' '}
              {formatDateTime(community.createdAt)}
            </p>
          </div>
          <div className="flex flex-wrap gap-2">
            {community.joined ? (
              <>
                <button type="button" className="btn-primary" onClick={() => setComposing(true)}>
                  ✍️ Start a discussion
                </button>
                <button
                  type="button"
                  className="btn-outline"
                  disabled={busy}
                  onClick={() => (community.owner ? setLeaving(true) : window.confirm(`Leave ${community.name}?`) && leave())}
                >
                  Leave
                </button>
              </>
            ) : (
              <button type="button" className="btn-primary" onClick={join} disabled={busy}>
                {busy ? 'Joining…' : 'Join community'}
              </button>
            )}
            {community.owner && (
              <button
                type="button"
                className="btn-outline !border-red-200 !text-red-700 hover:!bg-red-50"
                onClick={() => setDeleting(true)}
              >
                Delete
              </button>
            )}
          </div>
        </div>
      </header>

      {actionError && (
        <p role="alert" className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">
          {actionError}
        </p>
      )}

      <div role="tablist" aria-label="Community sections" className="flex gap-1 border-b border-slate-200">
        {[
          { key: 'discussions', label: `Discussions (${community.threadCount})` },
          { key: 'chat', label: '💬 Chat' },
          { key: 'members', label: `Members (${community.memberCount})` },
        ].map((t) => (
          <button
            key={t.key}
            type="button"
            role="tab"
            aria-selected={tab === t.key}
            onClick={() => setTab(t.key)}
            className={`-mb-px border-b-2 px-4 py-2 text-sm font-semibold transition ${
              tab === t.key ? 'border-brand-700 text-brand-800' : 'border-transparent text-slate-500 hover:text-slate-700'
            }`}
          >
            {t.label}
          </button>
        ))}
      </div>

      {error && <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}

      {tab === 'discussions' ? (
        <section aria-label="Discussions" className="space-y-3">
          {!community.joined && (
            <p className="rounded-lg bg-sun-50 px-3 py-2 text-sm text-sun-600">
              You can read every discussion. Join the community to start one or reply.
            </p>
          )}
          {threads === null ? (
            <Spinner />
          ) : items.length === 0 ? (
            <div className="card flex flex-col items-center gap-3 px-4 py-12 text-center">
              <span className="text-5xl" aria-hidden>
                💭
              </span>
              <h2 className="text-lg font-bold text-slate-800">No discussions yet</h2>
              <p className="max-w-sm text-sm text-slate-500">
                {community.joined ? 'Ask a question or share a tip to get things going.' : 'Join and start the first one.'}
              </p>
              {community.joined && (
                <button type="button" className="btn-primary" onClick={() => setComposing(true)}>
                  Start a discussion
                </button>
              )}
            </div>
          ) : (
            <>
              <ul className="space-y-3">
                {items.map((t) => (
                  <li key={t.id}>
                    <ThreadListItem thread={t} />
                  </li>
                ))}
              </ul>
              {threads.totalPages > 1 && (
                <nav aria-label="Discussion pages" className="flex items-center justify-center gap-3">
                  <button type="button" className="btn-outline" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>
                    ← Previous
                  </button>
                  <span className="text-sm text-slate-500">
                    Page {page + 1} of {threads.totalPages}
                  </span>
                  <button
                    type="button"
                    className="btn-outline"
                    disabled={page + 1 >= threads.totalPages}
                    onClick={() => setPage((p) => p + 1)}
                  >
                    Next →
                  </button>
                </nav>
              )}
            </>
          )}
        </section>
      ) : tab === 'chat' ? (
        community.joined ? (
          <section aria-label="Group chat" className="grid gap-4 lg:grid-cols-[1fr_260px]">
            <div className="card flex h-[65vh] min-h-[420px] flex-col overflow-hidden p-0">
              <ChatPanel
                key={`room-${id}`}
                kind="room"
                id={Number(id)}
                me={user}
                emptyText={`No messages yet. Say hello to ${community.name}!`}
              />
            </div>
            <div className="lg:h-[65vh]">
              <OnlineMembers communityId={id} />
            </div>
          </section>
        ) : (
          <div className="card flex flex-col items-center gap-3 px-4 py-12 text-center">
            <span className="text-5xl" aria-hidden>
              💬
            </span>
            <h2 className="text-lg font-bold text-slate-800">The group chat is for members</h2>
            <p className="max-w-sm text-sm text-slate-500">Join {community.name} to read and send messages here.</p>
            <button type="button" className="btn-primary" onClick={join} disabled={busy}>
              {busy ? 'Joining…' : 'Join community'}
            </button>
          </div>
        )
      ) : members === null ? (
        <Spinner />
      ) : (
        <MembersPanel
          communityId={id}
          members={members}
          isOwner={community.owner}
          onChanged={(list, transferred) => {
            setMembers(list);
            if (transferred) loadCommunity();
          }}
        />
      )}

      {composing && (
        <Dialog title={`Start a discussion in ${community.name}`} onClose={() => setComposing(false)} wide>
          <NewThreadForm
            communityId={id}
            onCancel={() => setComposing(false)}
            onCreated={(t) => router.push(`/communities/threads/${t.id}`)}
          />
        </Dialog>
      )}

      {leaving && (
        <OwnerLeaveDialog
          others={otherMembers}
          loading={members === null}
          busy={busy}
          error={actionError}
          onClose={() => {
            setLeaving(false);
            setActionError('');
          }}
          onLeave={leave}
          onDelete={() => {
            setLeaving(false);
            setDeleting(true);
          }}
        />
      )}

      {deleting && (
        <Dialog title={`Delete ${community.name}?`} onClose={() => setDeleting(false)}>
          <p className="text-sm text-slate-600">
            This permanently deletes the community with all its discussions and replies
            {community.memberCount > 1 ? ` and removes its ${community.memberCount - 1} other member(s)` : ''}. This cannot
            be undone.
          </p>
          {actionError && <p className="mt-3 rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{actionError}</p>}
          <div className="mt-4 flex justify-end gap-2">
            <button type="button" className="btn-outline" onClick={() => setDeleting(false)} disabled={busy}>
              Cancel
            </button>
            <button
              type="button"
              className="btn-primary !bg-red-600 hover:!bg-red-700"
              onClick={deleteCommunity}
              disabled={busy}
            >
              {busy ? 'Deleting…' : 'Delete community'}
            </button>
          </div>
        </Dialog>
      )}
    </div>
  );
}

/** The owner leaves by handing the community to another member, or deletes it when nobody else is in it. */
function OwnerLeaveDialog({ others, loading, busy, error, onClose, onLeave, onDelete }) {
  const [next, setNext] = useState('');
  return (
    <Dialog title="Leave as the owner" onClose={onClose}>
      {loading ? (
        <Spinner />
      ) : others.length === 0 ? (
        <>
          <p className="text-sm text-slate-600">
            You are the only member, so there is nobody to hand the community to. You can delete it instead.
          </p>
          <div className="mt-4 flex justify-end gap-2">
            <button type="button" className="btn-outline" onClick={onClose}>
              Cancel
            </button>
            <button type="button" className="btn-primary !bg-red-600 hover:!bg-red-700" onClick={onDelete}>
              Delete community
            </button>
          </div>
        </>
      ) : (
        <form
          onSubmit={(e) => {
            e.preventDefault();
            if (next) onLeave(next);
          }}
        >
          <p className="text-sm text-slate-600">Choose a member to become the new owner before you leave.</p>
          <label htmlFor="new-owner" className="label mt-3">
            New owner
          </label>
          <select id="new-owner" className="input" value={next} onChange={(e) => setNext(e.target.value)} required>
            <option value="">Choose a member…</option>
            {others.map((m) => (
              <option key={m.user.id} value={m.user.id}>
                {m.user.displayName} ({m.role.toLowerCase()})
              </option>
            ))}
          </select>
          {error && <p className="mt-3 rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}
          <div className="mt-4 flex justify-end gap-2">
            <button type="button" className="btn-outline" onClick={onClose} disabled={busy}>
              Cancel
            </button>
            <button type="submit" className="btn-primary" disabled={!next || busy}>
              {busy ? 'Leaving…' : 'Hand over and leave'}
            </button>
          </div>
        </form>
      )}
    </Dialog>
  );
}
