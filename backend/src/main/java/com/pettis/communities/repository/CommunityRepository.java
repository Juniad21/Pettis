// The communities.
// Feature: Communities.
package com.pettis.communities.repository;

import com.pettis.auth.model.User;
import com.pettis.communities.model.Community;
import com.pettis.communities.model.CommunityTopic;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Communities (Module 2, Mashia). Filters are passed as a collection and a LIKE pattern (never null), because
 * PostgreSQL cannot type a null parameter in "(:x is null or ...)". The list queries need no fetch join: the
 * summaries only use the community's own columns.
 */
public interface CommunityRepository extends JpaRepository<Community, Long> {

    boolean existsByNameIgnoreCase(String name);

    boolean existsBySlug(String slug);

    /** All communities in the given topics whose name or description matches the pattern ("%" for all). */
    @Query(value = "select c from Community c where c.topic in :topics"
            + " and (lower(c.name) like :q escape '\\' or lower(coalesce(c.description, '')) like :q escape '\\')"
            + " order by c.name asc, c.id asc",
            countQuery = "select count(c) from Community c where c.topic in :topics"
                    + " and (lower(c.name) like :q escape '\\'"
                    + " or lower(coalesce(c.description, '')) like :q escape '\\')")
    Page<Community> search(@Param("topics") Collection<CommunityTopic> topics, @Param("q") String q,
                           Pageable pageable);

    /** The same, limited to communities the user is a member of. */
    @Query(value = "select c from Community c where c.topic in :topics"
            + " and exists (select 1 from CommunityMember m where m.community = c and m.user = :user)"
            + " and (lower(c.name) like :q escape '\\' or lower(coalesce(c.description, '')) like :q escape '\\')"
            + " order by c.name asc, c.id asc",
            countQuery = "select count(c) from Community c where c.topic in :topics"
                    + " and exists (select 1 from CommunityMember m where m.community = c and m.user = :user)"
                    + " and (lower(c.name) like :q escape '\\'"
                    + " or lower(coalesce(c.description, '')) like :q escape '\\')")
    Page<Community> searchMine(@Param("user") User user, @Param("topics") Collection<CommunityTopic> topics,
                               @Param("q") String q, Pageable pageable);

    /** One community with its creator (for the detail page). */
    @Query("select c from Community c left join fetch c.createdBy where c.id = :id")
    Optional<Community> findDetail(@Param("id") Long id);
}
