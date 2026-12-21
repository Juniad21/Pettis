// Who is online and which chat is open.
// Feature: Messages and group chat.
package com.pettis.messaging.service;

import com.pettis.messaging.dto.ChatDtos.PresenceView;
import com.pettis.messaging.dto.ChatDtos.RealtimeEvent;
import com.pettis.messaging.model.UserPresence;
import com.pettis.messaging.repository.UserPresenceRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Who is online and what chat each of them has open. Live state is kept in memory per STOMP session (and per user
 * for the polling fallback); user_presence stores the online flag and last-seen time, updated on connect, disconnect
 * and at most every 30 seconds while heartbeats come in. A session with no heartbeat for 90 seconds, or a polling
 * client silent for 40 seconds, is dropped by the sweep. Presence changes are broadcast on /topic/presence.
 */
@Service
public class PresenceService {

    private static final Logger log = LoggerFactory.getLogger(PresenceService.class);

    public static final Duration HEARTBEAT = Duration.ofSeconds(30);
    public static final Duration SESSION_TIMEOUT = Duration.ofSeconds(90);
    public static final Duration POLLING_TIMEOUT = Duration.ofSeconds(40);
    public static final String DM = "dm";
    public static final String ROOM = "room";

    /** What one client has open: kind "dm" (conversation id) or "room" (community id), or nothing. */
    record Viewing(String kind, Long id) {
        boolean is(String k, Long i) {
            return kind != null && kind.equals(k) && Objects.equals(id, i);
        }
    }

    static final class Client {
        final Long userId;
        volatile Instant lastBeat;
        volatile Viewing viewing = new Viewing(null, null);

        Client(Long userId, Instant now) {
            this.userId = userId;
            this.lastBeat = now;
        }
    }

    private final UserPresenceRepository repo;
    private final RealtimeGateway gateway;
    private final Supplier<Instant> clock;
    private final Map<String, Client> sessions = new ConcurrentHashMap<>();
    private final Map<Long, Client> pollers = new ConcurrentHashMap<>();
    private final Map<Long, Instant> lastSaved = new ConcurrentHashMap<>();

    @Autowired
    public PresenceService(UserPresenceRepository repo, RealtimeGateway gateway) {
        this(repo, gateway, Instant::now);
    }

    /** For tests. */
    public PresenceService(UserPresenceRepository repo, RealtimeGateway gateway, Supplier<Instant> clock) {
        this.repo = repo;
        this.gateway = gateway;
        this.clock = clock;
    }

    // ---------- WebSocket sessions ----------

    public void connect(String sessionId, Long userId) {
        boolean wasOnline = isOnline(userId);
        sessions.put(sessionId, new Client(userId, clock.get()));
        if (!wasOnline) {
            changed(userId, true);
        }
    }

    public void disconnect(String sessionId) {
        Client c = sessions.remove(sessionId);
        if (c != null && !isOnline(c.userId)) {
            changed(c.userId, false);
        }
    }

    public void heartbeat(String sessionId) {
        Client c = sessions.get(sessionId);
        if (c != null) {
            c.lastBeat = clock.get();
            touch(c.userId);
        }
    }

    public void viewing(String sessionId, String kind, Long id) {
        Client c = sessions.get(sessionId);
        if (c != null) {
            c.viewing = normalise(kind, id);
            c.lastBeat = clock.get();
        }
    }

    // ---------- polling fallback (REST heartbeat every 5 to 30 seconds) ----------

    public void pollingHeartbeat(Long userId, String kind, Long id) {
        boolean wasOnline = isOnline(userId);
        Client c = pollers.computeIfAbsent(userId, k -> new Client(userId, clock.get()));
        c.lastBeat = clock.get();
        c.viewing = normalise(kind, id);
        if (!wasOnline) {
            changed(userId, true);
        } else {
            touch(userId);
        }
    }

    // ---------- queries ----------

    public boolean isOnline(Long userId) {
        Instant now = clock.get();
        return sessions.values().stream().anyMatch(c -> c.userId.equals(userId))
                || pollers.values().stream().anyMatch(c -> c.userId.equals(userId) && fresh(c, now, POLLING_TIMEOUT));
    }

    /** True when one of the user's clients has exactly that chat open right now. */
    public boolean isViewing(Long userId, String kind, Long id) {
        Instant now = clock.get();
        return sessions.values().stream().anyMatch(c -> c.userId.equals(userId) && c.viewing.is(kind, id))
                || pollers.values().stream().anyMatch(c -> c.userId.equals(userId) && c.viewing.is(kind, id)
                        && fresh(c, now, POLLING_TIMEOUT));
    }

    /** Presence of several users: live state for online, the stored last-seen time otherwise. */
    public List<PresenceView> presenceOf(Collection<Long> userIds) {
        Set<Long> ids = new HashSet<>(userIds);
        Map<Long, Instant> seen = new HashMap<>();
        if (!ids.isEmpty()) {
            try {
                for (UserPresence p : repo.findByUserIdIn(ids)) {
                    seen.put(p.getUserId(), p.getLastSeenAt());
                }
            } catch (RuntimeException e) {
                log.warn("Presence lookup failed: {}", e.getClass().getSimpleName());
            }
        }
        List<PresenceView> out = new ArrayList<>();
        for (Long id : userIds) {
            boolean online = isOnline(id);
            out.add(new PresenceView(id, online, online ? clock.get() : seen.get(id)));
        }
        return out;
    }

    // ---------- sweep ----------

    // ===== IMPORTANT: scheduled job, every 30 seconds =====
    /** Drops silent sessions and polling clients and broadcasts who went offline. */
    @Scheduled(fixedDelay = 30_000, initialDelay = 30_000)
    public void sweep() {
        Instant now = clock.get();
        Set<Long> affected = new HashSet<>();
        sessions.entrySet().removeIf(e -> {
            boolean stale = !fresh(e.getValue(), now, SESSION_TIMEOUT);
            if (stale) {
                affected.add(e.getValue().userId);
            }
            return stale;
        });
        pollers.entrySet().removeIf(e -> {
            boolean stale = !fresh(e.getValue(), now, POLLING_TIMEOUT);
            if (stale) {
                affected.add(e.getKey());
            }
            return stale;
        });
        for (Long userId : affected) {
            if (!isOnline(userId)) {
                changed(userId, false);
            }
        }
    }

    // ---------- helpers ----------

    private static boolean fresh(Client c, Instant now, Duration timeout) {
        return c.lastBeat.plus(timeout).isAfter(now);
    }

    private static Viewing normalise(String kind, Long id) {
        if ((DM.equals(kind) || ROOM.equals(kind)) && id != null) {
            return new Viewing(kind, id);
        }
        return new Viewing(null, null);
    }

    /** Saves the last-seen time at most once per heartbeat interval per user. */
    private void touch(Long userId) {
        Instant now = clock.get();
        Instant last = lastSaved.get(userId);
        if (last == null || !last.plus(HEARTBEAT).isAfter(now)) {
            save(userId, true, now);
        }
    }

    private void changed(Long userId, boolean online) {
        Instant now = clock.get();
        save(userId, online, now);
        gateway.broadcastPresence(new RealtimeEvent("presence", new PresenceView(userId, online, now)));
    }

    private void save(Long userId, boolean online, Instant now) {
        lastSaved.put(userId, now);
        try {
            UserPresence p = repo.findById(userId).orElseGet(UserPresence::new);
            p.setUserId(userId);
            p.setOnline(online);
            p.setLastSeenAt(now);
            repo.save(p);
        } catch (RuntimeException e) {
            log.warn("Presence update failed: {}", e.getClass().getSimpleName());
        }
    }
}
