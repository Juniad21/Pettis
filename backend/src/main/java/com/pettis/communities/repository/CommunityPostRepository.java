// Replies in threads.
// Feature: Communities.
package com.pettis.communities.repository;

import com.pettis.communities.model.CommunityPost;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Replies in discussion threads. Every read fetches the author (open-in-view is off). */
public interface CommunityPostRepository extends JpaRepository<CommunityPost, Long> {

    /** Replies of one thread, oldest first (removed ones included, shown as "[removed]"). */
    @Query(value = "select p from CommunityPost p join fetch p.author where p.thread.id = :threadId"
            + " order by p.createdAt asc, p.id asc",
            countQuery = "select count(p) from CommunityPost p where p.thread.id = :threadId")
    Page<CommunityPost> findForThread(@Param("threadId") Long threadId, Pageable pageable);

    /** One reply with its author, thread and the thread's community. */
    @Query("select p from CommunityPost p join fetch p.author join fetch p.thread t join fetch t.community"
            + " where p.id = :id")
    Optional<CommunityPost> findDetail(@Param("id") Long id);

    /** Rows of [threadId, replyCount], removed replies not counted. */
    @Query("select p.thread.id, count(p) from CommunityPost p where p.thread.id in :ids and p.deleted = false"
            + " group by p.thread.id")
    List<Object[]> countRepliesByThreadIds(@Param("ids") Collection<Long> ids);
}
