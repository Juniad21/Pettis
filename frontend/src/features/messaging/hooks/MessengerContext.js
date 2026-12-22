// Live connection, unread counts and the notification list.
// Feature: Messages and group chat.
'use client';

import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import { usePathname } from 'next/navigation';
import { Client } from '@stomp/stompjs';
import { API_URL, api, getToken } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import { MESSAGES_CHANGED_EVENT } from '@/features/communities/utils/communityFormat';

/**
 * One real-time connection for the whole app (STOMP over WebSocket at {API_URL}/ws, JWT on CONNECT).
 * - Live: events arrive on /user/queue/messages, /user/queue/notifications, /topic/presence and the room topics
 *   pages ask for. A presence heartbeat goes out every 30 s.
 * - Fallback: while the socket is down, every 5 s the unread counts are polled, a presence heartbeat is posted and a
 *   {type: 'poll'} event tells open chats to fetch new messages. The UI shows "Reconnecting…".
 * Also: unread counts (badge), the notification list for the bell, toasts, an optional sound, desktop notifications
 * and the "(3) Pettis" tab title.
 */
const MessengerContext = createContext(null);

const POLL_MS = 5000;
const HEARTBEAT_MS = 30000;
const BELL_MS = 20000;
const MUTE_KEY = 'pettis_sound_muted';
const TITLE_PREFIX = /^\(\d+\+?\)\s+/;

export function wsUrl() {
  return API_URL.replace(/^http/, 'ws').replace(/\/$/, '') + '/ws';
}

/** A short two-tone chime made with Web Audio (no sound file needed). */
function chime() {
  try {
    const Ctx = window.AudioContext || window.webkitAudioContext;
    if (!Ctx) return;
    const ctx = new Ctx();
    [660, 880].forEach((freq, i) => {
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = 'sine';
      osc.frequency.value = freq;
      const start = ctx.currentTime + i * 0.12;
      gain.gain.setValueAtTime(0.0001, start);
      gain.gain.exponentialRampToValueAtTime(0.15, start + 0.02);
      gain.gain.exponentialRampToValueAtTime(0.0001, start + 0.18);
      osc.connect(gain).connect(ctx.destination);
      osc.start(start);
      osc.stop(start + 0.2);
    });
    setTimeout(() => ctx.close(), 600);
  } catch {
    // sound is optional
  }
}

export function MessengerProvider({ children }) {
  const { user } = useAuth();
  const pathname = usePathname();
  const [status, setStatus] = useState('connecting'); // connecting | live | polling
  const [counts, setCounts] = useState({ directUnread: 0, roomUnread: 0, notificationsUnread: 0 });
  const [notifications, setNotifications] = useState(null);
  const [toasts, setToasts] = useState([]);
  const [muted, setMuted] = useState(false);
  const [permission, setPermission] = useState('default');
  const [online, setOnline] = useState({}); // userId -> boolean (from presence events)

  const clientRef = useRef(null);
  const listeners = useRef(new Set());
  const roomSubs = useRef(new Map()); // communityId -> {count, sub}
  const viewing = useRef({ kind: null, id: null });
  const mutedRef = useRef(false);
  const overviewTimer = useRef(null);
  const knownUnread = useRef(null); // unread notifications at the last check, null before the first one
  const announced = useRef(new Set()); // ids that already popped up

  // ---------- settings ----------

  useEffect(() => {
    const m = window.localStorage.getItem(MUTE_KEY) === '1';
    setMuted(m);
    mutedRef.current = m;
    if ('Notification' in window) setPermission(window.Notification.permission);
  }, []);

  const toggleMute = useCallback(() => {
    setMuted((m) => {
      const next = !m;
      mutedRef.current = next;
      window.localStorage.setItem(MUTE_KEY, next ? '1' : '0');
      return next;
    });
  }, []);

  const requestPermission = useCallback(async () => {
    if (!('Notification' in window)) return 'unsupported';
    const p = await window.Notification.requestPermission();
    setPermission(p);
    return p;
  }, []);

  // ---------- pop-ups ----------

  const pushToast = useCallback((toast) => {
    const id = `${Date.now()}-${Math.random()}`;
    setToasts((list) => [...list.slice(-3), { id, ...toast }]);
    setTimeout(() => setToasts((list) => list.filter((t) => t.id !== id)), 6000);
  }, []);

  /** Pop-up, sound and desktop notification for one new notification. */
  const announce = useCallback(
    (n) => {
      announced.current.add(n.id);
      setNotifications((list) => (list ? [n, ...list.filter((x) => x.id !== n.id)].slice(0, 30) : list));
      pushToast({ title: n.title, body: n.body, link: n.link });
      if (!mutedRef.current) chime();
      if (typeof document !== 'undefined' && document.visibilityState === 'hidden' && 'Notification' in window
          && window.Notification.permission === 'granted') {
        try {
          const desktop = new window.Notification(n.title, { body: n.body || '', tag: `pettis-${n.id}` });
          desktop.onclick = () => {
            window.focus();
            if (n.link) window.location.href = n.link;
          };
        } catch {
          // some browsers only allow this from a service worker
        }
      }
    },
    [pushToast]
  );

  /** Notifications that arrived while the live connection was down still pop up (at most the 3 newest). */
  const announceMissed = useCallback(
    async (howMany) => {
      const page = await api(`/api/notifications?unreadOnly=true&size=${Math.min(howMany, 3)}`);
      page.items.filter((n) => !announced.current.has(n.id)).reverse().forEach(announce);
    },
    [announce]
  );

  // ---------- counts ----------

  const refreshOverview = useCallback(async () => {
    try {
      const o = await api('/api/messenger/overview');
      setCounts({
        directUnread: o.directUnread,
        roomUnread: o.roomUnread,
        notificationsUnread: o.notificationsUnread,
      });
      const before = knownUnread.current;
      knownUnread.current = o.notificationsUnread;
      if (before !== null && o.notificationsUnread > before) {
        announceMissed(o.notificationsUnread - before).catch(() => {});
      }
      return o;
    } catch {
      return null;
    }
  }, [announceMissed]);

  /** Coalesces bursts of events into one overview request. */
  const scheduleOverview = useCallback(() => {
    clearTimeout(overviewTimer.current);
    overviewTimer.current = setTimeout(refreshOverview, 400);
  }, [refreshOverview]);

  // ---------- events ----------

  const emit = useCallback((event) => {
    listeners.current.forEach((fn) => {
      try {
        fn(event);
      } catch {
        // one broken listener must not stop the others
      }
    });
  }, []);

  /** Subscribe to every realtime event ({type, data}); returns the unsubscribe function. */
  const on = useCallback((fn) => {
    listeners.current.add(fn);
    return () => listeners.current.delete(fn);
  }, []);

  const dismissToast = useCallback((id) => setToasts((list) => list.filter((t) => t.id !== id)), []);

  const onNotification = useCallback(
    (n) => {
      const added = n.count > 1 ? 0 : 1;
      if (knownUnread.current !== null) knownUnread.current += added;
      setCounts((c) => ({ ...c, notificationsUnread: c.notificationsUnread + added }));
      scheduleOverview();
      announce(n);
    },
    [announce, scheduleOverview]
  );

  const handle = useCallback(
    (raw) => {
      let event;
      try {
        event = JSON.parse(raw.body);
      } catch {
        return;
      }
      if (event.type === 'notification') onNotification(event.data);
      if (event.type === 'presence' && event.data) {
        setOnline((o) => ({ ...o, [event.data.userId]: event.data.online }));
      }
      if (event.type === 'dm.message' || event.type === 'dm.read' || event.type === 'room.message') {
        scheduleOverview();
        window.dispatchEvent(new Event(MESSAGES_CHANGED_EVENT));
      }
      emit(event);
    },
    [emit, onNotification, scheduleOverview]
  );

  // ---------- connection ----------

  useEffect(() => {
    if (!user) return undefined;
    const token = getToken();
    if (!token) return undefined;
    refreshOverview();
    const rooms = roomSubs.current; // one Map for the provider's lifetime

    const client = new Client({
      brokerURL: wsUrl(),
      connectHeaders: { Authorization: `Bearer ${token}` },
      reconnectDelay: 5000,
      heartbeatIncoming: 20000,
      heartbeatOutgoing: 20000,
      debug: () => {},
    });
    client.onConnect = () => {
      setStatus('live');
      client.subscribe('/user/queue/messages', handle);
      client.subscribe('/user/queue/notifications', handle);
      client.subscribe('/topic/presence', handle);
      // (re)subscribe the rooms pages are showing
      rooms.forEach((entry, communityId) => {
        entry.sub = client.subscribe(`/topic/community.${communityId}`, handle);
      });
      const v = viewing.current;
      client.publish({ destination: '/app/viewing', body: JSON.stringify(v) });
      refreshOverview();
      emit({ type: 'reconnected' });
    };
    const down = () => setStatus((s) => (s === 'live' ? 'polling' : s === 'connecting' ? 'polling' : s));
    client.onWebSocketClose = down;
    client.onStompError = down;
    client.onWebSocketError = down;
    clientRef.current = client;
    client.activate();
    const firstTry = setTimeout(() => setStatus((s) => (s === 'connecting' ? 'polling' : s)), 8000);

    return () => {
      clearTimeout(firstTry);
      rooms.forEach((entry) => {
        entry.sub = null;
      });
      clientRef.current = null;
      client.deactivate();
    };
  }, [user, handle, refreshOverview, emit]);

  // Presence heartbeat (live) or polling fallback (socket down)
  useEffect(() => {
    if (!user) return undefined;
    const timer = setInterval(
      () => {
        const client = clientRef.current;
        if (status === 'live' && client?.connected) {
          client.publish({ destination: '/app/presence.heartbeat', body: '{}' });
          return;
        }
        if (document.visibilityState !== 'visible') return;
        api('/api/presence/heartbeat', { method: 'POST', body: viewing.current }).catch(() => {});
        refreshOverview();
        emit({ type: 'poll' });
      },
      status === 'live' ? HEARTBEAT_MS : POLL_MS
    );
    return () => clearInterval(timer);
  }, [user, status, refreshOverview, emit]);

  // The bell: checked every 20 s while the tab is visible, and straight away when the reader comes back to it.
  // This also covers a live connection that looks open but has stopped delivering.
  useEffect(() => {
    if (!user) return undefined;
    const refresh = () => {
      if (document.visibilityState === 'visible') refreshOverview();
    };
    const timer = setInterval(refresh, BELL_MS);
    window.addEventListener('focus', refresh);
    document.addEventListener('visibilitychange', refresh);
    return () => {
      clearInterval(timer);
      window.removeEventListener('focus', refresh);
      document.removeEventListener('visibilitychange', refresh);
    };
  }, [user, refreshOverview]);

  // Counts change when chats are read elsewhere in the app
  useEffect(() => {
    const onChanged = () => scheduleOverview();
    window.addEventListener(MESSAGES_CHANGED_EVENT, onChanged);
    return () => window.removeEventListener(MESSAGES_CHANGED_EVENT, onChanged);
  }, [scheduleOverview]);

  // ---------- what pages call ----------

  /** "I have this chat open" (kind 'dm' or 'room'); null clears it. Notifications for it are not sent. */
  const setViewing = useCallback((kind, id) => {
    viewing.current = { kind: kind || null, id: id || null };
    const client = clientRef.current;
    if (client?.connected) client.publish({ destination: '/app/viewing', body: JSON.stringify(viewing.current) });
  }, []);

  const sendTyping = useCallback((kind, id, typing) => {
    const client = clientRef.current;
    if (client?.connected) {
      client.publish({ destination: '/app/typing', body: JSON.stringify({ kind, id, typing }) });
    }
  }, []);

  /** Listen to a community room topic while a page shows it (members only; the server checks). */
  const watchRoom = useCallback(
    (communityId) => {
      const map = roomSubs.current;
      const entry = map.get(communityId) || { count: 0, sub: null };
      entry.count += 1;
      map.set(communityId, entry);
      const client = clientRef.current;
      if (!entry.sub && client?.connected) entry.sub = client.subscribe(`/topic/community.${communityId}`, handle);
      return () => {
        const e = map.get(communityId);
        if (!e) return;
        e.count -= 1;
        if (e.count <= 0) {
          try {
            e.sub?.unsubscribe();
          } catch {
            // already gone with the connection
          }
          map.delete(communityId);
        }
      };
    },
    [handle]
  );

  // ---------- notifications for the bell ----------

  const loadNotifications = useCallback(async () => {
    const page = await api('/api/notifications?size=20');
    setNotifications(page.items);
    return page.items;
  }, []);

  const markNotificationRead = useCallback(
    async (id) => {
      const n = await api(`/api/notifications/${id}/read`, { method: 'PATCH' });
      setNotifications((list) => list?.map((x) => (x.id === id ? n : x)) || list);
      refreshOverview();
      return n;
    },
    [refreshOverview]
  );

  const markAllNotificationsRead = useCallback(async () => {
    await api('/api/notifications/read-all', { method: 'PATCH' });
    setNotifications((list) => list?.map((x) => ({ ...x, read: true })) || list);
    setCounts((c) => ({ ...c, notificationsUnread: 0 }));
  }, []);

  const deleteNotification = useCallback(
    async (id) => {
      await api(`/api/notifications/${id}`, { method: 'DELETE' });
      setNotifications((list) => list?.filter((x) => x.id !== id) || list);
      refreshOverview();
    },
    [refreshOverview]
  );

  // ---------- "(3) Pettis" in the tab title ----------

  const titleCount = counts.notificationsUnread;
  useEffect(() => {
    const apply = () => {
      const base = document.title.replace(TITLE_PREFIX, '');
      const next = titleCount > 0 ? `(${titleCount > 99 ? '99+' : titleCount}) ${base}` : base;
      if (document.title !== next) document.title = next;
    };
    apply();
    // Next.js sets the title after navigation; apply again once it has
    const t = setTimeout(apply, 300);
    return () => clearTimeout(t);
  }, [titleCount, pathname]);

  const value = useMemo(
    () => ({
      status,
      counts,
      chatUnread: counts.directUnread + counts.roomUnread,
      notifications,
      toasts,
      muted,
      permission,
      online,
      on,
      watchRoom,
      setViewing,
      sendTyping,
      refreshOverview,
      loadNotifications,
      markNotificationRead,
      markAllNotificationsRead,
      deleteNotification,
      dismissToast,
      toggleMute,
      requestPermission,
    }),
    [status, counts, notifications, toasts, muted, permission, online, on, watchRoom, setViewing, sendTyping,
      refreshOverview, loadNotifications, markNotificationRead, markAllNotificationsRead, deleteNotification,
      dismissToast, toggleMute, requestPermission]
  );

  return <MessengerContext.Provider value={value}>{children}</MessengerContext.Provider>;
}

export function useMessenger() {
  const ctx = useContext(MessengerContext);
  if (!ctx) throw new Error('useMessenger must be used inside <MessengerProvider>');
  return ctx;
}

/** Calls handler for every realtime event while the component is mounted (the latest handler is always used). */
export function useMessengerEvents(handler) {
  const { on } = useMessenger();
  const ref = useRef(handler);
  ref.current = handler;
  useEffect(() => on((e) => ref.current(e)), [on]);
}
