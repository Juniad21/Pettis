// How the app pushes live events to browsers.
// Feature: Messages and group chat.
package com.pettis.messaging.service;

import com.pettis.messaging.dto.ChatDtos.RealtimeEvent;

/**
 * Pushes events to browsers over STOMP. The real implementation (StompRealtimeGateway) sends only after the current
 * transaction commits, so nobody sees a message that was rolled back. Unit tests use a recording fake.
 */
public interface RealtimeGateway {

    String QUEUE_MESSAGES = "/queue/messages";
    String QUEUE_NOTIFICATIONS = "/queue/notifications";
    String TOPIC_PRESENCE = "/topic/presence";

    static String roomTopic(Long communityId) {
        return "/topic/community." + communityId;
    }

    /** To every session of one user: queue is QUEUE_MESSAGES or QUEUE_NOTIFICATIONS. */
    void toUser(Long userId, String queue, RealtimeEvent event);

    /** To everyone subscribed to /topic/community.{id} (members only, checked on subscribe). */
    void toRoom(Long communityId, RealtimeEvent event);

    /** To /topic/presence. */
    void broadcastPresence(RealtimeEvent event);
}
