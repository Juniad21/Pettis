// The discussion threads.
// Feature: Communities.
package com.pettis.communities.repository;

import com.pettis.communities.model.CommunityThread;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Discussion threads. Every read fetches what the response needs (open-in-view is off). */
public interface CommunityThreadRepository extends JpaRepository<CommunityThread, Long> {

    /** Threads of one community: pinned first, then the most recently active. */
    @Query(value = "select t from CommunityThread t join fetch t.author where t.community.id = :communityId"
            + " order by t.pinned desc, t.lastActivityAt desc, t.id desc",
            countQuery = "select count(t) from CommunityThread t where t.community.id = :communityId")
    Page<CommunityThread> findForCommunity(@Param("communityId") Long communityId, Pageable pageable);

    /** One thread with its author and community. */
    @Query("select t from CommunityThread t join fetch t.author join fetch t.community where t.id = :id")
    Optional<CommunityThread> findDetail(@Param("id") Long id);

    /** Rows of [communityId, threadCount]. */
    @Query("select t.community.id, count(t) from CommunityThread t where t.community.id in :ids"
            + " group by t.community.id")
    List<Object[]> countByCommunityIds(@Param("ids") Collection<Long> ids);
}
