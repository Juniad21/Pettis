// The demo places.
// Feature: Nearby Services.
package com.pettis.nearby.repository;

import com.pettis.nearby.model.NearbySamplePlace;
import org.springframework.data.jpa.repository.JpaRepository;

/** The small fictional demo directory (about 12 rows), so it is filtered in memory. */
public interface NearbySamplePlaceRepository extends JpaRepository<NearbySamplePlace, Long> {}
