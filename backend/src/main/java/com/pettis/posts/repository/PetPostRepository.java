// The feed and a user's posts.
// Feature: Pet Posts.
package com.pettis.posts.repository;

import com.pettis.posts.model.PetPost;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Pet posts (Module 2, Pronoy). Every read fetches the author (open-in-view is off). Deleted posts never come back,
 * and a post with :hideAt or more reports only comes back for its own author.
 */
public interface PetPostRepository extends JpaRepository<PetPost, Long> {

    String FEED_WHERE = " where p.deleted = false"
            + " and (:species = '' or lower(p.species) = :species)"
            + " and (:tagPattern = '%' or concat(',', p.tags, ',') like :tagPattern)"
            + " and (:text = '%' or lower(p.caption) like :text escape '\\'"
            + "      or lower(coalesce(p.petName, '')) like :text escape '\\')"
            + " and (:mineOnly = false or p.author.id = :viewerId)"
            + " and (:savedOnly = false or exists"
            + "      (select s.id from PostSave s where s.post = p and s.user.id = :viewerId))"
            + " and (p.author.id = :viewerId or (select count(r) from PostReport r where r.post = p) < :hideAt)";

    /**
     * The feed, newest first. Empty filters: species = '', tagPattern = '%', text = '%'. tagPattern is "%,tag,%"
     * (tags are stored comma separated). mineOnly and savedOnly narrow to the viewer's own or saved posts.
     */
    @Query(value = "select p from PetPost p join fetch p.author" + FEED_WHERE
            + " order by p.createdAt desc, p.id desc",
            countQuery = "select count(p) from PetPost p" + FEED_WHERE)
    Page<PetPost> findFeed(@Param("viewerId") Long viewerId, @Param("species") String species,
                           @Param("tagPattern") String tagPattern, @Param("text") String text,
                           @Param("mineOnly") boolean mineOnly, @Param("savedOnly") boolean savedOnly,
                           @Param("hideAt") long hideAt, Pageable pageable);

    /** One post that is not deleted, with its author (the caller still applies the report rule). */
    @Query("select p from PetPost p join fetch p.author where p.id = :id and p.deleted = false")
    Optional<PetPost> findActive(@Param("id") Long id);
}
