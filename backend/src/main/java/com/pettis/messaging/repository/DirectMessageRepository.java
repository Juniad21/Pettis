// Direct messages.
// Feature: Messages and group chat.
package com.pettis.messaging.repository;

import com.pettis.messaging.model.DirectMessage;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Direct messages. Callers check that the user is a participant of the conversation first. */
public interface DirectMessageRepository extends JpaRepository<DirectMessage, Long> {

    /** The newest messages (newest first; the service reverses them). */
    @Query("select m from DirectMessage m join fetch m.sender where m.conversation.id = :conversationId"
            + " order by m.id desc")
    List<DirectMessage> findLatest(@Param("conversationId") Long conversationId, Pageable pageable);

    /** Older messages before a message id, newest first ("load older"). */
    @Query("select m from DirectMessage m join fetch m.sender where m.conversation.id = :conversationId"
            + " and m.id < :beforeId order by m.id desc")
    List<DirectMessage> findBefore(@Param("conversationId") Long conversationId, @Param("beforeId") Long beforeId,
                                   Pageable pageable);

    /** Messages after a message id, oldest first (polling for new messages). */
    @Query("select m from DirectMessage m join fetch m.sender where m.conversation.id = :conversationId"
            + " and m.id > :afterId order by m.id asc")
    List<DirectMessage> findAfter(@Param("conversationId") Long conversationId, @Param("afterId") Long afterId,
                                  Pageable pageable);

    /** The newest message of each of the conversations (for the list preview). */
    @Query("select m from DirectMessage m join fetch m.sender where m.id in"
            + " (select max(m2.id) from DirectMessage m2 where m2.conversation.id in :ids"
            + " group by m2.conversation.id)")
    List<DirectMessage> findLastMessages(@Param("ids") Collection<Long> ids);

    /**
     * Rows of [conversationId, unreadCount]: messages to the user that are not read yet. Messages from someone the
     * user blocked do not count (otherwise the badge could never be cleared without unblocking).
     */
    @Query("select m.conversation.id, count(m) from DirectMessage m where m.conversation.id in :ids"
            + " and m.sender.id <> :userId and m.readAt is null and m.deletedAt is null"
            + " and not exists (select 1 from UserBlock b where b.blocker.id = :userId and b.blocked.id = m.sender.id)"
            + " group by m.conversation.id")
    List<Object[]> countUnread(@Param("userId") Long userId, @Param("ids") Collection<Long> ids);

    /** All unread messages to the user, in every conversation (for the badge), blocked senders excluded. */
    @Query("select count(m) from DirectMessage m join m.conversation c"
            + " where (c.userA.id = :userId or c.userB.id = :userId)"
            + " and m.sender.id <> :userId and m.readAt is null and m.deletedAt is null"
            + " and not exists (select 1 from UserBlock b where b.blocker.id = :userId and b.blocked.id = m.sender.id)")
    long countUnreadTotal(@Param("userId") Long userId);

    /** Marks every message the other participant sent in this conversation as read. Returns how many. */
    @Modifying
    @Query("update DirectMessage m set m.readAt = :now where m.conversation.id = :conversationId"
            + " and m.sender.id <> :userId and m.readAt is null")
    int markRead(@Param("conversationId") Long conversationId, @Param("userId") Long userId,
                 @Param("now") Instant now);

    // ---------- messenger upgrade ----------

    /** One message with its sender and conversation (both participants), for unsend and reactions. */
    @Query("select m from DirectMessage m join fetch m.sender join fetch m.conversation c join fetch c.userA"
            + " join fetch c.userB where m.id = :id")
    Optional<DirectMessage> findDetail(@Param("id") Long id);

    /** Messages by id with their senders (reply quotes). */
    @Query("select m from DirectMessage m join fetch m.sender where m.id in :ids")
    List<DirectMessage> findWithSender(@Param("ids") Collection<Long> ids);

    /** "Delivered": everything sent to the user that was not delivered yet (called when they connect). */
    @Modifying
    @Query("update DirectMessage m set m.deliveredAt = :now where m.deliveredAt is null and m.readAt is null"
            + " and m.sender.id <> :userId and m.conversation.id in (select c.id from DirectConversation c"
            + " where c.userA.id = :userId or c.userB.id = :userId)")
    int markDelivered(@Param("userId") Long userId, @Param("now") Instant now);
}
