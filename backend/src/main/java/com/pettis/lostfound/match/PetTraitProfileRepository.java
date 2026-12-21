// Finds saved traits.
// Feature: Lost and Found, Pet Face Match.
package com.pettis.lostfound.match;

import com.pettis.lostfound.match.PetTraitProfile.SourceType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PetTraitProfileRepository extends JpaRepository<PetTraitProfile, Long> {

    Optional<PetTraitProfile> findBySourceTypeAndSourceId(SourceType sourceType, Long sourceId);

    List<PetTraitProfile> findBySourceTypeAndSourceIdIn(SourceType sourceType, Collection<Long> sourceIds);

    /** Photos of one species uploaded by other people, newest first. */
    @Query("select p from PetTraitProfile p where p.sourceType = :type and p.species = :species"
            + " and p.uploader.id <> :userId order by p.createdAt desc, p.id desc")
    List<PetTraitProfile> findUploadsOfOthers(@Param("type") SourceType type,
                                              @Param("species") PetTraits.Species species,
                                              @Param("userId") Long userId, Pageable pageable);

    /** The caller's own uploads with this photo, newest first. */
    @Query("select p from PetTraitProfile p where p.sourceType = :type and p.uploader.id = :userId"
            + " and p.photoUrl = :photoUrl order by p.id desc")
    List<PetTraitProfile> findOwnUpload(@Param("type") SourceType type, @Param("userId") Long userId,
                                        @Param("photoUrl") String photoUrl);
}
