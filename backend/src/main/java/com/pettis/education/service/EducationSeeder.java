// Adds the built-in guides on first start.
// Feature: Education Hub.
package com.pettis.education.service;

import com.pettis.education.model.EducationResource;
import com.pettis.education.model.EducationTranslation;
import com.pettis.education.model.TranslationSource;
import com.pettis.education.repository.EducationResourceRepository;
import com.pettis.education.repository.EducationTranslationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Fills the Education Hub (Stage 4) with the built-in guides from {@link EducationSeedData} on startup,
 * only when education_resources is empty, so running it twice never duplicates anything.
 * Each guide is saved in English with a MANUAL Bangla translation, in one transaction (all or nothing).
 * A seeding problem is logged and never stops the app.
 */
@Component
public class EducationSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(EducationSeeder.class);

    private final EducationResourceRepository resources;
    private final EducationTranslationRepository translations;
    private final TransactionTemplate tx;

    public EducationSeeder(EducationResourceRepository resources, EducationTranslationRepository translations,
                           PlatformTransactionManager txManager) {
        this.resources = resources;
        this.translations = translations;
        this.tx = new TransactionTemplate(txManager);
    }

    @Override
    public void run(String... args) {
        try {
            if (resources.count() > 0) {
                return;
            }
            Integer saved = tx.execute(status -> seed());
            log.info("Education Hub: seeded {} built-in guides (English + Bangla)", saved);
        } catch (RuntimeException e) {
            log.warn("Education Hub: built-in guides were not seeded ({})", e.getClass().getSimpleName());
        }
    }

    private int seed() {
        int count = 0;
        for (EducationSeedData.Guide g : EducationSeedData.GUIDES) {
            EducationResource r = new EducationResource();
            r.setTitle(g.title());
            r.setSummary(g.summary());
            r.setContent(g.content());
            r.setCategory(g.category());
            r.setSpecies(g.species());
            r.setLanguage("en");
            r.setVideoQuery(g.videoQuery());
            r = resources.save(r);

            EducationTranslation bn = new EducationTranslation();
            bn.setResourceId(r.getId());
            bn.setLang("bn");
            bn.setTitle(g.bnTitle());
            bn.setSummary(g.bnSummary());
            bn.setContent(g.bnContent());
            bn.setSource(TranslationSource.MANUAL);
            translations.save(bn);
            count++;
        }
        return count;
    }
}
