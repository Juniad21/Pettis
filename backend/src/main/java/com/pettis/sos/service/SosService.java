// SOS requests; only the owner can change them.
// Feature: Emergency SOS.
package com.pettis.sos.service;

import com.pettis.auth.model.User;
import com.pettis.common.config.AppProperties;
import com.pettis.common.config.PublicLinks;
import com.pettis.common.exception.ApiException;
import com.pettis.common.notifications.NotificationCenter;
import com.pettis.common.storage.UploadUrls;
import com.pettis.notifications.external.NotificationService;
import com.pettis.notifications.model.NotificationType;
import com.pettis.petid.model.Pet;
import com.pettis.petid.service.PetService;
import com.pettis.sos.dto.SosBoardDtos.SosOfferView;
import com.pettis.sos.dto.SosDtos.*;
import com.pettis.sos.model.SosAssistanceType;
import com.pettis.sos.model.SosOffer;
import com.pettis.sos.model.SosOfferStatus;
import com.pettis.sos.model.SosRequest;
import com.pettis.sos.model.SosStatus;
import com.pettis.sos.model.SosUrgency;
import com.pettis.sos.repository.SosOfferRepository;
import com.pettis.sos.repository.SosRequestRepository;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Emergency SOS requests (Module 2, Moinuddin). Pets are loaded through PetService so ownership is enforced, and
 * every request lookup is scoped to the owner: someone else's request or pet is a 404.
 */
@Service
public class SosService {

    private static final Logger log = LoggerFactory.getLogger(SosService.class);

    /** At most this many OPEN or ACKNOWLEDGED requests per owner. */
    public static final int MAX_ACTIVE = 3;
    public static final Set<SosStatus> ACTIVE_STATUSES = EnumSet.of(SosStatus.OPEN, SosStatus.ACKNOWLEDGED);
    public static final String TIP_PREFIX = "General guidance only, not a diagnosis. ";

    private final SosRequestRepository requests;
    private final SosOfferRepository offers;
    private final PetService petService;
    private final NotificationService notifications;
    private final AppProperties props;

    public SosService(SosRequestRepository requests, SosOfferRepository offers, PetService petService,
                      NotificationService notifications, AppProperties props) {
        this.requests = requests;
        this.offers = offers;
        this.petService = petService;
        this.notifications = notifications;
        this.props = props;
    }

    private NotificationCenter center;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setCenter(NotificationCenter center) {
        this.center = center;
    }

    @Transactional(readOnly = true)
    public List<SosResponse> list(User owner, SosStatus status) {
        List<SosRequest> found = status == null
                ? requests.findByOwnerOrderByCreatedAtDesc(owner)
                : requests.findForOwnerAndStatus(owner, status);
        Map<Long, Long> pending = pendingOfferCounts(found);
        return found.stream().map(s -> toResponse(s, null, pending.getOrDefault(s.getId(), 0L))).toList();
    }

    @Transactional(readOnly = true)
    public SosResponse get(User owner, Long id) {
        return ownerView(find(owner, id));
    }

    @Transactional
    public SosResponse create(User owner, CreateSosRequest req) {
        Pet pet = petService.find(owner, req.petId()); // 404 for someone else's pet
        throwIfInvalid(validate(req.latitude(), req.longitude(), req.contactPhone()));
        if (requests.countByOwnerAndStatusIn(owner, ACTIVE_STATUSES) >= MAX_ACTIVE) {
            throw new ApiException(HttpStatus.CONFLICT, "You already have " + MAX_ACTIVE
                    + " active SOS requests. Resolve or cancel one before sending a new one.");
        }

        SosRequest s = new SosRequest();
        s.setOwner(owner);
        copySnapshot(s, pet);
        apply(s, owner, req.assistanceType(), req.urgency(), req.description(), req.incidentAddress(),
                req.latitude(), req.longitude(), req.landmark(), req.contactPhone(), req.contactName());
        s.setStatus(SosStatus.OPEN);
        SosRequest saved = requests.saveAndFlush(s);

        if (saved.getUrgency() == SosUrgency.CRITICAL) {
            notifyOwner(owner, saved);
        } else if (center != null) {
            NotificationCenter.afterCommit(() -> center.alert(owner, NotificationType.SOS_UPDATE,
                    "Your SOS for " + saved.getPetName() + " is live",
                    "People near you can now see it and offer help. We will tell you when someone answers.",
                    "/sos/" + saved.getId(), null, "rotating_light,dog"));
        }
        return toResponse(saved, List.of(), 0);
    }

    @Transactional
    public SosResponse update(User owner, Long id, UpdateSosRequest req) {
        SosRequest s = find(owner, id);
        if (s.getStatus() != SosStatus.OPEN) {
            throw new ApiException(HttpStatus.CONFLICT, "Only an open SOS request can be edited");
        }
        throwIfInvalid(validate(req.latitude(), req.longitude(), req.contactPhone()));
        apply(s, owner, req.assistanceType(), req.urgency(), req.description(), req.incidentAddress(),
                req.latitude(), req.longitude(), req.landmark(), req.contactPhone(), req.contactName());
        // Flush so @PreUpdate has set updatedAt before the response is built
        return ownerView(requests.saveAndFlush(s));
    }

    @Transactional
    public SosResponse changeStatus(User owner, Long id, SosStatusUpdateRequest req) {
        SosRequest s = find(owner, id);
        SosStatus from = s.getStatus();
        SosStatus to = req.status();
        if (from == to) {
            throw new ApiException(HttpStatus.CONFLICT, "This SOS request is already " + label(to));
        }
        if (!canTransition(from, to)) {
            throw new ApiException(HttpStatus.CONFLICT, isFinal(from)
                    ? "This SOS request is " + label(from) + " and can no longer change"
                    : "An " + label(from) + " SOS request cannot be set back to " + label(to));
        }
        s.setStatus(to);
        if (to == SosStatus.RESOLVED) {
            s.setResolvedAt(Instant.now());
        }
        if (req.responderNote() != null) {
            s.setResponderNote(blankToNull(req.responderNote()));
        }
        if (isFinal(to)) {
            // A closed request leaves the board, so offers still waiting for an answer are declined
            for (SosOffer o : offers.findForRequest(s.getId())) {
                if (o.getStatus() == SosOfferStatus.PENDING) {
                    o.setStatus(SosOfferStatus.DECLINED);
                    offers.saveAndFlush(o);
                }
            }
        }
        return ownerView(requests.saveAndFlush(s));
    }

    @Transactional
    public void delete(User owner, Long id) {
        SosRequest s = find(owner, id);
        if (!isFinal(s.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Cancel or resolve this SOS request before deleting it");
        }
        requests.delete(s);
    }

    @Transactional(readOnly = true)
    public SosSummaryResponse summary(User owner) {
        return summarize(requests.findByOwnerOrderByCreatedAtDesc(owner));
    }

    /** The owner's full view of one request, with every offer on it. */
    public SosResponse ownerView(SosRequest s) {
        List<SosOffer> list = offers.findForRequest(s.getId());
        long pending = list.stream().filter(o -> o.getStatus() == SosOfferStatus.PENDING).count();
        return toResponse(s, list, pending);
    }

    private Map<Long, Long> pendingOfferCounts(List<SosRequest> list) {
        Map<Long, Long> counts = new HashMap<>();
        if (list.isEmpty()) {
            return counts;
        }
        List<Long> ids = list.stream().map(SosRequest::getId).toList();
        for (Object[] row : offers.countByRequestIds(ids, EnumSet.of(SosOfferStatus.PENDING))) {
            counts.put((Long) row[0], (Long) row[1]);
        }
        return counts;
    }

    // ===== IMPORTANT: ownership check, returns 404 for other users =====
    /** Loads one of the owner's requests, or 404 (also when it exists but belongs to someone else). */
    public SosRequest find(User owner, Long id) {
        return requests.findByIdAndOwner(id, owner)
                .orElseThrow(() -> ApiException.notFound("SOS request not found"));
    }

    /** Pushes "SOS recorded" to the owner's own ntfy topic. A failure is logged and never blocks saving. */
    private void notifyOwner(User owner, SosRequest s) {
        try {
            String message = "Critical SOS for " + s.getPetName() + " (" + assistanceLabel(s.getAssistanceType())
                    + ") recorded at " + s.getIncidentAddress() + ". Contact a vet now if you have not already.";
            String path = "/sos/" + s.getId();
            if (center != null) {
                NotificationCenter.afterCommit(() -> center.alert(owner, NotificationType.SOS_UPDATE,
                        "Critical SOS recorded for " + s.getPetName(), message, path, null, "rotating_light,dog"));
                return;
            }
            notifications.send(owner.getNtfyTopic(), "Pettis SOS recorded", message, PublicLinks.page(props, path),
                    "rotating_light,dog");
        } catch (Exception e) {
            log.warn("SOS notification failed for request {}: {}", s.getId(), e.getMessage());
        }
    }

    private void apply(SosRequest s, User owner, SosAssistanceType type, SosUrgency urgency, String description,
                       String address, Double lat, Double lng, String landmark, String phone, String contactName) {
        s.setAssistanceType(type);
        s.setUrgency(urgency != null ? urgency : defaultUrgency(type));
        s.setDescription(description.trim());
        s.setIncidentAddress(address.trim());
        s.setApproxArea(SosPrivacy.approximateArea(s.getIncidentAddress()));
        s.setLatitude(lat);
        s.setLongitude(lng);
        s.setLandmark(blankToNull(landmark));
        s.setContactPhone(phone.trim());
        String name = blankToNull(contactName);
        s.setContactName(name != null ? name : defaultContactName(owner));
    }

    // ---------- Pure helpers (unit tested) ----------

    /** Copies the pet's name, species, breed and age so the request stays readable if the pet changes later. */
    public static void copySnapshot(SosRequest s, Pet pet) {
        s.setPet(pet);
        s.setPetName(pet.getName());
        s.setSpecies(pet.getSpecies());
        s.setBreed(pet.getBreed());
        s.setAgeYears(pet.getAgeYears());
    }

    /** Used when the form leaves urgency out: life-threatening types are CRITICAL. */
    public static SosUrgency defaultUrgency(SosAssistanceType type) {
        if (type == null) {
            return SosUrgency.HIGH;
        }
        return switch (type) {
            case POISONING, ACCIDENT_OR_TRAUMA, BREATHING_OR_COLLAPSE -> SosUrgency.CRITICAL;
            case EMERGENCY_VET, INJURY_FIRST_AID -> SosUrgency.HIGH;
            case RESCUE_OR_TRANSPORT, OTHER -> SosUrgency.MEDIUM;
        };
    }

    /** OPEN -> ACKNOWLEDGED, RESOLVED, CANCELLED; ACKNOWLEDGED -> RESOLVED, CANCELLED; RESOLVED and CANCELLED final. */
    public static boolean canTransition(SosStatus from, SosStatus to) {
        if (from == null || to == null) {
            return false;
        }
        return switch (from) {
            case OPEN -> to == SosStatus.ACKNOWLEDGED || to == SosStatus.RESOLVED || to == SosStatus.CANCELLED;
            case ACKNOWLEDGED -> to == SosStatus.RESOLVED || to == SosStatus.CANCELLED;
            case RESOLVED, CANCELLED -> false;
        };
    }

    public static List<SosStatus> allowedNext(SosStatus from) {
        return Arrays.stream(SosStatus.values()).filter(to -> canTransition(from, to)).toList();
    }

    public static boolean isFinal(SosStatus status) {
        return status == SosStatus.RESOLVED || status == SosStatus.CANCELLED;
    }

    /**
     * Rules the DTO annotations cannot express. Returns field -> message (empty when valid).
     * Latitude and longitude come as a pair; the phone needs at least 6 digits.
     */
    public static Map<String, String> validate(Double latitude, Double longitude, String phone) {
        Map<String, String> problems = new LinkedHashMap<>();
        if ((latitude == null) != (longitude == null)) {
            problems.put(latitude == null ? "latitude" : "longitude",
                    "Give both latitude and longitude, or neither");
        }
        if (phone != null && phone.chars().filter(Character::isDigit).count() < 6) {
            problems.put("contactPhone", "Enter a valid phone number");
        }
        return problems;
    }

    /** General, safe first-aid guidance per assistance type, clearly marked as not a diagnosis. */
    public static String firstAidTip(SosAssistanceType type) {
        String tip = switch (type == null ? SosAssistanceType.OTHER : type) {
            case EMERGENCY_VET -> "Keep your pet calm, quiet and warm, and move it as little as possible. "
                    + "Do not give human medicine, food or water. Call your vet or the nearest emergency clinic "
                    + "now and tell them you are on the way.";
            case INJURY_FIRST_AID -> "Keep your pet calm and warm. Press a clean cloth firmly on any bleeding "
                    + "wound and hold it there. Do not put creams or human medicine on the wound. A hurt pet may "
                    + "bite, so handle it gently. Contact a vet immediately.";
            case POISONING -> "Move your pet away from the source and keep the packet or a sample of what it "
                    + "swallowed. Do not make your pet vomit unless a vet tells you to, and do not give milk, oil, "
                    + "salt or human medicine. Contact a vet immediately.";
            case ACCIDENT_OR_TRAUMA -> "Make sure you are safe first. Move your pet as little as possible and "
                    + "carry it on a flat, firm surface such as a board or blanket. Keep it warm and quiet and "
                    + "press a clean cloth on bleeding. Go to a vet immediately, even if your pet seems fine.";
            case BREATHING_OR_COLLAPSE -> "This can be life-threatening. Keep the airway clear and the neck "
                    + "straight, and keep your pet cool if it is overheated or warm if it is cold. Do not give food, "
                    + "water or human medicine. Contact a vet immediately.";
            case RESCUE_OR_TRANSPORT -> "Approach slowly and speak softly; a frightened animal may bite. Lift it "
                    + "with a towel or blanket and use a box or carrier for transport. Keep it warm and quiet, and "
                    + "call the vet ahead so they are ready.";
            case OTHER -> "Keep your pet calm and warm and watch its breathing. Do not give human medicine. "
                    + "Note when the symptoms started and contact a vet immediately.";
        };
        return TIP_PREFIX + tip;
    }

    /** Counts per status and per assistance type; both maps always contain every value. */
    public static SosSummaryResponse summarize(List<SosRequest> list) {
        Map<SosStatus, Long> byStatus = new EnumMap<>(SosStatus.class);
        Arrays.stream(SosStatus.values()).forEach(st -> byStatus.put(st, 0L));
        Map<SosAssistanceType, Long> byType = new EnumMap<>(SosAssistanceType.class);
        Arrays.stream(SosAssistanceType.values()).forEach(t -> byType.put(t, 0L));
        for (SosRequest s : list) {
            byStatus.merge(s.getStatus(), 1L, Long::sum);
            byType.merge(s.getAssistanceType(), 1L, Long::sum);
        }
        long active = byStatus.get(SosStatus.OPEN) + byStatus.get(SosStatus.ACKNOWLEDGED);
        return new SosSummaryResponse(list.size(), active, MAX_ACTIVE, active < MAX_ACTIVE,
                Collections.unmodifiableMap(byStatus), Collections.unmodifiableMap(byType));
    }

    /**
     * The owner's view. offerList is null in list answers (only the pending count is given there); otherwise
     * every offer on the request, oldest first.
     */
    public static SosResponse toResponse(SosRequest s, List<SosOffer> offerList, long pendingOffers) {
        Pet pet = s.getPet();
        List<SosOfferView> offerViews = offerList == null ? null
                : offerList.stream().map(SosBoardService::toOfferView).toList();
        SosOfferView accepted = offerViews == null ? null : offerViews.stream()
                .filter(o -> o.status() == SosOfferStatus.ACCEPTED).findFirst().orElse(null);
        boolean canAccept = s.getRespondingUser() == null
                && (s.getStatus() == SosStatus.OPEN || s.getStatus() == SosStatus.ACKNOWLEDGED);
        String area = s.getApproxArea() != null
                ? s.getApproxArea() : SosPrivacy.approximateArea(s.getIncidentAddress());
        String responder = s.getRespondingUser() == null ? null
                : SosPrivacy.firstName(s.getRespondingUser(), "A helper");
        return new SosResponse(s.getId(), pet == null ? null : pet.getId(), s.getPetName(), s.getSpecies(),
                s.getBreed(), s.getAgeYears(), pet == null ? null : UploadUrls.current(pet.getPhotoUrl()), s.getAssistanceType(),
                s.getUrgency(), s.getStatus(), s.getDescription(), s.getIncidentAddress(), s.getLatitude(),
                s.getLongitude(), s.getLandmark(), s.getContactPhone(), s.getContactName(), s.getResponderNote(),
                firstAidTip(s.getAssistanceType()), allowedNext(s.getStatus()), s.getStatus() == SosStatus.OPEN,
                isFinal(s.getStatus()), s.getCreatedAt(), s.getUpdatedAt(), s.getResolvedAt(), area, offerViews,
                pendingOffers, responder, accepted, s.getAcceptedAt(), canAccept, s.getThankYouNote());
    }

    private static String defaultContactName(User owner) {
        String name = owner.getFullName();
        return name == null || name.isBlank() ? "Pet owner" : name.trim();
    }

    private static String label(SosStatus status) {
        return status.name().toLowerCase();
    }

    private static String assistanceLabel(SosAssistanceType type) {
        return type.name().toLowerCase().replace('_', ' ');
    }

    private static void throwIfInvalid(Map<String, String> problems) {
        if (!problems.isEmpty()) {
            throw new InvalidSosException(problems);
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    /** A 400 that also names the fields, so the form can show each message under its input. */
    public static class InvalidSosException extends ApiException {
        private final Map<String, String> fieldErrors;

        public InvalidSosException(Map<String, String> fieldErrors) {
            super(HttpStatus.BAD_REQUEST, fieldErrors.values().stream().findFirst().orElse("Validation failed"));
            this.fieldErrors = Map.copyOf(Objects.requireNonNull(fieldErrors));
        }

        public Map<String, String> getFieldErrors() {
            return fieldErrors;
        }
    }
}
