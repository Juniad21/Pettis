package com.pettis.repository;

import com.pettis.model.NearbySavedPlace;
import com.pettis.model.User;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Every query is scoped to one user, so nobody can see or change another user's saved places. */
public interface NearbySavedPlaceRepository extends JpaRepository<NearbySavedPlace, Long> {

    List<NearbySavedPlace> findByUserOrderByCreatedAtDesc(User user);

    Optional<NearbySavedPlace> findByUserAndPlaceId(User user, String placeId);

    long countByUser(User user);
}
