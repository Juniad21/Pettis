// The small chat window that stays open while you read the feed.
// Feature: Messages and group chat.
'use client';

import Link from 'next/link';
import { useEffect, useState } from 'react';
import CloseButton from '@/components/ui/CloseButton';
import Emoji from '@/components/ui/Emoji';
import UserAvatar from '@/components/ui/UserAvatar';
import { useAuth } from '@/lib/AuthContext';
import { topicMeta } from '@/features/communities/utils/communityFormat';
import { useSocial } from '@/features/communities/hooks/SocialHub';
import ChatPanel from '@/features/messaging/components/ChatPanel';

/**
 * Uses the same ChatPanel as the Messages page, so photos, stickers, replies and "typing" all work here too.
 * Folded, the panel is taken away completely: the server then knows the chat is not being read and sends notifications.
 */
export default function ChatDock() {
  const { user } = useAuth();
  const { chat, closeChat } = useSocial();
  const [folded, setFolded] = useState(false);

  // Choosing another chat always shows it
  useEffect(() => setFolded(false), [chat]);

  if (!chat) return null;
  const isRoom = chat.kind === 'room';
  const fullPage = `/communities/messages?${isRoom ? 'room' : 'c'}=${chat.id}`;

  return (
    <section
      aria-label={`Chat with ${chat.name}`}
      className="fixed bottom-0 right-6 z-40 hidden w-[23rem] animate-rise flex-col overflow-hidden rounded-t-3xl bg-white shadow-lift ring-1 ring-black/10 lg:flex"
    >
      <header className="flex items-center gap-2 bg-brand-700 py-1 pl-3 pr-1 text-white">
        <button
          type="button"
          onClick={() => setFolded((f) => !f)}
          aria-expanded={!folded}
          className="flex min-h-[48px] min-w-0 flex-1 items-center gap-3 rounded-xl text-left focus-visible:ring-white focus-visible:ring-offset-0"
        >
          {isRoom ? (
            <span aria-hidden="true" className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-white">
              <Emoji name={topicMeta(chat.topic).icon} size={18} decorative />
            </span>
          ) : (
            <UserAvatar user={chat.person} size="sm" />
          )}
          <span className="truncate font-bold">{chat.name}</span>
          <svg viewBox="0 0 12 12" aria-hidden="true" className={`h-4 w-4 shrink-0 transition-transform ${folded ? 'rotate-180' : ''}`}>
            <path d="M2 4l4 4 4-4" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" />
          </svg>
        </button>
        <Link href={fullPage} className="inline-flex min-h-[44px] items-center rounded-xl px-3 text-sm font-bold text-white hover:bg-brand-800">
          Full page
        </Link>
        <CloseButton dark label="Close chat" onClick={closeChat} />
      </header>
      {!folded && (
        <div className="flex h-[min(30rem,calc(100vh-10rem))] flex-col [&_form>div:nth-child(2)]:!order-first [&_form>div:nth-child(2)]:!basis-full [&_form]:!flex-wrap">
          <ChatPanel key={`${chat.kind}-${chat.id}`} kind={chat.kind} id={chat.id} me={user} emptyText={`Say hello to ${chat.name}!`} />
        </div>
      )}
    </section>
  );
}
