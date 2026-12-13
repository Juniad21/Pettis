package com.pettis.repository;

import com.pettis.model.NearbySamplePlace;
import org.springframework.data.jpa.repository.JpaRepository;

/** The small fictional demo directory (about 12 rows), so it is filtered in memory. */
public interface NearbySamplePlaceRepository extends JpaRepository<NearbySamplePlace, Long> {}
