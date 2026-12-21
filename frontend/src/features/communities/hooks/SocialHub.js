// Data shared by the feed, the communities and the chats.
// Feature: Communities.
'use client';

import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import { usePathname, useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import { useMessenger, useMessengerEvents } from '@/features/messaging/hooks/MessengerContext';

/**
 * Posts, communities and messages are three sets of pages, but they look like one social space. This provider holds
 * what the side columns of all three need: your chats, your groups, who is online, and communities you could join.
 * It also decides how a chat opens: in a small window on a big screen, on the Messages page everywhere else.
 */
const SocialContext = createContext(null);

// Events after which the chat lists are out of date
const CHAT_EVENTS = new Set(['dm.message', 'dm.update', 'dm.read', 'room.message', 'poll', 'reconnected']);
const MESSAGES_PAGE = '/communities/messages';

// Going from /posts to /communities mounts a new provider. Keeping the last answer means the side columns do not blink.
// It is stored with the user's id, so the next person to log in on this computer never sees it.
let lastOverview = { userId: null, data: null };

export function SocialProvider({ children }) {
  const { user } = useAuth();
  const router = useRouter();
  const pathname = usePathname();
  const { online: liveOnline, refreshOverview } = useMessenger();
  const [overview, setOverview] = useState(() => (lastOverview.userId === user?.id ? lastOverview.data : null));
  const [presence, setPresence] = useState({});
  const [suggested, setSuggested] = useState([]);
  const [chat, setChat] = useState(null); // the small chat window: { kind: 'dm' | 'room', id, name, topic, person }
  const timer = useRef(null);
  const onMessagesPage = pathname.startsWith(MESSAGES_PAGE);

  const reload = useCallback(async () => {
    const data = await refreshOverview();
    if (!data) return;
    lastOverview = { userId: user?.id, data };
    setOverview(data);
  }, [refreshOverview, user?.id]);

  const loadSuggested = useCallback(async () => {
    const page = await api('/api/communities?page=0&size=20').catch(() => null);
    if (page) setSuggested(page.items.filter((c) => !c.joined).slice(0, 5));
  }, []);

  useEffect(() => {
    reload();
    loadSuggested();
    api('/api/presence')
      .then((list) => setPresence(Object.fromEntries(list.map((p) => [p.userId, p.online]))))
      .catch(() => {});
    return () => clearTimeout(timer.current);
  }, [reload, loadSuggested]);

  // Several messages can arrive together: wait until it is quiet for half a second, then ask once
  useMessengerEvents((event) => {
    if (!CHAT_EVENTS.has(event.type)) return;
    clearTimeout(timer.current);
    timer.current = setTimeout(reload, 500);
  });

  const join = useCallback(
    async (community) => {
      await api(`/api/communities/${community.id}/join`, { method: 'POST' });
      setSuggested((list) => list.filter((c) => c.id !== community.id));
      reload();
    },
    [reload]
  );

  const openChat = useCallback(
    (next) => {
      const bigScreen = window.matchMedia('(min-width: 1024px)').matches;
      if (bigScreen && !onMessagesPage) setChat(next);
      else router.push(`${MESSAGES_PAGE}?${next.kind === 'dm' ? 'c' : 'room'}=${next.id}`);
    },
    [onMessagesPage, router]
  );

  const value = useMemo(() => {
    const online = { ...presence, ...liveOnline };
    const contacts = (overview?.conversations || [])
      .filter((c) => !c.blockedByMe)
      .map((c) => ({ ...c, online: Boolean(online[c.otherUser.id]) }))
      .sort((a, b) => Number(b.online) - Number(a.online)); // the sort is stable: newest first stays newest first
    return {
      ready: Boolean(overview),
      contacts,
      rooms: overview?.rooms || [],
      suggested,
      join,
      chat: onMessagesPage ? null : chat,
      openChat,
      closeChat: () => setChat(null),
    };
  }, [overview, presence, liveOnline, suggested, join, chat, onMessagesPage, openChat]);

  return <SocialContext.Provider value={value}>{children}</SocialContext.Provider>;
}

export function useSocial() {
  const value = useContext(SocialContext);
  if (!value) throw new Error('useSocial must be used inside <SocialProvider>');
  return value;
}
