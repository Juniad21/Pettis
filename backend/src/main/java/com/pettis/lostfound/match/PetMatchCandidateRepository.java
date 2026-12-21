// Finds possible matches for the owner of a lost report.
// Feature: Lost and Found, Pet Face Match.
package com.pettis.lostfound.match;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Every owner query goes through the report, so candidates of a deleted or someone else's report never show. */
public interface PetMatchCandidateRepository extends JpaRepository<PetMatchCandidate, Long> {

    @Query("select c from PetMatchCandidate c where c.lostPostId = :postId and c.finder.id = :finderId"
            + " and c.finderPhotoUrl = :photoUrl")
    Optional<PetMatchCandidate> findSent(@Param("postId") Long postId, @Param("finderId") Long finderId,
                                         @Param("photoUrl") String photoUrl);

    @Query("select c from PetMatchCandidate c where c.lostPostId in"
            + " (select r.id from PetReport r where r.reporter.id = :ownerId) order by c.createdAt desc, c.id desc")
    Page<PetMatchCandidate> findForOwner(@Param("ownerId") Long ownerId, Pageable pageable);

    /** The caller checks first that the report is the user's own. */
    @Query("select c from PetMatchCandidate c where c.lostPostId = :postId order by c.createdAt desc, c.id desc")
    Page<PetMatchCandidate> findForPost(@Param("postId") Long postId, Pageable pageable);

    @Query("select count(c) from PetMatchCandidate c where c.status = :status and c.lostPostId in"
            + " (select r.id from PetReport r where r.reporter.id = :ownerId)")
    long countForOwner(@Param("ownerId") Long ownerId, @Param("status") PetMatchCandidate.Status status);

    /** With the finder loaded. Empty when the report is not the user's (the service turns that into a 404). */
    @Query("select c from PetMatchCandidate c join fetch c.finder where c.id = :id and c.lostPostId in"
            + " (select r.id from PetReport r where r.reporter.id = :ownerId)")
    Optional<PetMatchCandidate> findOwn(@Param("id") Long id, @Param("ownerId") Long ownerId);
}
