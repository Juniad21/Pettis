// Consultations; only the owner and the vet can open them.
// Feature: Tele-Vet.
// FLOW: ConsultationController -> a method here -> repositories -> toView or toMessage -> JSON.
// Status: REQUESTED -> ACCEPTED or DECLINED, ACCEPTED -> COMPLETED. The owner can cancel before it is completed.
package com.pettis.televet.service;

import com.pettis.auth.model.User;
import com.pettis.common.config.AppProperties;
import com.pettis.common.config.PublicLinks;
import com.pettis.common.exception.ApiException;
import com.pettis.common.exception.CareFieldException;
import com.pettis.common.exception.UploadFieldException;
import com.pettis.common.external.PhotoStorageService;
import com.pettis.common.notifications.NotificationCenter;
import com.pettis.common.ratelimit.CareRateLimiter;
import com.pettis.common.ratelimit.CareRateLimiter.Action;
import com.pettis.common.storage.UploadUrls;
import com.pettis.healthrecords.repository.HealthRecordRepository;
import com.pettis.notifications.model.NotificationType;
import com.pettis.petid.dto.PetDtos.PhotoResponse;
import com.pettis.petid.model.Pet;
import com.pettis.petid.repository.PetRepository;
import com.pettis.televet.dto.ConsultationDtos.*;
import com.pettis.televet.model.Consultation;
import com.pettis.televet.model.ConsultationMessage;
import com.pettis.televet.model.ConsultationRating;
import com.pettis.televet.model.ConsultationStatus;
import com.pettis.televet.model.VetProfile;
import com.pettis.televet.repository.ConsultationMessageRepository;
import com.pettis.televet.repository.ConsultationRatingRepository;
import com.pettis.televet.repository.ConsultationRepository;
import com.pettis.televet.repository.VetProfileRepository;
import com.pettis.vaccinations.repository.VaccinationRepository;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Tele-Vet consultations (Module 3): an owner asks a vet about one of their pets, the vet accepts or declines, they
 * chat (REST polling) while ACCEPTED, the vet completes it with written advice, and the owner may rate it once.
 * <p>
 * A consultation is visible only to its owner and its vet; to anyone else it is a 404. Role checks happen here.
 * Notifications go through NotificationCenter inside try/catch, so a notification problem never blocks the action.
 * Rate limits are checked last, after every other check.
 */
@Service
public class ConsultationService {

    private static final Logger log = LoggerFactory.getLogger(ConsultationService.class);

    public static final String NOT_FOUND = "Consultation not found";
    // MODIFY: the limits
    public static final int MAX_OPEN_PER_VET = 3;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 50;
    public static final int MESSAGE_BATCH = 200;
    public static final Set<ConsultationStatus> OPEN = EnumSet.of(ConsultationStatus.REQUESTED,
            ConsultationStatus.ACCEPTED);
    private static final Set<String> IMAGE_TYPES = Set.of("image/jpeg", "image/png", "image/webp");

    private final ConsultationRepository consultations;
    private final ConsultationMessageRepository messages;
    private final ConsultationRatingRepository ratings;
    private final VetProfileRepository vetProfiles;
    private final PetRepository pets;
    private final HealthRecordRepository healthRecords;
    private final VaccinationRepository vaccinations;
    private final NotificationCenter notifications;
    private final PhotoStorageService photos;
    private final CareRateLimiter limiter;
    private final AppProperties props;

    public ConsultationService(ConsultationRepository consultations, ConsultationMessageRepository messages,
                               ConsultationRatingRepository ratings, VetProfileRepository vetProfiles,
                               PetRepository pets, HealthRecordRepository healthRecords,
                               VaccinationRepository vaccinations, NotificationCenter notifications,
                               PhotoStorageService photos, CareRateLimiter limiter, AppProperties props) {
        this.consultations = consultations;
        this.messages = messages;
        this.ratings = ratings;
        this.vetProfiles = vetProfiles;
        this.pets = pets;
        this.healthRecords = healthRecords;
        this.vaccinations = vaccinations;
        this.notifications = notifications;
        this.photos = photos;
        this.limiter = limiter;
        this.props = props;
    }

    // ---------- owner: request, cancel, rate ----------

    @Transactional
    public ConsultationView create(User user, CreateConsultationRequest req) {
        if (user.isVet()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Vet accounts cannot request consultations");
        }
        if (req == null) {
            throw ApiException.badRequest("Request body is required");
        }
        Map<String, String> problems = new LinkedHashMap<>();
        if (req.vetId() == null) {
            problems.put("vetId", "Please choose a vet");
        }
        if (req.petId() == null) {
            problems.put("petId", "Please choose one of your pets");
        }
        String concern = VetProfileService.trim(req.concern());
        if (concern == null || concern.length() < 10) {
            problems.put("concern", "Describe the concern in at least 10 characters");
        } else if (concern.length() > 1000) {
            problems.put("concern", "Concern must be at most 1000 characters");
        }
        // MODIFY: validation of a new field is one more "if" with problems.put("inputName", "message")
        if (req.preferredTime() != null && !req.preferredTime().isAfter(Instant.now())) {
            problems.put("preferredTime", "Preferred time must be in the future");
        }
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }
        // The form is fine: load the pet and the vet, check the vet's availability and the limits
        Pet pet = pets.findByIdAndOwner(req.petId(), user).orElseThrow(() -> ApiException.notFound("Pet not found"));
        VetProfile vetProfile = vetProfiles.findByUserIdWithUser(req.vetId())
                .orElseThrow(() -> ApiException.notFound(VetProfileService.VET_NOT_FOUND));
        User vet = vetProfile.getUser();
        if (!vet.isVet()) {
            throw ApiException.notFound(VetProfileService.VET_NOT_FOUND);
        }
        if (!vetProfile.isAvailable()) {
            throw new CareFieldException("vetId", "This vet is not taking new consultations right now");
        }
        if (consultations.countByOwnerAndVetAndStatusIn(user, vet, OPEN) >= MAX_OPEN_PER_VET) {
            throw new ApiException(HttpStatus.CONFLICT, "You already have " + MAX_OPEN_PER_VET
                    + " open consultations with this vet. Wait for one to finish first.");
        }
        limiter.check(Action.CONSULTATION_REQUEST, user.getId());

        // Save the row, then tell the vet. MODIFY: a new value is one more setter here, e.g. c.setUrgent(...).
        Consultation c = new Consultation();
        c.setOwner(user);
        c.setVet(vet);
        c.setPet(pet);
        c.setConcern(concern);
        c.setPreferredTime(req.preferredTime());
        c.setStatus(ConsultationStatus.REQUESTED);
        c = consultations.saveAndFlush(c);

        Long id = c.getId();
        String body = VetProfileService.firstName(user.getFullName()) + " asked about " + pet.getName() + ": "
                + NotificationCenter.clip(concern, 160);
        notifySafely(() -> notifications.notify(vet, NotificationType.CONSULTATION_REQUEST,
                "New consultation request", body, link(id)));
        return toView(c, user);
    }

    @Transactional
    public ConsultationView cancel(User user, Long id) {
        Consultation c = loadForParticipant(user, id);
        if (!isOwner(c, user)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the pet owner can cancel a consultation");
        }
        if (!OPEN.contains(c.getStatus())) {
            throw ApiException.badRequest("Only requested or accepted consultations can be cancelled");
        }
        c.setStatus(ConsultationStatus.CANCELLED);
        c = consultations.saveAndFlush(c);
        Consultation saved = c;
        notifySafely(() -> notifications.notify(saved.getVet(), NotificationType.CONSULTATION_UPDATE,
                "Consultation cancelled", VetProfileService.firstName(saved.getOwner().getFullName())
                        + " cancelled the consultation about " + saved.getPet().getName(), link(saved.getId())));
        return toView(c, user);
    }

    @Transactional
    public ConsultationView rate(User user, Long id, RatingRequest req) {
        Consultation c = loadForParticipant(user, id);
        if (!isOwner(c, user)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the pet owner can rate a consultation");
        }
        if (c.getStatus() != ConsultationStatus.COMPLETED) {
            throw ApiException.badRequest("You can rate a consultation once it is completed");
        }
        if (req == null) {
            throw ApiException.badRequest("Request body is required");
        }
        Map<String, String> problems = new LinkedHashMap<>();
        if (req.stars() == null || req.stars() < 1 || req.stars() > 5) {
            problems.put("stars", "Choose between 1 and 5 stars");
        }
        String review = VetProfileService.trim(req.review());
        if (review != null && review.length() > 500) {
            problems.put("review", "Review must be at most 500 characters");
        }
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }
        if (ratings.existsByConsultationId(c.getId())) {
            throw new ApiException(HttpStatus.CONFLICT, "You have already rated this consultation");
        }
        ConsultationRating r = new ConsultationRating();
        r.setConsultation(c);
        r.setVet(c.getVet());
        r.setOwner(user);
        r.setStars(req.stars());
        r.setReview(review);
        try {
            ratings.saveAndFlush(r);
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT, "You have already rated this consultation");
        }
        vetProfiles.findByUser(c.getVet()).ifPresent(v -> {
            Double avg = ratings.averageForVet(c.getVet());
            v.setAverageRating(avg == null ? 0 : avg);
            v.setRatingCount((int) ratings.countByVet(c.getVet()));
            vetProfiles.saveAndFlush(v);
        });
        return toView(c, user);
    }

    // ---------- vet: accept, decline, complete, meeting link, pet file ----------

    // Every action has the same steps: load (checks who may do it), check the status, change it, save, notify, toView.
    // MODIFY: a new action follows them too:
    //   @Transactional
    //   public ConsultationView reopen(User user, Long id) {
    //       Consultation c = loadForVet(user, id);
    //       if (c.getStatus() != ConsultationStatus.COMPLETED) {
    //           throw ApiException.badRequest("Only a completed consultation can be reopened");
    //       }
    //       c.setStatus(ConsultationStatus.ACCEPTED);
    //       return toView(consultations.saveAndFlush(c), user);
    //   }
    @Transactional
    public ConsultationView accept(User user, Long id) {
        Consultation c = loadForVet(user, id);
        if (c.getStatus() != ConsultationStatus.REQUESTED) {
            throw ApiException.badRequest("Only a requested consultation can be accepted");
        }
        c.setStatus(ConsultationStatus.ACCEPTED);
        c = consultations.saveAndFlush(c);
        notifyOwner(c, "Consultation accepted", drName(c.getVet())
                + " accepted your consultation about " + c.getPet().getName() + ". You can chat now.");
        return toView(c, user);
    }

    @Transactional
    public ConsultationView decline(User user, Long id, DeclineRequest req) {
        Consultation c = loadForVet(user, id);
        if (c.getStatus() != ConsultationStatus.REQUESTED) {
            throw ApiException.badRequest("Only a requested consultation can be declined");
        }
        String note = req == null ? null : VetProfileService.trim(req.vetNote());
        if (note != null && note.length() > 300) {
            throw new CareFieldException("vetNote", "Reason must be at most 300 characters");
        }
        c.setStatus(ConsultationStatus.DECLINED);
        c.setVetNote(note);
        c = consultations.saveAndFlush(c);
        notifyOwner(c, "Consultation declined", drName(c.getVet())
                + " declined your consultation about " + c.getPet().getName()
                + (note == null ? "." : ": " + note));
        return toView(c, user);
    }

    @Transactional
    public ConsultationView complete(User user, Long id, CompleteRequest req) {
        Consultation c = loadForVet(user, id);
        if (c.getStatus() != ConsultationStatus.ACCEPTED) {
            throw ApiException.badRequest("Only an accepted consultation can be completed");
        }
        if (req == null) {
            throw ApiException.badRequest("Request body is required");
        }
        Map<String, String> problems = new LinkedHashMap<>();
        String advice = VetProfileService.trim(req.advice());
        if (advice == null || advice.length() < 10) {
            problems.put("advice", "Write your advice in at least 10 characters");
        } else if (advice.length() > 4000) {
            problems.put("advice", "Advice must be at most 4000 characters");
        }
        if (req.followUpDate() != null && req.followUpDate().isBefore(LocalDate.now())) {
            problems.put("followUpDate", "Follow-up date cannot be in the past");
        }
        String meeting = VetProfileService.trim(req.meetingLink());
        String linkProblem = meetingLinkProblem(meeting);
        if (linkProblem != null) {
            problems.put("meetingLink", linkProblem);
        }
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }
        c.setStatus(ConsultationStatus.COMPLETED);
        c.setAdvice(advice);
        c.setFollowUpDate(req.followUpDate());
        if (meeting != null) {
            c.setMeetingLink(meeting);
        }
        c.setCompletedAt(Instant.now());
        c = consultations.saveAndFlush(c);
        notifyOwner(c, "Consultation completed", drName(c.getVet())
                + " shared written advice for " + c.getPet().getName() + ". You can rate the consultation now.");
        return toView(c, user);
    }

    @Transactional
    public ConsultationView setMeetingLink(User user, Long id, MeetingLinkRequest req) {
        Consultation c = loadForVet(user, id);
        if (c.getStatus() != ConsultationStatus.ACCEPTED) {
            throw ApiException.badRequest("A meeting link can only be set while the consultation is accepted");
        }
        String meeting = req == null ? null : VetProfileService.trim(req.meetingLink());
        String problem = meetingLinkProblem(meeting);
        if (problem != null) {
            throw new CareFieldException("meetingLink", problem);
        }
        c.setMeetingLink(meeting);
        c = consultations.saveAndFlush(c);
        if (meeting != null) {
            notifyOwner(c, "Video call link added", drName(c.getVet())
                    + " added a meeting link for the consultation about " + c.getPet().getName() + ".");
        }
        return toView(c, user);
    }

    /** Read-only health file of the consultation's pet, for its vet while ACCEPTED or COMPLETED. */
    @Transactional(readOnly = true)
    public PetFile petFile(User user, Long id) {
        Consultation c = loadForVet(user, id);
        if (c.getStatus() != ConsultationStatus.ACCEPTED && c.getStatus() != ConsultationStatus.COMPLETED) {
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "The pet health file is available once the consultation is accepted");
        }
        Pet pet = c.getPet();
        List<HealthItem> records = healthRecords.findForOwnerAndPet(c.getOwner(), pet.getId()).stream()
                .map(r -> new HealthItem(r.getId(), r.getType() == null ? null : r.getType().name(), r.getTitle(),
                        r.getRecordDate(), r.getDetails(), r.getSeverity() == null ? null : r.getSeverity().name(),
                        r.getVetName(), r.getClinicName(), r.getDiagnosis(), r.getTreatment(), r.getMedication(),
                        r.getFollowUpDate()))
                .toList();
        List<VaccineItem> vaccines = vaccinations.findForOwnerAndPet(c.getOwner(), pet.getId()).stream()
                .map(v -> new VaccineItem(v.getId(), v.getVaccineName(), v.getVaccinatedOn(), v.getNextDueOn(),
                        v.getNotes()))
                .toList();
        return new PetFile(petBrief(pet), pet.getCareNotes(), records, vaccines);
    }

    // ---------- both sides: list, detail, chat ----------

    @Transactional(readOnly = true)
    public ConsultationPage list(User user, String status, Integer page, Integer size) {
        Map<String, String> problems = new LinkedHashMap<>();
        int p = page == null ? 0 : page;
        int n = size == null ? DEFAULT_SIZE : size;
        if (p < 0) {
            problems.put("page", "Page must be 0 or more");
        }
        if (n < 1 || n > MAX_SIZE) {
            problems.put("size", "Size must be between 1 and " + MAX_SIZE);
        }
        ConsultationStatus st = null;
        if (status != null && !status.isBlank() && !status.equalsIgnoreCase("ALL")) {
            try {
                st = ConsultationStatus.valueOf(status.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                problems.put("status", "Unknown status");
            }
        }
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }
        PageRequest pr = PageRequest.of(p, n);
        boolean vet = user.isVet();
        Page<Consultation> found;
        if (vet) {
            found = st == null ? consultations.findForVet(user, pr) : consultations.findForVetAndStatus(user, st, pr);
        } else {
            found = st == null ? consultations.findForOwner(user, pr)
                    : consultations.findForOwnerAndStatus(user, st, pr);
        }
        Map<Long, Long> unread = unreadCounts(found.getContent().stream().map(Consultation::getId).toList(), user);
        List<ConsultationSummary> items = found.getContent().stream().map(c -> {
            User other = vet ? c.getOwner() : c.getVet();
            return new ConsultationSummary(c.getId(), c.getStatus().name(), c.getPet().getId(), c.getPet().getName(),
                    UploadUrls.current(c.getPet().getPhotoUrl()), other.getId(), other.getFullName(),
                    NotificationCenter.clip(c.getConcern(), 140), c.getPreferredTime(), c.getCreatedAt(),
                    c.getUpdatedAt(), unread.getOrDefault(c.getId(), 0L));
        }).toList();
        return new ConsultationPage(items, p, n, found.getTotalElements(), found.getTotalPages());
    }

    @Transactional(readOnly = true)
    public ConsultationView get(User user, Long id) {
        return toView(loadForParticipant(user, id), user);
    }

    // Patient communication: the browser asks every 5 seconds for messages newer than the last one it has
    @Transactional(readOnly = true)
    public List<MessageView> messages(User user, Long id, Long afterId) {
        Consultation c = loadForParticipant(user, id);
        long after = afterId == null || afterId < 0 ? 0 : afterId;
        return messages.findAfter(c.getId(), after, PageRequest.of(0, MESSAGE_BATCH)).stream()
                .map(m -> toMessage(m, user))
                .toList();
    }

    // Patient communication: check who, chat open and the text, then save the message and notify the other person
    @Transactional
    public MessageView send(User user, Long id, SendMessageRequest req) {
        Consultation c = loadForParticipant(user, id);
        requireChatOpen(c);
        if (req == null) {
            throw ApiException.badRequest("Request body is required");
        }
        String body = req.body() == null ? "" : req.body().trim();
        String imageUrl = VetProfileService.trim(req.imageUrl());
        Map<String, String> problems = new LinkedHashMap<>();
        // MODIFY: the length limit is here, in ConsultationMessage.body and in MAX_LEN of ConsultationChat.js
        if (body.length() > 1000) {
            problems.put("body", "Message must be at most 1000 characters");
        }
        if (imageUrl != null && (imageUrl.length() > 600 || !isUploadedImageUrl(imageUrl))) {
            problems.put("imageUrl", "Attach a photo through the upload button");
        }
        if (body.isEmpty() && imageUrl == null) {
            problems.put("body", "Write a message or attach a photo");
        }
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }
        limiter.check(Action.CONSULTATION_MESSAGE, user.getId());

        ConsultationMessage m = new ConsultationMessage();
        m.setConsultation(c);
        m.setSender(user);
        m.setBody(body.isEmpty() ? null : body);
        m.setImageUrl(imageUrl);
        m = messages.saveAndFlush(m);

        // The sender has seen everything up to their own message; this save also moves the consultation up the list
        if (isOwner(c, user)) {
            c.setOwnerLastReadId(m.getId());
        } else {
            c.setVetLastReadId(m.getId());
        }
        consultations.saveAndFlush(c);

        User other = isOwner(c, user) ? c.getVet() : c.getOwner();
        String petName = c.getPet().getName();
        String preview = body.isEmpty() ? "Sent a photo" : NotificationCenter.clip(body, 160);
        String from = VetProfileService.firstName(user.getFullName());
        Long cid = c.getId();
        notifySafely(() -> notifications.notifyGrouped(other, NotificationType.CONSULTATION_MESSAGE,
                "consult:" + cid,
                count -> count == 1 ? "New message about " + petName : count + " new messages about " + petName,
                from + ": " + preview, link(cid)));
        return toMessage(m, user);
    }

    /** Uploads a chat photo and returns its URL; the client then sends it as imageUrl. */
    // No transaction: the upload can take a while and the consultation is fully fetched by findDetail
    public PhotoResponse uploadPhoto(User user, Long id, MultipartFile file) {
        Consultation c = loadForParticipant(user, id);
        requireChatOpen(c);
        // Cheap checks before the limiter, so a wrong file never uses up quota; PhotoStorageService checks again
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("Please choose a photo to upload");
        }
        String type = file.getContentType();
        if (type == null || !IMAGE_TYPES.contains(type.toLowerCase())) {
            throw new UploadFieldException(PhotoStorageService.WRONG_TYPE);
        }
        limiter.check(Action.CONSULTATION_PHOTO, user.getId());
        return new PhotoResponse(photos.store(file));
    }

    @Transactional
    public ReadResult markRead(User user, Long id) {
        Consultation c = loadForParticipant(user, id);
        Long max = messages.findMaxId(c.getId());
        long mid = max == null ? 0 : max;
        if (isOwner(c, user)) {
            consultations.setOwnerLastRead(c.getId(), mid);
        } else {
            consultations.setVetLastRead(c.getId(), mid);
        }
        notifySafely(() -> notifications.markGroupRead(user.getId(), "consult:" + c.getId()));
        return new ReadResult(mid);
    }

    // ---------- helpers ----------

    // ===== IMPORTANT: access check, only the owner and the vet, others get 404 =====
    /** The consultation if the caller is its owner or its vet; a 404 for anyone else. */
    private Consultation loadForParticipant(User user, Long id) {
        Consultation c = consultations.findDetail(id).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        if (!isOwner(c, user) && !isVet(c, user)) {
            throw ApiException.notFound(NOT_FOUND);
        }
        return c;
    }

    // ===== IMPORTANT: access check, only the vet of this consultation =====
    /** Vet accounts only (403), then the caller's own consultations only (404). */
    private Consultation loadForVet(User user, Long id) {
        VetProfileService.requireVet(user);
        Consultation c = consultations.findDetail(id).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        if (!isVet(c, user)) {
            throw ApiException.notFound(NOT_FOUND);
        }
        return c;
    }

    private static void requireChatOpen(Consultation c) {
        if (c.getStatus() != ConsultationStatus.ACCEPTED) {
            throw ApiException.badRequest("Chat is open only while the consultation is accepted");
        }
    }

    private static boolean isOwner(Consultation c, User user) {
        return c.getOwner().getId().equals(user.getId());
    }

    private static boolean isVet(Consultation c, User user) {
        return c.getVet().getId().equals(user.getId());
    }

    /** null when the link is empty (allowed) or a valid https URL. */
    static String meetingLinkProblem(String link) {
        if (link == null) {
            return null;
        }
        if (link.length() > 500) {
            return "Meeting link must be at most 500 characters";
        }
        if (!link.toLowerCase().startsWith("https://")) {
            return "Meeting link must start with https://";
        }
        try {
            URI uri = URI.create(link);
            if (uri.getHost() == null || uri.getHost().isBlank()) {
                return "Enter a valid meeting link";
            }
        } catch (IllegalArgumentException e) {
            return "Enter a valid meeting link";
        }
        return null;
    }

    /** Only URLs our own upload can produce: https (Cloudinary) or the backend's local /uploads fallback. */
    private boolean isUploadedImageUrl(String url) {
        return url.toLowerCase().startsWith("https://") || PublicLinks.isOwnUpload(props, url);
    }

    private Map<Long, Long> unreadCounts(List<Long> ids, User viewer) {
        Map<Long, Long> out = new HashMap<>();
        if (ids.isEmpty()) {
            return out;
        }
        for (Object[] row : messages.countUnread(ids, viewer.getId())) {
            out.put((Long) row[0], ((Number) row[1]).longValue());
        }
        return out;
    }

    // Entity -> response DTO, for the owner and the vet
    private ConsultationView toView(Consultation c, User viewer) {
        boolean owner = isOwner(c, viewer);
        VetProfile vp = vetProfiles.findByUser(c.getVet()).orElse(null);
        User vet = c.getVet();
        VetBrief vetBrief = new VetBrief(vet.getId(), vet.getFullName(), vp == null ? null : vp.getClinicName(),
                vp == null ? null : vp.getSpecialization(), vp != null && vp.isVerified());
        RatingView rating = ratings.findByConsultationId(c.getId())
                .map(r -> new RatingView(r.getStars(), r.getReview(), r.getCreatedAt()))
                .orElse(null);
        long unread = unreadCounts(List.of(c.getId()), viewer).getOrDefault(c.getId(), 0L);
        boolean canRate = owner && c.getStatus() == ConsultationStatus.COMPLETED && rating == null;
        return new ConsultationView(c.getId(), c.getStatus().name(), owner ? "OWNER" : "VET", petBrief(c.getPet()),
                new PersonBrief(c.getOwner().getId(), c.getOwner().getFullName()), vetBrief, c.getConcern(),
                c.getPreferredTime(), c.getVetNote(), c.getAdvice(), c.getFollowUpDate(), c.getMeetingLink(),
                c.getCreatedAt(), c.getUpdatedAt(), c.getCompletedAt(), unread, rating, canRate);
    }

    private static PetBrief petBrief(Pet p) {
        return new PetBrief(p.getId(), p.getName(), p.getSpecies(), p.getBreed(), p.getAgeYears(),
                UploadUrls.current(p.getPhotoUrl()));
    }

    private static MessageView toMessage(ConsultationMessage m, User viewer) {
        return new MessageView(m.getId(), m.getSender().getId(), m.getSender().getFullName(),
                m.getSender().getId().equals(viewer.getId()), m.getBody(), UploadUrls.current(m.getImageUrl()),
                m.getCreatedAt());
    }

    private void notifyOwner(Consultation c, String title, String body) {
        User owner = c.getOwner();
        Long id = c.getId();
        notifySafely(() -> notifications.notify(owner, NotificationType.CONSULTATION_UPDATE, title, body, link(id)));
    }

    private static String drName(User vet) {
        String name = vet.getFullName() == null ? "" : vet.getFullName().trim();
        String lower = name.toLowerCase();
        return lower.startsWith("dr.") || lower.startsWith("dr ") ? name : "Dr. " + name;
    }

    private static String link(Long id) {
        return "/consultations/" + id;
    }

    private static void notifySafely(Runnable r) {
        try {
            r.run();
        } catch (Exception e) {
            log.warn("Consultation notification failed: {}", e.getMessage());
        }
    }
}
