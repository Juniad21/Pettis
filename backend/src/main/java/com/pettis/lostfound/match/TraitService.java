// Gets the traits of a pet, from its photo or from the report text.
// Feature: Lost and Found, Pet Face Match.
package com.pettis.lostfound.match;

import com.pettis.auth.model.User;
import com.pettis.lostfound.match.PetTraitProfile.AnalyzedBy;
import com.pettis.lostfound.match.PetTraitProfile.SourceType;
import com.pettis.lostfound.model.PetReport;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/** Not transactional on purpose: the AI can take seconds, and no database connection should wait for it. */
@Service
public class TraitService {

    private static final Logger log = LoggerFactory.getLogger(TraitService.class);

    /** New photos the AI looks at during one request. The rest use their text now and the backfill job later. */
    static final int MAX_NEW_PER_REQUEST = 15;
    /** No new AI call starts after this long, so a slow AI cannot hold up one request. */
    static final Duration MAX_TIME_PER_REQUEST = Duration.ofSeconds(12);
    /** A text profile of a report with a photo gets another AI try after this long. */
    static final Duration RETRY_AI_AFTER = Duration.ofDays(1);

    private final PetTraitProfileRepository profiles;
    private final GeminiVisionClient vision;
    private final ImageBytesLoader images;

    public TraitService(PetTraitProfileRepository profiles, GeminiVisionClient vision, ImageBytesLoader images) {
        this.profiles = profiles;
        this.vision = vision;
        this.images = images;
    }

    public Optional<PetTraits> analyze(byte[] photo, String mime) {
        return vision.describe(photo, mime);
    }

    /** The saved traits of a lost report, or new ones (which are then saved). */
    public PetTraits traitsForLostPost(PetReport post) {
        return traitsForLostPosts(List.of(post)).get(post.getId());
    }

    /** Traits per report id, for every report in the list. */
    public Map<Long, PetTraits> traitsForLostPosts(List<PetReport> posts) {
        Map<Long, PetTraits> out = new HashMap<>();
        if (posts.isEmpty()) {
            return out;
        }
        Map<Long, PetTraitProfile> saved = profiles
                .findBySourceTypeAndSourceIdIn(SourceType.LOST_POST, posts.stream().map(PetReport::getId).toList())
                .stream().collect(Collectors.toMap(PetTraitProfile::getSourceId, p -> p));
        Instant stopAi = Instant.now().plus(MAX_TIME_PER_REQUEST);
        int aiLeft = MAX_NEW_PER_REQUEST;
        for (PetReport post : posts) {
            PetTraitProfile profile = saved.get(post.getId());
            PetTraits traits;
            if (profile != null && !isOutdated(post, profile)) {
                traits = profile.traits();
            } else if (!canUseAi(post)) {
                traits = save(post, profile, LostPostText.traits(post), AnalyzedBy.TEXT_FALLBACK);
            } else if (aiLeft > 0 && Instant.now().isBefore(stopAi)) {
                aiLeft--;
                traits = build(post, profile);
            } else {
                traits = LostPostText.traits(post); // not saved, so the AI still gets its turn
            }
            // The owner knows the species, and may have corrected it since the photo was analysed
            out.put(post.getId(), traits.withSpecies(LostPostText.species(post.getSpecies())));
        }
        return out;
    }

    /** Saves traits from the text only, without any AI call (demo data). Does nothing when traits exist. */
    public void saveFromText(PetReport post) {
        if (profiles.findBySourceTypeAndSourceId(SourceType.LOST_POST, post.getId()).isEmpty()) {
            save(post, null, LostPostText.traits(post), AnalyzedBy.TEXT_FALLBACK);
        }
    }

    /** Remembers a finder's photo, so owners can be matched with it later. */
    public void saveFoundUpload(User finder, String photoUrl, PetTraits traits, AnalyzedBy by, String area,
                                Double latitude, Double longitude) {
        PetTraitProfile p = new PetTraitProfile();
        p.setSourceType(SourceType.FOUND_UPLOAD);
        p.setSourceId(ThreadLocalRandom.current().nextLong(1, Long.MAX_VALUE));
        p.setPhotoUrl(photoUrl);
        p.setTraits(traits);
        p.setAnalyzedBy(by);
        p.setUploader(finder);
        p.setApproxArea(area);
        p.setLatitude(latitude);
        p.setLongitude(longitude);
        profiles.saveAndFlush(p);
    }

    private PetTraits build(PetReport post, PetTraitProfile old) {
        PetTraits text = LostPostText.traits(post);
        PetTraits seen = images.load(post.getPhotoUrl()).flatMap(i -> vision.describe(i.bytes(), i.mime())).orElse(null);
        if (seen == null) {
            return save(post, old, text, AnalyzedBy.TEXT_FALLBACK);
        }
        // The owner's own words win for the breed and come first in the marks
        String breed = text.breedGuess() != null ? text.breedGuess() : seen.breedGuess();
        String marks = text.marks() == null ? seen.marks()
                : seen.marks() == null ? text.marks() : text.marks() + ". " + seen.marks();
        PetTraits both = new PetTraits(text.species(), breed, seen.colors(), seen.pattern(), seen.size(), seen.coat(),
                seen.earType(), seen.hasCollar(), marks, seen.confidence());
        return save(post, old, both, AnalyzedBy.AI);
    }

    private PetTraits save(PetReport post, PetTraitProfile old, PetTraits traits, AnalyzedBy by) {
        PetTraitProfile p = old != null ? old : new PetTraitProfile();
        p.setSourceType(SourceType.LOST_POST);
        p.setSourceId(post.getId());
        p.setPhotoUrl(post.getPhotoUrl());
        p.setTraits(traits);
        p.setAnalyzedBy(by);
        p.setCreatedAt(Instant.now());
        try {
            profiles.saveAndFlush(p);
        } catch (DataIntegrityViolationException e) {
            log.info("Traits of report {} were just saved by another request", post.getId());
        }
        return traits;
    }

    private boolean canUseAi(PetReport post) {
        return post.getPhotoUrl() != null && !post.getPhotoUrl().isBlank() && vision.isConfigured();
    }

    private boolean isOutdated(PetReport post, PetTraitProfile p) {
        if (!Objects.equals(post.getPhotoUrl(), p.getPhotoUrl())) {
            return true;
        }
        if (p.getAnalyzedBy() == AnalyzedBy.AI) {
            return false;
        }
        boolean edited = post.getUpdatedAt() != null && post.getUpdatedAt().isAfter(p.getCreatedAt());
        boolean retryAi = canUseAi(post) && p.getCreatedAt().isBefore(Instant.now().minus(RETRY_AI_AFTER));
        return edited || retryAi;
    }
}
