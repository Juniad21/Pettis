// Group chat messages.
// Feature: Messages and group chat.
package com.pettis.messaging.repository;

import com.pettis.messaging.model.CommunityChatMessage;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Community group chat. Every read fetches the sender (open-in-view is off). Callers check membership first. */
public interface CommunityChatMessageRepository extends JpaRepository<CommunityChatMessage, Long> {

    /** The newest messages, newest first (the service reverses them). */
    @Query("select m from CommunityChatMessage m join fetch m.sender where m.community.id = :communityId"
            + " order by m.id desc")
    List<CommunityChatMessage> findLatest(@Param("communityId") Long communityId, Pageable pageable);

    @Query("select m from CommunityChatMessage m join fetch m.sender where m.community.id = :communityId"
            + " and m.id < :beforeId order by m.id desc")
    List<CommunityChatMessage> findBefore(@Param("communityId") Long communityId, @Param("beforeId") Long beforeId,
                                         Pageable pageable);

    /** Newer than afterId, oldest first (polling fallback). */
    @Query("select m from CommunityChatMessage m join fetch m.sender where m.community.id = :communityId"
            + " and m.id > :afterId order by m.id asc")
    List<CommunityChatMessage> findAfter(@Param("communityId") Long communityId, @Param("afterId") Long afterId,
                                         Pageable pageable);

    /** One message with its sender and community. */
    @Query("select m from CommunityChatMessage m join fetch m.sender join fetch m.community where m.id = :id")
    Optional<CommunityChatMessage> findDetail(@Param("id") Long id);

    /** Messages by id with their senders (reply previews). */
    @Query("select m from CommunityChatMessage m join fetch m.sender where m.id in :ids")
    List<CommunityChatMessage> findWithSender(@Param("ids") Collection<Long> ids);

    /** The newest message of each community (sidebar preview). */
    @Query("select m from CommunityChatMessage m join fetch m.sender where m.id in"
            + " (select max(m2.id) from CommunityChatMessage m2 where m2.community.id in :ids"
            + " group by m2.community.id)")
    List<CommunityChatMessage> findLastMessages(@Param("ids") Collection<Long> ids);

    @Query("select max(m.id) from CommunityChatMessage m where m.community.id = :communityId")
    Long findMaxId(@Param("communityId") Long communityId);

    /**
     * Rows of [communityId, unreadCount]: messages from others, not removed, newer than the user's read marker
     * (all of them when there is no marker).
     */
    @Query("select m.community.id, count(m) from CommunityChatMessage m where m.community.id in :ids"
            + " and m.sender.id <> :userId and m.deletedAt is null"
            + " and not exists (select 1 from CommunityChatRead r where r.communityId = m.community.id"
            + " and r.userId = :userId and r.lastReadMessageId >= m.id)"
            + " group by m.community.id")
    List<Object[]> countUnread(@Param("userId") Long userId, @Param("ids") Collection<Long> ids);

    long countByCommunityId(Long communityId);
}
