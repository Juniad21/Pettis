// Counts unread group messages.
// Feature: Messages and group chat.
package com.pettis.messaging.service;

import com.pettis.messaging.model.CommunityChatRead;
import com.pettis.messaging.repository.CommunityChatMessageRepository;
import com.pettis.messaging.repository.CommunityChatReadRepository;
import java.time.Instant;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** Read markers of community group chats (unread counts). The marker only ever moves forward. */
@Component
public class ChatReadMarkers {

    private final CommunityChatReadRepository reads;
    private final CommunityChatMessageRepository messages;
    private final Supplier<Instant> clock;

    @Autowired
    public ChatReadMarkers(CommunityChatReadRepository reads, CommunityChatMessageRepository messages) {
        this(reads, messages, Instant::now);
    }

    /** For tests. */
    public ChatReadMarkers(CommunityChatReadRepository reads, CommunityChatMessageRepository messages,
                           Supplier<Instant> clock) {
        this.reads = reads;
        this.messages = messages;
        this.clock = clock;
    }

    /** Moves the marker to messageId if that is further. Returns 1 when it moved, 0 otherwise. */
    public int advance(Long communityId, Long userId, long messageId) {
        CommunityChatRead r = reads.findByCommunityIdAndUserId(communityId, userId).orElse(null);
        if (r != null && r.getLastReadMessageId() >= messageId) {
            return 0;
        }
        if (r == null) {
            r = new CommunityChatRead();
            r.setCommunityId(communityId);
            r.setUserId(userId);
        }
        r.setLastReadMessageId(messageId);
        r.setUpdatedAt(clock.get());
        reads.save(r);
        return 1;
    }

    /** Marks everything in the room as read for the user (a new member starts with no old unread history). */
    public int markAllRead(Long communityId, Long userId) {
        Long max = messages.findMaxId(communityId);
        return advance(communityId, userId, max == null ? 0 : max);
    }
}
