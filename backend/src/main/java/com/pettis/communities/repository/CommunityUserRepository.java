// Looks up people for communities and messages.
// Feature: Communities.
package com.pettis.communities.repository;

import com.pettis.auth.model.User;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Read-only user lookups for Communities and Messaging, kept apart from UserRepository so that file is not touched.
 * The services only ever turn these users into {id, displayName}.
 */
public interface CommunityUserRepository extends Repository<User, Long> {

    Optional<User> findById(Long id);

    /** The first account ever created (the CommunitySeeder's creator). */
    Optional<User> findFirstByOrderByIdAsc();

    /** Other users whose display name (full name) matches the LIKE pattern, alphabetical. Never matches email. */
    @Query("select u from User u where u.id <> :excludeId and lower(u.fullName) like :pattern escape '\\'"
            + " order by u.fullName asc, u.id asc")
    List<User> searchByDisplayName(@Param("excludeId") Long excludeId, @Param("pattern") String pattern,
                                   Pageable pageable);
}
