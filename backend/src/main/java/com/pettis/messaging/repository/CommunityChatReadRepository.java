// How far each member has read.
// Feature: Messages and group chat.
package com.pettis.messaging.repository;

import com.pettis.messaging.model.CommunityChatRead;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Read markers of community group chats. */
public interface CommunityChatReadRepository extends JpaRepository<CommunityChatRead, Long> {

    Optional<CommunityChatRead> findByCommunityIdAndUserId(Long communityId, Long userId);
}
