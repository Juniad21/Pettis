// Compares a found pet's photo with lost reports, and lets the owner answer.
// Feature: Lost and Found, Pet Face Match.
// FLOW: photo -> TraitService (Gemini reads species, colours, pattern) -> MatchScoringService compares with the open lost
//       reports -> best 5. "Notify the owner" -> table pet_match_candidates -> the owner confirms or dismisses.
package com.pettis.lostfound.match;

import com.pettis.auth.model.User;
import com.pettis.common.exception.ApiException;
import com.pettis.common.exception.CareFieldException;
import com.pettis.common.external.PhotoStorageService;
import com.pettis.common.notifications.NotificationCenter;
import com.pettis.common.ratelimit.PetMatchRateLimiter;
import com.pettis.common.ratelimit.PetMatchRateLimiter.Action;
import com.pettis.common.storage.ImageBytes;
import com.pettis.common.storage.UploadUrls;
import com.pettis.lostfound.match.MatchScoringService.MatchScore;
import com.pettis.lostfound.match.PetMatchCandidate.Status;
import com.pettis.lostfound.match.PetMatchDtos.*;
import com.pettis.lostfound.match.PetTraitProfile.AnalyzedBy;
import com.pettis.lostfound.match.PetTraitProfile.SourceType;
import com.pettis.lostfound.model.PetReport;
import com.pettis.lostfound.model.PetReportStatus;
import com.pettis.lostfound.model.PetReportType;
import com.pettis.lostfound.repository.PetReportRepository;
import com.pettis.lostfound.service.PetReportService;
import com.pettis.messaging.dto.MessagingDtos.SendMessageRequest;
import com.pettis.messaging.dto.MessagingDtos.StartConversationRequest;
import com.pettis.messaging.service.MessagingService;
import com.pettis.notifications.model.NotificationType;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Finder and owner never see each other's contact details here. They can only talk in the app's own direct messages,
 * and only after the owner confirmed. Each repository call is its own short transaction, because the AI, the photo
 * upload and the phone push in between can take seconds.
 */
@Service
public class PetMatchService {

    private static final Logger log = LoggerFactory.getLogger(PetMatchService.class);

    static final int MAX_POSTS = 200;
    // MODIFY: how many matches are shown. The lowest score that counts is CUTOFF in MatchScoringService.
    static final int MAX_RESULTS = 5;
    static final int DEFAULT_PAGE_SIZE = 10;
    static final int MAX_PAGE_SIZE = 50;

    static final String NEED_DETAILS = "We could not read this photo. Please choose the animal and its colours yourself,"
            + " then search again.";
    static final String USED_DETAILS = "We could not read this photo, so we searched with the details you chose.";

    private final PetReportRepository reports;
    private final LostPostReadRepository lostPosts;
    private final PetTraitProfileRepository profiles;
    private final PetMatchCandidateRepository candidates;
    private final TraitService traits;
    private final MatchScoringService scoring;
    private final PhotoStorageService photos;
    private final PetMatchRateLimiter limiter;
    private final NotificationCenter notifications;
    private final MessagingService messaging;

    public PetMatchService(PetReportRepository reports, LostPostReadRepository lostPosts,
                           PetTraitProfileRepository profiles, PetMatchCandidateRepository candidates,
                           TraitService traits, MatchScoringService scoring, PhotoStorageService photos,
                           PetMatchRateLimiter limiter, NotificationCenter notifications, MessagingService messaging) {
        this.reports = reports;
        this.lostPosts = lostPosts;
        this.profiles = profiles;
        this.candidates = candidates;
        this.traits = traits;
        this.scoring = scoring;
        this.photos = photos;
        this.limiter = limiter;
        this.notifications = notifications;
        this.messaging = messaging;
    }

    // ---------- finder ----------

    /** The best open lost reports for one photo. */
    public MatchResponse match(User user, MatchForm form) {
        byte[] photo = readPhoto(form.photo());
        PetTraits.Species species = choice(PetTraits.Species.class, form.speciesHint(), "speciesHint");
        PetTraits.Pattern pattern = choice(PetTraits.Pattern.class, form.pattern(), "pattern");
        List<PetTraits.Color> colors = colors(form.colors());
        Double lat = coordinate(form.latitude(), 90, "latitude");
        Double lng = coordinate(form.longitude(), 180, "longitude");
        if ((lat == null) != (lng == null)) {
            throw new CareFieldException(lat == null ? "latitude" : "longitude", "Give both latitude and longitude");
        }
        String area = area(form.area());
        limiter.check(Action.PHOTO_SEARCH, user.getId()); // last, so a refused request uses no quota

        String photoUrl = photos.store(form.photo());
        Optional<PetTraits> seen = traits.analyze(photo, ImageBytes.sniff(photo));
        PetTraits found;
        if (seen.isPresent()) {
            found = species == null ? seen.get() : seen.get().withSpecies(species);
        } else if (species == null || colors.isEmpty()) {
            return new MatchResponse(AnalysisMode.TEXT_ONLY, NEED_DETAILS, photoUrl, List.of());
        } else {
            found = new PetTraits(species, null, colors, pattern, null, null, null, false, null,
                    LostPostText.TEXT_CONFIDENCE);
        }
        traits.saveFoundUpload(user, photoUrl, found, seen.isPresent() ? AnalyzedBy.AI : AnalyzedBy.TEXT_FALLBACK,
                area, lat, lng);

        // The species is a hard rule, so it is checked first: no AI call is spent on another animal
        List<PetReport> posts = lostPosts.findNewestOfOthers(PetReportType.MISSING, PetReportStatus.OPEN, user.getId(),
                        PageRequest.of(0, MAX_POSTS)).stream()
                .filter(p -> LostPostText.species(p.getSpecies()) == found.species()).toList();
        Map<Long, PetTraits> lostTraits = traits.traitsForLostPosts(posts);
        List<MatchCard> cards = new ArrayList<>();
        for (PetReport p : posts) {
            PetTraits lost = lostTraits.get(p.getId());
            scoring.score(found, lost, distanceKm(lat, lng, p)).filter(MatchScore::isMatch)
                    .ifPresent(s -> cards.add(new MatchCard(p.getId(), petName(p), UploadUrls.current(p.getPhotoUrl()),
                            lost.species(), LostPostText.approxArea(p.getLocationText()), p.getCreatedAt(), s.score(),
                            s.label(), s.reasons())));
        }
        return new MatchResponse(seen.isPresent() ? AnalysisMode.AI : AnalysisMode.TEXT_ONLY,
                seen.isPresent() ? null : USED_DETAILS, photoUrl, best(cards));
    }

    /** "This might be my find": saves the match and tells the owner. Sending the same one again changes nothing. */
    public NotifyResponse notifyOwner(User finder, Long lostPostId, NotifyRequest req) {
        PetReport post = reports.findByIdWithReporter(lostPostId)
                .filter(r -> r.getType() == PetReportType.MISSING && r.getStatus() == PetReportStatus.OPEN)
                .orElseThrow(() -> ApiException.notFound("Lost pet report not found"));
        User owner = post.getReporter();
        if (owner.getId().equals(finder.getId())) {
            throw ApiException.badRequest("This is your own report");
        }
        String photoUrl = req.photoUrl().trim();
        Optional<PetMatchCandidate> sent = candidates.findSent(lostPostId, finder.getId(), photoUrl);
        if (sent.isPresent()) {
            return new NotifyResponse(sent.get().getId(), sent.get().getStatus(), true);
        }
        // Only a photo this user searched with, and a score worked out here: the owner must be able to trust both
        PetTraitProfile upload = profiles.findOwnUpload(SourceType.FOUND_UPLOAD, finder.getId(), photoUrl).stream()
                .findFirst().orElseThrow(() -> new CareFieldException("photoUrl", "Search with this photo first"));
        MatchScore score = scoring.score(upload.traits(), traits.traitsForLostPost(post),
                        distanceKm(upload.getLatitude(), upload.getLongitude(), post)).filter(MatchScore::isMatch)
                .orElseThrow(() -> ApiException.badRequest("This photo is not a possible match for this pet"));
        limiter.check(Action.NOTIFY_OWNER, finder.getId());

        String area = area(req.area());
        PetMatchCandidate c = new PetMatchCandidate();
        c.setLostPostId(lostPostId);
        c.setFinder(finder);
        c.setFinderPhotoUrl(photoUrl);
        c.setScore(score.score());
        c.setReasons(String.join("\n", score.reasons()));
        c.setFinderNote(req.finderNote() == null || req.finderNote().isBlank() ? null : req.finderNote().trim());
        c.setApproxArea(area != null ? area : upload.getApproxArea());
        try {
            c = candidates.saveAndFlush(c);
        } catch (DataIntegrityViolationException e) {
            // a double click: the first one was saved a moment ago and already told the owner
            PetMatchCandidate first = candidates.findSent(lostPostId, finder.getId(), photoUrl).orElseThrow(() -> e);
            return new NotifyResponse(first.getId(), first.getStatus(), true);
        }
        tell(owner, NotificationType.PET_MATCH_FOUND, "Someone may have found a pet that looks like " + petName(post),
                "Open your possible matches to compare the photos.", "/lost-found/match/mine");
        return new NotifyResponse(c.getId(), c.getStatus(), false);
    }

    // ---------- owner ----------

    /** Matches sent for the caller's own lost reports, newest first. lostPostId (optional) keeps only one report. */
    public CandidatePage mine(User owner, Long lostPostId, Integer page, Integer size) {
        int p = page == null ? 0 : Math.max(0, page);
        int n = size == null ? DEFAULT_PAGE_SIZE : Math.max(1, Math.min(MAX_PAGE_SIZE, size));
        Page<PetMatchCandidate> found;
        if (lostPostId == null) {
            found = candidates.findForOwner(owner.getId(), PageRequest.of(p, n));
        } else {
            requireOwnPost(owner, lostPostId);
            found = candidates.findForPost(lostPostId, PageRequest.of(p, n));
        }
        Map<Long, PetReport> posts = reports
                .findAllById(found.getContent().stream().map(PetMatchCandidate::getLostPostId).distinct().toList())
                .stream().collect(Collectors.toMap(PetReport::getId, r -> r));
        List<CandidateView> items = found.getContent().stream().filter(c -> posts.containsKey(c.getLostPostId()))
                .map(c -> toView(c, posts.get(c.getLostPostId()))).toList();
        return new CandidatePage(items, p, n, found.getTotalElements(), found.getTotalPages(),
                candidates.countForOwner(owner.getId(), Status.NEW));
    }

    /**
     * "Yes, that is my pet": tells the finder and opens the app's direct chat between the two. The owner's first
     * message is sent for them, because a chat without messages is not shown to the other person. Confirming again
     * only returns the chat.
     */
    public CandidateAnswer confirm(User owner, Long candidateId) {
        PetMatchCandidate c = requireOwnCandidate(owner, candidateId);
        PetReport post = requireOwnPost(owner, c.getLostPostId());
        User finder = c.getFinder();
        boolean first = c.getStatus() != Status.CONFIRMED;
        if (first) {
            c.setStatus(Status.CONFIRMED);
            candidates.saveAndFlush(c);
        }
        Long chat = null;
        try {
            chat = messaging.startConversation(owner, new StartConversationRequest(finder.getId())).id();
            if (first) {
                messaging.send(owner, chat, new SendMessageRequest("Hello! I saw your photo on Pettis and I think you"
                        + " found my pet (" + petName(post) + "). Can we arrange to meet?"));
            }
        } catch (RuntimeException e) {
            log.warn("Chat for match {} is not ready: {}", candidateId, e.getClass().getSimpleName());
        }
        if (first) {
            tell(finder, NotificationType.PET_MATCH_UPDATE, "The owner says you found " + petName(post),
                    "Thank you! Open the chat to arrange the reunion.",
                    chat == null ? "/lost-found/" + post.getId() : "/communities/messages?c=" + chat);
        }
        return new CandidateAnswer(toView(c, post), chat);
    }

    /** "Not my pet". The finder is not told. */
    public CandidateAnswer dismiss(User owner, Long candidateId) {
        PetMatchCandidate c = requireOwnCandidate(owner, candidateId);
        PetReport post = requireOwnPost(owner, c.getLostPostId());
        if (c.getStatus() == Status.CONFIRMED) {
            throw new ApiException(HttpStatus.CONFLICT, "You already confirmed this match");
        }
        if (c.getStatus() == Status.NEW) {
            c.setStatus(Status.DISMISSED);
            candidates.saveAndFlush(c);
        }
        return new CandidateAnswer(toView(c, post), null);
    }

    /** The other way round: recent photos from finders that look like the caller's own lost pet. */
    public MatchResponse forPost(User owner, Long lostPostId) {
        PetReport post = requireOwnPost(owner, lostPostId);
        PetTraits lost = traits.traitsForLostPost(post);
        List<MatchCard> cards = new ArrayList<>();
        for (PetTraitProfile u : profiles.findUploadsOfOthers(SourceType.FOUND_UPLOAD, lost.species(), owner.getId(),
                PageRequest.of(0, MAX_POSTS))) {
            scoring.score(u.traits(), lost, distanceKm(u.getLatitude(), u.getLongitude(), post))
                    .filter(MatchScore::isMatch)
                    .ifPresent(s -> cards.add(new MatchCard(post.getId(), petName(post),
                            UploadUrls.current(u.getPhotoUrl()), u.getSpecies(),
                            u.getApproxArea() == null ? "Not given" : u.getApproxArea(), u.getCreatedAt(), s.score(),
                            s.label(), s.reasons())));
        }
        boolean ai = profiles.findBySourceTypeAndSourceId(SourceType.LOST_POST, post.getId())
                .map(p -> p.getAnalyzedBy() == AnalyzedBy.AI).orElse(false);
        return new MatchResponse(ai ? AnalysisMode.AI : AnalysisMode.TEXT_ONLY, null,
                UploadUrls.current(post.getPhotoUrl()), best(cards));
    }

    // ---------- helpers ----------

    // ===== IMPORTANT: ownership checks, return 404 for other users =====
    private PetReport requireOwnPost(User owner, Long id) {
        return reports.findByIdAndReporter(id, owner).filter(r -> r.getType() == PetReportType.MISSING)
                .orElseThrow(() -> ApiException.notFound("Lost pet report not found"));
    }

    private PetMatchCandidate requireOwnCandidate(User owner, Long id) {
        return candidates.findOwn(id, owner.getId()).orElseThrow(() -> ApiException.notFound("Match not found"));
    }

    private void tell(User user, NotificationType type, String title, String body, String link) {
        try {
            notifications.alert(user, type, title, body, link, null, "mag,paw_prints");
        } catch (RuntimeException e) {
            log.warn("Match notification skipped: {}", e.getClass().getSimpleName());
        }
    }

    private static List<MatchCard> best(List<MatchCard> cards) {
        return cards.stream().sorted(Comparator.comparingInt(MatchCard::score).reversed()).limit(MAX_RESULTS).toList();
    }

    private static CandidateView toView(PetMatchCandidate c, PetReport post) {
        List<String> reasons = c.getReasons() == null || c.getReasons().isBlank() ? List.of()
                : List.of(c.getReasons().split("\n"));
        return new CandidateView(c.getId(), c.getLostPostId(), petName(post), UploadUrls.current(post.getPhotoUrl()),
                UploadUrls.current(c.getFinderPhotoUrl()), c.getScore(), MatchLabel.of(c.getScore()), reasons,
                c.getApproxArea(), c.getFinderNote(), c.getStatus(), c.getCreatedAt());
    }

    private static String petName(PetReport post) {
        return post.getPetName() == null || post.getPetName().isBlank()
                ? "a lost " + post.getSpecies().toLowerCase(Locale.ROOT) : post.getPetName().trim();
    }

    private static Double distanceKm(Double lat, Double lng, PetReport post) {
        return lat == null || lng == null || !post.hasCoordinates() ? null
                : PetReportService.haversineKm(lat, lng, post.getLatitude(), post.getLongitude());
    }

    private static byte[] readPhoto(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new CareFieldException("photo", "Please choose a photo");
        }
        if (file.getSize() > PhotoStorageService.MAX_BYTES) {
            throw new CareFieldException(HttpStatus.PAYLOAD_TOO_LARGE, Map.of("photo", PhotoStorageService.TOO_LARGE));
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new CareFieldException("photo", "Could not read this photo. Please try another one.");
        }
        if (ImageBytes.sniff(bytes) == null) {
            throw new CareFieldException("photo", PhotoStorageService.WRONG_TYPE);
        }
        return bytes;
    }

    /** Null when the field was left empty, a field error for an unknown value. */
    private static <E extends Enum<E>> E choice(Class<E> type, String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        E found = PetTraits.parse(type, value, null);
        if (found == null) {
            throw new CareFieldException(field, "Please choose one of the options");
        }
        return found;
    }

    private static List<PetTraits.Color> colors(List<String> values) {
        List<PetTraits.Color> out = new ArrayList<>();
        for (String value : values == null ? List.<String>of() : values) {
            PetTraits.Color color = choice(PetTraits.Color.class, value, "colors");
            if (color != null && !out.contains(color)) {
                out.add(color);
            }
        }
        if (out.size() > PetTraits.MAX_COLORS) {
            throw new CareFieldException("colors", "Choose at most " + PetTraits.MAX_COLORS + " colours");
        }
        return out;
    }

    /** Rounded to two decimals (about 1 km): enough for the score, and no exact position is kept. */
    private static Double coordinate(String value, int limit, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        double d;
        try {
            d = Double.parseDouble(value.trim());
        } catch (NumberFormatException e) {
            throw new CareFieldException(field, "This must be a number");
        }
        if (!Double.isFinite(d) || Math.abs(d) > limit) {
            throw new CareFieldException(field, "This must be between -" + limit + " and " + limit);
        }
        return Math.round(d * 100) / 100.0;
    }

    private static String area(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        if (text.trim().length() > 100) {
            throw new CareFieldException("area", "Area must be at most 100 characters");
        }
        return LostPostText.approxArea(text); // a house or road number typed by mistake is left out
    }
}
