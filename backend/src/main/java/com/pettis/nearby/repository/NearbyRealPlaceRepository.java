// Real places copied from OpenStreetMap.
// Feature: Nearby Services.
package com.pettis.nearby.repository;

import com.pettis.nearby.model.NearbyCategory;
import com.pettis.nearby.model.NearbyRealPlace;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Real places imported from OpenStreetMap. Box queries come in two forms instead of "(:category is null or ...)",
 * which PostgreSQL cannot type when the parameter is null.
 */
public interface NearbyRealPlaceRepository extends JpaRepository<NearbyRealPlace, Long> {

    Optional<NearbyRealPlace> findByOsmId(String osmId);

    @Query("select p from NearbyRealPlace p where p.latitude between :south and :north"
            + " and p.longitude between :west and :east")
    List<NearbyRealPlace> findInBox(@Param("south") double south, @Param("west") double west,
                                    @Param("north") double north, @Param("east") double east);

    @Query("select p from NearbyRealPlace p where p.category = :category and p.latitude between :south and :north"
            + " and p.longitude between :west and :east")
    List<NearbyRealPlace> findInBoxAndCategory(@Param("south") double south, @Param("west") double west,
                                               @Param("north") double north, @Param("east") double east,
                                               @Param("category") NearbyCategory category);

    long countByCategory(NearbyCategory category);
}
