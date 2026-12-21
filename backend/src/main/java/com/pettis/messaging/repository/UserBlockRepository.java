// Who blocked whom.
// Feature: Messages and group chat.
package com.pettis.messaging.repository;

import com.pettis.messaging.model.UserBlock;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Who blocked whom for direct messages. */
public interface UserBlockRepository extends JpaRepository<UserBlock, Long> {

    @Query("select b from UserBlock b where b.blocker.id = :blockerId and b.blocked.id = :blockedId")
    Optional<UserBlock> findPair(@Param("blockerId") Long blockerId, @Param("blockedId") Long blockedId);

    /** Which of these users the blocker has blocked. */
    @Query("select b.blocked.id from UserBlock b where b.blocker.id = :blockerId and b.blocked.id in :ids")
    List<Long> blockedAmong(@Param("blockerId") Long blockerId, @Param("ids") Collection<Long> ids);
}
