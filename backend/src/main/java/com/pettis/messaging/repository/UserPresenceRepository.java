// Last seen times.
// Feature: Messages and group chat.
package com.pettis.messaging.repository;

import com.pettis.messaging.model.UserPresence;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Online status and last-seen times. */
public interface UserPresenceRepository extends JpaRepository<UserPresence, Long> {

    List<UserPresence> findByUserIdIn(Collection<Long> userIds);
}
