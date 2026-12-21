// Reads and updates the notifications of one user.
// Feature: Notifications.
package com.pettis.notifications.repository;

import com.pettis.notifications.model.UserNotification;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** The notification bar. Every query is scoped to one user (someone else's notification is a 404). */
public interface UserNotificationRepository extends JpaRepository<UserNotification, Long> {

    @Query(value = "select n from UserNotification n where n.user.id = :userId order by n.createdAt desc, n.id desc",
            countQuery = "select count(n) from UserNotification n where n.user.id = :userId")
    Page<UserNotification> findForUser(@Param("userId") Long userId, Pageable pageable);

    @Query(value = "select n from UserNotification n where n.user.id = :userId and n.readAt is null"
            + " order by n.createdAt desc, n.id desc",
            countQuery = "select count(n) from UserNotification n where n.user.id = :userId and n.readAt is null")
    Page<UserNotification> findUnreadForUser(@Param("userId") Long userId, Pageable pageable);

    @Query("select n from UserNotification n where n.id = :id and n.user.id = :userId")
    Optional<UserNotification> findMine(@Param("id") Long id, @Param("userId") Long userId);

    /** The unread notification of a group ("room:5"), if there is one. */
    @Query("select n from UserNotification n where n.user.id = :userId and n.groupKey = :groupKey"
            + " and n.readAt is null")
    Optional<UserNotification> findUnreadGroup(@Param("userId") Long userId, @Param("groupKey") String groupKey);

    @Query("select count(n) from UserNotification n where n.user.id = :userId and n.readAt is null")
    long countUnread(@Param("userId") Long userId);

    @Query("select count(n) from UserNotification n where n.user.id = :userId and n.title = :title")
    long countByUserAndTitle(@Param("userId") Long userId, @Param("title") String title);

    @Modifying
    @Query("update UserNotification n set n.readAt = :now where n.user.id = :userId and n.readAt is null")
    int markAllRead(@Param("userId") Long userId, @Param("now") Instant now);

    @Modifying
    @Query("update UserNotification n set n.readAt = :now where n.user.id = :userId and n.groupKey = :groupKey"
            + " and n.readAt is null")
    int markGroupRead(@Param("userId") Long userId, @Param("groupKey") String groupKey, @Param("now") Instant now);
}
