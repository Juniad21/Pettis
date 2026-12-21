// Conversations between two people.
// Feature: Messages and group chat.
package com.pettis.messaging.repository;

import com.pettis.messaging.model.DirectConversation;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Direct conversations. Every read is scoped to a participant and fetches both users (open-in-view is off).
 * userA always has the smaller id (see MessagingService.startConversation).
 */
public interface DirectConversationRepository extends JpaRepository<DirectConversation, Long> {

    @Query("select c from DirectConversation c join fetch c.userA join fetch c.userB"
            + " where c.userA.id = :userAId and c.userB.id = :userBId")
    Optional<DirectConversation> findPair(@Param("userAId") Long userAId, @Param("userBId") Long userBId);

    /** Empty when it does not exist or the user is not in it (the service turns both into a 404). */
    @Query("select c from DirectConversation c join fetch c.userA join fetch c.userB"
            + " where c.id = :id and (c.userA.id = :userId or c.userB.id = :userId)")
    Optional<DirectConversation> findForParticipant(@Param("id") Long id, @Param("userId") Long userId);

    /**
     * The user's conversations, newest activity first. A conversation without messages is only listed for the
     * person who started it.
     */
    @Query("select c from DirectConversation c join fetch c.userA join fetch c.userB"
            + " where (c.userA.id = :userId or c.userB.id = :userId)"
            + " and (c.lastMessageAt is not null or c.startedById = :userId)"
            + " order by coalesce(c.lastMessageAt, c.createdAt) desc, c.id desc")
    List<DirectConversation> findForUser(@Param("userId") Long userId);
}
