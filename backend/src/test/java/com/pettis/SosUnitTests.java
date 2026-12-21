package com.pettis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pettis.auth.model.User;
import com.pettis.common.exception.ApiException;
import com.pettis.petid.model.Pet;
import com.pettis.sos.dto.SosDtos.CreateSosRequest;
import com.pettis.sos.dto.SosDtos.SosResponse;
import com.pettis.sos.dto.SosDtos.SosStatusUpdateRequest;
import com.pettis.sos.dto.SosDtos.SosSummaryResponse;
import com.pettis.sos.dto.SosDtos.UpdateSosRequest;
import com.pettis.sos.model.SosAssistanceType;
import com.pettis.sos.model.SosRequest;
import com.pettis.sos.model.SosStatus;
import com.pettis.sos.model.SosUrgency;
import com.pettis.sos.service.SosService;
import com.pettis.sos.service.SosService.InvalidSosException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Module 2 SOS Requests unit tests - plain JUnit, no Spring context, no database, no network. */
class SosUnitTests {

    // ---------- DTO bean validation (the same annotations @Valid runs in the controller) ----------

    @Test
    void dtoRequiresPetTypeDescriptionAddressAndPhone() {
        CreateSosRequest empty = new CreateSosRequest(null, null, null, " ", "", null, null, null, null, null);
        assertEquals(Set.of("petId", "assistanceType", "description", "incidentAddress", "contactPhone"),
                violatedFields(empty));
    }

    @Test
    void validDtoHasNoViolationsAndUrgencyAndContactNameAreOptional() {
        assertTrue(violatedFields(create(1L, SosAssistanceType.POISONING, null)).isEmpty());
    }

    @Test
    void dtoLimitsDescriptionTo1000Characters() {
        assertTrue(violatedFields(withDescription("x".repeat(1000))).isEmpty());
        assertEquals(Set.of("description"), violatedFields(withDescription("x".repeat(1001))));
    }

    @Test
    void dtoRejectsCoordinatesOutsideRealRanges() {
        CreateSosRequest bad = new CreateSosRequest(1L, SosAssistanceType.OTHER, null, "Help", "Road 1",
                90.5, -180.1, null, "01711111111", null);
        assertEquals(Set.of("latitude", "longitude"), violatedFields(bad));
        CreateSosRequest edges = new CreateSosRequest(1L, SosAssistanceType.OTHER, null, "Help", "Road 1",
                -90.0, 180.0, null, "01711111111", null);
        assertTrue(violatedFields(edges).isEmpty());
    }

    @Test
    void dtoRejectsPhoneWithLettersOrTooShort() {
        assertEquals(Set.of("contactPhone"), violatedFields(withPhone("call me")));
        assertEquals(Set.of("contactPhone"), violatedFields(withPhone("123")));
        assertTrue(violatedFields(withPhone("+880 1711-111111")).isEmpty());
    }

    @Test
    void dtoLimitsOptionalTextFields() {
        CreateSosRequest r = new CreateSosRequest(1L, SosAssistanceType.OTHER, null, "Help", "a".repeat(301),
                null, null, "l".repeat(151), "01711111111", "n".repeat(101));
        assertEquals(Set.of("incidentAddress", "landmark", "contactName"), violatedFields(r));
    }

    @Test
    void statusUpdateRequiresAStatus() {
        Set<String> fields = VALIDATOR.validate(new SosStatusUpdateRequest(null, "r".repeat(501))).stream()
                .map(v -> v.getPropertyPath().toString()).collect(Collectors.toSet());
        assertEquals(Set.of("status", "responderNote"), fields);
    }

    // ---------- service rules (SosService.validate) ----------

    @Test
    void halfACoordinatePairIsRejected() {
        assertEquals(Set.of("longitude"), SosService.validate(23.8, null, "01711111111").keySet());
        assertEquals(Set.of("latitude"), SosService.validate(null, 90.4, "01711111111").keySet());
        assertTrue(SosService.validate(23.8, 90.4, "01711111111").isEmpty());
        assertTrue(SosService.validate(null, null, "01711111111").isEmpty());
    }

    @Test
    void phoneNeedsAtLeastSixDigits() {
        assertEquals(Set.of("contactPhone"), SosService.validate(null, null, "+ (12) 3-4").keySet());
        assertTrue(SosService.validate(null, null, "(017) 111-111").isEmpty());
    }

    @Test
    void invalidSosExceptionIsA400WithFieldErrors() {
        InvalidSosException ex = new InvalidSosException(Map.of("latitude", "Give both"));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("Give both", ex.getMessage());
        assertEquals(Map.of("latitude", "Give both"), ex.getFieldErrors());
    }

    // ---------- status transitions ----------

    @Test
    void allowedTransitions() {
        assertTrue(SosService.canTransition(SosStatus.OPEN, SosStatus.ACKNOWLEDGED));
        assertTrue(SosService.canTransition(SosStatus.OPEN, SosStatus.RESOLVED));
        assertTrue(SosService.canTransition(SosStatus.OPEN, SosStatus.CANCELLED));
        assertTrue(SosService.canTransition(SosStatus.ACKNOWLEDGED, SosStatus.RESOLVED));
        assertTrue(SosService.canTransition(SosStatus.ACKNOWLEDGED, SosStatus.CANCELLED));
    }

    @Test
    void forbiddenTransitions() {
        assertFalse(SosService.canTransition(SosStatus.ACKNOWLEDGED, SosStatus.OPEN));
        for (SosStatus to : SosStatus.values()) {
            assertFalse(SosService.canTransition(SosStatus.RESOLVED, to), "RESOLVED -> " + to);
            assertFalse(SosService.canTransition(SosStatus.CANCELLED, to), "CANCELLED -> " + to);
            assertFalse(SosService.canTransition(to, to), to + " -> itself");
        }
        assertFalse(SosService.canTransition(null, SosStatus.OPEN));
    }

    @Test
    void allowedNextMatchesTheRules() {
        assertEquals(List.of(SosStatus.ACKNOWLEDGED, SosStatus.RESOLVED, SosStatus.CANCELLED),
                SosService.allowedNext(SosStatus.OPEN));
        assertEquals(List.of(SosStatus.RESOLVED, SosStatus.CANCELLED), SosService.allowedNext(SosStatus.ACKNOWLEDGED));
        assertTrue(SosService.allowedNext(SosStatus.RESOLVED).isEmpty());
        assertTrue(SosService.allowedNext(SosStatus.CANCELLED).isEmpty());
    }

    @Test
    void ownerCanAcknowledgeThenResolve() {
        SosFakes f = new SosFakes();
        SosResponse created = f.sosService.create(f.alice, create(f.alicePet.getId(), SosAssistanceType.OTHER, null));

        SosResponse ack = f.sosService.changeStatus(f.alice, created.id(),
                new SosStatusUpdateRequest(SosStatus.ACKNOWLEDGED, "Vet on the phone"));
        assertEquals(SosStatus.ACKNOWLEDGED, ack.status());
        assertEquals("Vet on the phone", ack.responderNote());
        assertFalse(ack.editable(), "only OPEN requests are editable");
        assertNull(ack.resolvedAt());

        SosResponse done = f.sosService.changeStatus(f.alice, created.id(),
                new SosStatusUpdateRequest(SosStatus.RESOLVED, null));
        assertEquals(SosStatus.RESOLVED, done.status());
        assertNotNull(done.resolvedAt());
        assertEquals("Vet on the phone", done.responderNote(), "a missing note keeps the old one");
        assertTrue(done.deletable());
        assertTrue(done.allowedNextStatuses().isEmpty());
    }

    @Test
    void finalAndBackwardTransitionsAre409() {
        SosFakes f = new SosFakes();
        Long id = f.sosService.create(f.alice, create(f.alicePet.getId(), SosAssistanceType.OTHER, null)).id();
        f.sosService.changeStatus(f.alice, id, new SosStatusUpdateRequest(SosStatus.ACKNOWLEDGED, null));

        ApiException back = assertThrows(ApiException.class,
                () -> f.sosService.changeStatus(f.alice, id, new SosStatusUpdateRequest(SosStatus.OPEN, null)));
        assertEquals(HttpStatus.CONFLICT, back.getStatus());

        ApiException same = assertThrows(ApiException.class,
                () -> f.sosService.changeStatus(f.alice, id, new SosStatusUpdateRequest(SosStatus.ACKNOWLEDGED, null)));
        assertEquals(HttpStatus.CONFLICT, same.getStatus());

        f.sosService.changeStatus(f.alice, id, new SosStatusUpdateRequest(SosStatus.CANCELLED, null));
        ApiException fin = assertThrows(ApiException.class,
                () -> f.sosService.changeStatus(f.alice, id, new SosStatusUpdateRequest(SosStatus.RESOLVED, null)));
        assertEquals(HttpStatus.CONFLICT, fin.getStatus());
        assertEquals("This SOS request is cancelled and can no longer change", fin.getMessage());
    }

    @Test
    void editOnlyWhileOpen() {
        SosFakes f = new SosFakes();
        Long id = f.sosService.create(f.alice, create(f.alicePet.getId(), SosAssistanceType.OTHER, null)).id();
        SosResponse edited = f.sosService.update(f.alice, id, update("Now limping badly"));
        assertEquals("Now limping badly", edited.description());

        f.sosService.changeStatus(f.alice, id, new SosStatusUpdateRequest(SosStatus.ACKNOWLEDGED, null));
        ApiException ex = assertThrows(ApiException.class, () -> f.sosService.update(f.alice, id, update("Later")));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("Now limping badly", f.find(id).getDescription(), "not changed");
    }

    @Test
    void deleteOnlyWhenResolvedOrCancelled() {
        SosFakes f = new SosFakes();
        Long id = f.sosService.create(f.alice, create(f.alicePet.getId(), SosAssistanceType.OTHER, null)).id();
        ApiException ex = assertThrows(ApiException.class, () -> f.sosService.delete(f.alice, id));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertTrue(f.deletedRequests.isEmpty());

        f.sosService.changeStatus(f.alice, id, new SosStatusUpdateRequest(SosStatus.CANCELLED, null));
        f.sosService.delete(f.alice, id);
        assertEquals(1, f.deletedRequests.size());
    }

    // ---------- active request limit ----------

    @Test
    void fourthActiveRequestIsRejectedWithA409() {
        SosFakes f = new SosFakes();
        for (int i = 0; i < SosService.MAX_ACTIVE; i++) {
            f.sosService.create(f.alice, create(f.alicePet.getId(), SosAssistanceType.OTHER, null));
        }
        ApiException ex = assertThrows(ApiException.class,
                () -> f.sosService.create(f.alice, create(f.alicePet.getId(), SosAssistanceType.OTHER, null)));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("You already have 3 active SOS requests. Resolve or cancel one before sending a new one.",
                ex.getMessage());
        assertEquals(3, f.requests.size(), "nothing saved");
    }

    @Test
    void acknowledgedCountsAsActiveButResolvedAndCancelledFreeASlot() {
        SosFakes f = new SosFakes();
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            ids.add(f.sosService.create(f.alice, create(f.alicePet.getId(), SosAssistanceType.OTHER, null)).id());
        }
        f.sosService.changeStatus(f.alice, ids.get(0), new SosStatusUpdateRequest(SosStatus.ACKNOWLEDGED, null));
        assertThrows(ApiException.class,
                () -> f.sosService.create(f.alice, create(f.alicePet.getId(), SosAssistanceType.OTHER, null)));

        f.sosService.changeStatus(f.alice, ids.get(1), new SosStatusUpdateRequest(SosStatus.RESOLVED, null));
        f.sosService.create(f.alice, create(f.alicePet.getId(), SosAssistanceType.OTHER, null));

        f.sosService.changeStatus(f.alice, ids.get(2), new SosStatusUpdateRequest(SosStatus.CANCELLED, null));
        f.sosService.create(f.alice, create(f.alicePet.getId(), SosAssistanceType.OTHER, null));
        assertEquals(5, f.requests.size());
    }

    @Test
    void theLimitIsPerOwner() {
        SosFakes f = new SosFakes();
        for (int i = 0; i < 3; i++) {
            f.sosService.create(f.alice, create(f.alicePet.getId(), SosAssistanceType.OTHER, null));
        }
        SosResponse bobs = f.sosService.create(f.bob, create(f.bobPet.getId(), SosAssistanceType.OTHER, null));
        assertEquals("Rocky", bobs.petName());
    }

    // ---------- ownership: another user's pet or request is a 404 ----------

    @Test
    void creatingForAnotherUsersPetIsNotFound() {
        SosFakes f = new SosFakes();
        assertNotFound(() -> f.sosService.create(f.bob, create(f.alicePet.getId(), SosAssistanceType.OTHER, null)));
        assertTrue(f.requests.isEmpty());
    }

    @Test
    void anotherUsersRequestIsNotFoundEverywhere() {
        SosFakes f = new SosFakes();
        Long id = f.sosService.create(f.alice, create(f.alicePet.getId(), SosAssistanceType.OTHER, null)).id();

        assertNotFound(() -> f.sosService.get(f.bob, id));
        assertNotFound(() -> f.sosService.update(f.bob, id, update("Hijack")));
        assertNotFound(() -> f.sosService.changeStatus(f.bob, id,
                new SosStatusUpdateRequest(SosStatus.CANCELLED, null)));
        assertNotFound(() -> f.sosService.delete(f.bob, id));

        assertEquals(SosStatus.OPEN, f.find(id).getStatus(), "untouched");
        assertTrue(f.deletedRequests.isEmpty());
        assertTrue(f.sosService.list(f.bob, null).isEmpty());
        assertEquals(0, f.sosService.summary(f.bob).total());
    }

    @Test
    void listFiltersByStatus() {
        SosFakes f = new SosFakes();
        Long a = f.sosService.create(f.alice, create(f.alicePet.getId(), SosAssistanceType.OTHER, null)).id();
        f.sosService.create(f.alice, create(f.alicePet.getId(), SosAssistanceType.POISONING, null));
        f.sosService.changeStatus(f.alice, a, new SosStatusUpdateRequest(SosStatus.ACKNOWLEDGED, null));

        assertEquals(2, f.sosService.list(f.alice, null).size());
        assertEquals(List.of(a), f.sosService.list(f.alice, SosStatus.ACKNOWLEDGED).stream().map(SosResponse::id).toList());
        assertTrue(f.sosService.list(f.alice, SosStatus.RESOLVED).isEmpty());
    }

    // ---------- snapshot, defaults, first-aid tip ----------

    @Test
    void createCopiesThePetSnapshotAndKeepsItAfterThePetChanges() {
        SosFakes f = new SosFakes();
        SosResponse r = f.sosService.create(f.alice, create(f.alicePet.getId(), SosAssistanceType.POISONING, null));
        assertEquals("Luna", r.petName());
        assertEquals("Cat", r.species());
        assertEquals("Siamese", r.breed());
        assertEquals(4, r.ageYears());
        assertEquals(f.alicePet.getId(), r.petId());

        f.alicePet.setName("Luna Renamed");
        f.alicePet.setAgeYears(9);
        SosResponse later = f.sosService.get(f.alice, r.id());
        assertEquals("Luna", later.petName());
        assertEquals(4, later.ageYears());
    }

    @Test
    void copySnapshotHelper() {
        SosRequest s = new SosRequest();
        Pet p = pet(5L, owner(1L));
        SosService.copySnapshot(s, p);
        assertSame(p, s.getPet());
        assertEquals("Rocky", s.getPetName());
        assertEquals("Cat", s.getSpecies());
        assertEquals("Siamese", s.getBreed());
        assertEquals(4, s.getAgeYears());
    }

    @Test
    void newRequestsStartOpenWithDefaults() {
        SosFakes f = new SosFakes();
        SosResponse r = f.sosService.create(f.alice, new CreateSosRequest(f.alicePet.getId(),
                SosAssistanceType.RESCUE_OR_TRANSPORT, null, "  Stuck on a roof  ", " Road 5 ", null, null, "  ",
                " 01711111111 ", "  "));
        assertEquals(SosStatus.OPEN, r.status());
        assertEquals(SosUrgency.MEDIUM, r.urgency(), "default for rescue");
        assertEquals("Alice Rahman", r.contactName(), "defaults to the owner's name");
        assertEquals("Stuck on a roof", r.description());
        assertEquals("Road 5", r.incidentAddress());
        assertEquals("01711111111", r.contactPhone());
        assertNull(r.landmark());
        assertTrue(r.editable());
        assertFalse(r.deletable());
    }

    @Test
    void givenUrgencyWinsOverTheDefault() {
        SosFakes f = new SosFakes();
        SosResponse r = f.sosService.create(f.alice,
                create(f.alicePet.getId(), SosAssistanceType.RESCUE_OR_TRANSPORT, SosUrgency.CRITICAL));
        assertEquals(SosUrgency.CRITICAL, r.urgency());
    }

    @Test
    void defaultUrgencyPerType() {
        assertEquals(SosUrgency.CRITICAL, SosService.defaultUrgency(SosAssistanceType.POISONING));
        assertEquals(SosUrgency.CRITICAL, SosService.defaultUrgency(SosAssistanceType.BREATHING_OR_COLLAPSE));
        assertEquals(SosUrgency.CRITICAL, SosService.defaultUrgency(SosAssistanceType.ACCIDENT_OR_TRAUMA));
        assertEquals(SosUrgency.HIGH, SosService.defaultUrgency(SosAssistanceType.EMERGENCY_VET));
        assertEquals(SosUrgency.HIGH, SosService.defaultUrgency(SosAssistanceType.INJURY_FIRST_AID));
        assertEquals(SosUrgency.MEDIUM, SosService.defaultUrgency(SosAssistanceType.OTHER));
    }

    @Test
    void everyTypeHasAMarkedFirstAidTip() {
        for (SosAssistanceType t : SosAssistanceType.values()) {
            String tip = SosService.firstAidTip(t);
            assertTrue(tip.startsWith(SosService.TIP_PREFIX), t.name());
            assertTrue(tip.length() > SosService.TIP_PREFIX.length() + 40, t.name());
        }
        assertTrue(SosService.firstAidTip(SosAssistanceType.POISONING).contains("Do not make your pet vomit"));
    }

    // ---------- notification ----------

    @Test
    void criticalRequestNotifiesTheOwnersTopic() {
        SosFakes f = new SosFakes();
        SosResponse r = f.sosService.create(f.alice,
                create(f.alicePet.getId(), SosAssistanceType.POISONING, SosUrgency.CRITICAL));
        assertEquals(List.of("alice-topic"), f.notifiedTopics);
        assertEquals("http://localhost:3000/sos/" + r.id(), f.lastClickUrl);
    }

    @Test
    void nonCriticalRequestSendsNothing() {
        SosFakes f = new SosFakes();
        f.sosService.create(f.alice, create(f.alicePet.getId(), SosAssistanceType.OTHER, SosUrgency.HIGH));
        assertTrue(f.notifiedTopics.isEmpty());
    }

    @Test
    void notificationFailureNeverBlocksSaving() {
        SosFakes f = new SosFakes(true);
        SosResponse r = f.sosService.create(f.alice,
                create(f.alicePet.getId(), SosAssistanceType.POISONING, SosUrgency.CRITICAL));
        assertNotNull(r.id());
        assertEquals(1, f.requests.size());
    }

    // ---------- summary ----------

    @Test
    void summaryOfNothingHasEveryKeyAtZero() {
        SosSummaryResponse s = SosService.summarize(List.of());
        assertEquals(0, s.total());
        assertEquals(0, s.active());
        assertTrue(s.canCreate());
        assertEquals(3, s.maxActive());
        for (SosStatus st : SosStatus.values()) assertEquals(0L, s.countsByStatus().get(st), st.name());
        for (SosAssistanceType t : SosAssistanceType.values()) {
            assertEquals(0L, s.countsByAssistanceType().get(t), t.name());
        }
    }

    @Test
    void summaryCountsPerStatusAndType() {
        Pet p = pet(1L, owner(1L));
        List<SosRequest> list = List.of(
                request(p, 1L, SosAssistanceType.POISONING, SosStatus.OPEN),
                request(p, 2L, SosAssistanceType.POISONING, SosStatus.ACKNOWLEDGED),
                request(p, 3L, SosAssistanceType.OTHER, SosStatus.ACKNOWLEDGED),
                request(p, 4L, SosAssistanceType.EMERGENCY_VET, SosStatus.RESOLVED),
                request(p, 5L, SosAssistanceType.OTHER, SosStatus.CANCELLED));
        SosSummaryResponse s = SosService.summarize(list);
        assertEquals(5, s.total());
        assertEquals(3, s.active());
        assertFalse(s.canCreate(), "3 active = at the limit");
        assertEquals(1L, s.countsByStatus().get(SosStatus.OPEN));
        assertEquals(2L, s.countsByStatus().get(SosStatus.ACKNOWLEDGED));
        assertEquals(1L, s.countsByStatus().get(SosStatus.RESOLVED));
        assertEquals(1L, s.countsByStatus().get(SosStatus.CANCELLED));
        assertEquals(2L, s.countsByAssistanceType().get(SosAssistanceType.POISONING));
        assertEquals(2L, s.countsByAssistanceType().get(SosAssistanceType.OTHER));
        assertEquals(1L, s.countsByAssistanceType().get(SosAssistanceType.EMERGENCY_VET));
        assertEquals(0L, s.countsByAssistanceType().get(SosAssistanceType.BREATHING_OR_COLLAPSE));
    }

    @Test
    void fakeRepositoriesRejectUnscopedLookups() {
        // Guards the fixture itself: if the service ever switched to findById, the ownership tests would fail.
        SosFakes f = new SosFakes();
        assertThrows(AssertionError.class, () -> f.requestRepo.findById(1L));
        assertThrows(AssertionError.class, () -> f.requestRepo.findAll());
        assertThrows(AssertionError.class, () -> f.petRepo.findById(1L));
    }

    // ---------- helpers ----------

    private static void assertNotFound(org.junit.jupiter.api.function.Executable call) {
        ApiException ex = assertThrows(ApiException.class, call);
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus(), ex.getMessage());
    }

    private static final Validator VALIDATOR = Validation.byDefaultProvider().configure()
            .messageInterpolator(new org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator())
            .buildValidatorFactory().getValidator();

    private static Set<String> violatedFields(CreateSosRequest req) {
        return VALIDATOR.validate(req).stream()
                .map(ConstraintViolation::getPropertyPath)
                .map(Object::toString)
                .collect(Collectors.toSet());
    }

    private static CreateSosRequest create(Long petId, SosAssistanceType type, SosUrgency urgency) {
        return new CreateSosRequest(petId, type, urgency, "Ate something from the bin", "House 12, Road 5, Dhanmondi",
                23.7461, 90.3742, "Near the mosque", "01711111111", null);
    }

    private static CreateSosRequest withDescription(String description) {
        return new CreateSosRequest(1L, SosAssistanceType.OTHER, null, description, "Road 1", null, null, null,
                "01711111111", null);
    }

    private static CreateSosRequest withPhone(String phone) {
        return new CreateSosRequest(1L, SosAssistanceType.OTHER, null, "Help", "Road 1", null, null, null, phone,
                null);
    }

    private static UpdateSosRequest update(String description) {
        return new UpdateSosRequest(SosAssistanceType.INJURY_FIRST_AID, SosUrgency.HIGH, description, "Road 7",
                null, null, null, "01722222222", "Neighbour");
    }

    private static User owner(Long id) {
        User u = new User();
        u.setId(id);
        u.setEmail("user" + id + "@example.com");
        u.setFullName(id == 1L ? "Alice Rahman" : "Bob Karim");
        u.setNtfyTopic(id == 1L ? "alice-topic" : "bob-topic");
        return u;
    }

    private static Pet pet(Long id, User owner) {
        Pet p = new Pet();
        p.setId(id);
        p.setName(id == 1L ? "Luna" : "Rocky");
        p.setSpecies("Cat");
        p.setBreed("Siamese");
        p.setAgeYears(4);
        p.setOwner(owner);
        return p;
    }

    private static SosRequest request(Pet pet, Long id, SosAssistanceType type, SosStatus status) {
        SosRequest s = new SosRequest();
        s.setId(id);
        s.setOwner(pet.getOwner());
        SosService.copySnapshot(s, pet);
        s.setAssistanceType(type);
        s.setUrgency(SosUrgency.HIGH);
        s.setStatus(status);
        return s;
    }
}
