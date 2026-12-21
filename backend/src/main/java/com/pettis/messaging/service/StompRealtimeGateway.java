// Pushes live events over the WebSocket.
// Feature: Messages and group chat.
package com.pettis.messaging.service;

import com.pettis.messaging.dto.ChatDtos.RealtimeEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * STOMP implementation of {@link RealtimeGateway} on the in-memory simple broker. Inside a transaction the send is
 * deferred until after commit; a failed push is logged and never breaks the request that triggered it.
 * The STOMP user name is the user id (see StompAuthInterceptor), so /user/queue/... reaches every session of that user.
 */
@Component
public class StompRealtimeGateway implements RealtimeGateway {

    private static final Logger log = LoggerFactory.getLogger(StompRealtimeGateway.class);

    private final SimpMessagingTemplate template;

    public StompRealtimeGateway(SimpMessagingTemplate template) {
        this.template = template;
    }

    @Override
    public void toUser(Long userId, String queue, RealtimeEvent event) {
        afterCommit(() -> template.convertAndSendToUser(String.valueOf(userId), queue, event));
    }

    @Override
    public void toRoom(Long communityId, RealtimeEvent event) {
        afterCommit(() -> template.convertAndSend(RealtimeGateway.roomTopic(communityId), event));
    }

    @Override
    public void broadcastPresence(RealtimeEvent event) {
        afterCommit(() -> template.convertAndSend(TOPIC_PRESENCE, event));
    }

    private static void afterCommit(Runnable send) {
        Runnable safe = () -> {
            try {
                send.run();
            } catch (RuntimeException e) {
                log.warn("Realtime push failed: {}", e.getClass().getSimpleName());
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    safe.run();
                }
            });
        } else {
            safe.run();
        }
    }
}
