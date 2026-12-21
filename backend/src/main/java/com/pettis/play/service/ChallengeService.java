// Pet care challenges and their check-ins.
// Feature: Games and Challenges.
package com.pettis.play.service;

import com.pettis.auth.model.User;
import com.pettis.common.exception.ApiException;
import com.pettis.common.external.PhotoStorageService;
import com.pettis.common.ratelimit.PlayRateLimiter;
import com.pettis.common.storage.ByteArrayMultipartFile;
import com.pettis.common.storage.ImageBytes;
import com.pettis.petid.repository.PetRepository;
import com.pettis.play.dto.PlayDtos.*;
import com.pettis.play.exception.PlayFieldException;
import com.pettis.play.model.Challenge;
import com.pettis.play.model.ChallengeCheckin;
import com.pettis.play.model.ChallengeKind;
import com.pettis.play.repository.ChallengeCheckinRepository;
import com.pettis.play.repository.ChallengeRepository;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

/**
 * Pet care challenges (Module 3, Moune). At most one check-in per challenge per day. When the check-ins in the current
 * period (today, or Monday to Sunday) reach targetCount for the first time, that check-in carries the challenge
 * points, which is how completions are counted without an extra table.
 */
@Service
public class ChallengeService {

    static final int MAX_NOTE = 200;
    static final long MAX_PHOTO_BYTES = PhotoStorageService.MAX_BYTES;
    static final String ALREADY = "You have already checked in to this challenge today";

    private final ChallengeRepository challenges;
    private final ChallengeCheckinRepository checkins;
    private final PetRepository pets;
    private final PhotoStorageService storage;
    private final PlayService play;
    private final PlayRateLimiter limiter;
    private final TransactionTemplate tx;

    public ChallengeService(ChallengeRepository challenges, ChallengeCheckinRepository checkins, PetRepository pets,
                            PhotoStorageService storage, PlayService play, PlayRateLimiter limiter,
                            PlatformTransactionManager txManager) {
        this.challenges = challenges;
        this.checkins = checkins;
        this.pets = pets;
        this.storage = storage;
        this.play = play;
        this.limiter = limiter;
        this.tx = new TransactionTemplate(txManager);
    }

    @Transactional(readOnly = true)
    public List<ChallengeView> list(User user) {
        LocalDate today = PlayService.today();
        LocalDate monday = PlayService.weekStart(today);
        List<ChallengeCheckin> mine = checkins.findForUserBetween(user.getId(), monday, today);
        return challenges.findByActiveTrueOrderByKindAscIdAsc().stream()
                .map(c -> view(c, mine, today))
                .toList();
    }

    /** Not @Transactional: the photo upload happens before the short transaction that saves the check-in. */
    public CheckinResult checkin(User user, Long challengeId, Long petId, String note, MultipartFile photo) {
        Challenge c = challenges.findByIdAndActiveTrue(challengeId)
                .orElseThrow(() -> ApiException.notFound("Challenge not found"));

        Map<String, String> problems = new LinkedHashMap<>();
        String text = note == null ? null : note.trim();
        if (text != null && text.isEmpty()) {
            text = null;
        }
        if (text != null && text.length() > MAX_NOTE) {
            problems.put("note", "Keep the note under " + MAX_NOTE + " characters");
        }
        byte[] bytes = null;
        String mime = null;
        boolean hasPhoto = photo != null && !photo.isEmpty();
        if (!hasPhoto && c.isRequiresPhoto()) {
            problems.put("photo", "This challenge needs a photo");
        } else if (hasPhoto) {
            if (photo.getSize() > MAX_PHOTO_BYTES) {
                problems.put("photo", "Photo is too large (max 8 MB)");
            } else {
                try {
                    bytes = photo.getBytes();
                    mime = ImageBytes.sniff(bytes);
                    if (mime == null) {
                        problems.put("photo", "Only JPG, PNG or WEBP photos are allowed");
                    }
                } catch (IOException e) {
                    problems.put("photo", "Could not read the uploaded photo");
                }
            }
        }
        if (!problems.isEmpty()) {
            throw new PlayFieldException(problems);
        }
        if (petId != null) {
            pets.findByIdAndOwner(petId, user).orElseThrow(() -> ApiException.notFound("Pet not found"));
        }
        LocalDate today = PlayService.today();
        if (checkins.existsByUserIdAndChallengeIdAndCheckinDate(user.getId(), c.getId(), today)) {
            throw new ApiException(HttpStatus.CONFLICT, ALREADY);
        }

        limiter.check(PlayRateLimiter.Action.CHALLENGE_CHECKIN, user.getId()); // checked last

        String photoUrl = bytes == null ? null : storage.store(new ByteArrayMultipartFile("photo",
                "challenge." + ImageBytes.extension(mime), mime, bytes));
        String finalNote = text;
        return tx.execute(status -> save(user, c, petId, finalNote, photoUrl, today));
    }

    private CheckinResult save(User user, Challenge c, Long petId, String note, String photoUrl, LocalDate today) {
        ChallengeCheckin ci = new ChallengeCheckin();
        ci.setUser(user);
        ci.setChallenge(c);
        ci.setPetId(petId);
        ci.setCheckinDate(today);
        ci.setNote(note);
        ci.setPhotoUrl(photoUrl);
        ci.setCreatedAt(Instant.now());
        try {
            ci = checkins.saveAndFlush(ci);
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT, ALREADY);
        }

        LocalDate start = periodStart(c, today);
        long count = checkins.countByUserIdAndChallengeIdAndCheckinDateBetween(user.getId(), c.getId(), start, today);
        boolean completedNow = count == c.getTargetCount();
        int points = 0;
        if (completedNow) {
            points = c.getPoints();
            ci.setPoints(points);
            checkins.saveAndFlush(ci);
        }
        AwardView award = play.award(user, points, "Challenge: " + c.getTitle());
        ChallengeView view = new ChallengeView(c.getId(), c.getTitle(), c.getDescription(), c.getKind().name(),
                c.getTargetCount(), c.getPoints(), c.isRequiresPhoto(), (int) count, count >= c.getTargetCount(),
                true, start, periodEnd(c, today));
        return new CheckinResult(ci.getId(), view, completedNow, points, photoUrl, award);
    }

    // ---------- helpers ----------

    static LocalDate periodStart(Challenge c, LocalDate today) {
        return c.getKind() == ChallengeKind.DAILY ? today : PlayService.weekStart(today);
    }

    static LocalDate periodEnd(Challenge c, LocalDate today) {
        return c.getKind() == ChallengeKind.DAILY ? today : PlayService.weekStart(today).plusDays(6);
    }

    private static ChallengeView view(Challenge c, List<ChallengeCheckin> mine, LocalDate today) {
        LocalDate start = periodStart(c, today);
        int progress = 0;
        boolean checkedToday = false;
        for (ChallengeCheckin ci : mine) {
            if (!ci.getChallenge().getId().equals(c.getId())) {
                continue;
            }
            if (!ci.getCheckinDate().isBefore(start) && !ci.getCheckinDate().isAfter(today)) {
                progress++;
            }
            if (ci.getCheckinDate().equals(today)) {
                checkedToday = true;
            }
        }
        return new ChallengeView(c.getId(), c.getTitle(), c.getDescription(), c.getKind().name(), c.getTargetCount(),
                c.getPoints(), c.isRequiresPhoto(), progress, progress >= c.getTargetCount(), checkedToday, start,
                periodEnd(c, today));
    }
}
