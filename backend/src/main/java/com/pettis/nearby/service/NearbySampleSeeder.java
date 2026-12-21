// Adds the demo directory on first start.
// Feature: Nearby Services.
package com.pettis.nearby.service;

import com.pettis.nearby.model.NearbySamplePlace;
import com.pettis.nearby.repository.NearbySamplePlaceRepository;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Fills nearby_sample_places with the fictional demo entries from {@link NearbySampleData}, only when the table is
 * empty. No longer a Spring bean: sample places are not served any more (the Nearby map uses real OpenStreetMap
 * places), so it does not run at startup. The class and the table are kept so existing rows are untouched.
 */
public class NearbySampleSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(NearbySampleSeeder.class);

    private final NearbySamplePlaceRepository samples;
    private final TransactionTemplate tx;

    public NearbySampleSeeder(NearbySamplePlaceRepository samples, PlatformTransactionManager txManager) {
        this.samples = samples;
        this.tx = new TransactionTemplate(txManager);
    }

    @Override
    public void run(String... args) {
        try {
            if (samples.count() > 0) {
                return;
            }
            Integer saved = tx.execute(status -> samples.saveAll(build()).size());
            log.info("Nearby Services Map: seeded {} sample places (demo data)", saved);
        } catch (RuntimeException e) {
            log.warn("Nearby Services Map: sample places were not seeded ({})", e.getClass().getSimpleName());
        }
    }

    /** The demo rows, unsaved. */
    public static List<NearbySamplePlace> build() {
        return NearbySampleData.ENTRIES.stream().map(e -> {
            NearbySamplePlace p = new NearbySamplePlace();
            p.setName(e.name());
            p.setCategory(e.category());
            p.setAddress(e.address());
            p.setLatitude(e.latitude());
            p.setLongitude(e.longitude());
            p.setPhone(e.phone());
            p.setOpeningHours(e.openingHours());
            return p;
        }).toList();
    }
}
