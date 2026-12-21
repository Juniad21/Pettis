// Reactions on messages.
// Feature: Messages and group chat.
package com.pettis.messaging.repository;

import com.pettis.messaging.model.ChatScope;
import com.pettis.messaging.model.MessageReaction;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Emoji reactions. Callers check that the user may see the message first. */
public interface MessageReactionRepository extends JpaRepository<MessageReaction, Long> {

    @Query("select r from MessageReaction r where r.scope = :scope and r.messageId = :messageId"
            + " and r.user.id = :userId")
    Optional<MessageReaction> findMine(@Param("scope") ChatScope scope, @Param("messageId") Long messageId,
                                       @Param("userId") Long userId);

    /** Rows of [messageId, emoji, userId] for a page of messages, oldest reaction first. */
    @Query("select r.messageId, r.emoji, r.user.id from MessageReaction r where r.scope = :scope"
            + " and r.messageId in :ids order by r.id asc")
    List<Object[]> findRows(@Param("scope") ChatScope scope, @Param("ids") Collection<Long> ids);
}
