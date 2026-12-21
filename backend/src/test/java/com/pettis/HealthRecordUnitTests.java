package com.pettis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pettis.auth.model.User;
import com.pettis.common.config.AppProperties;
import com.pettis.common.exception.ApiException;
import com.pettis.healthrecords.dto.HealthRecordDtos.AllergyItem;
import com.pettis.healthrecords.dto.HealthRecordDtos.HealthRecordRequest;
import com.pettis.healthrecords.dto.HealthRecordDtos.HealthRecordResponse;
import com.pettis.healthrecords.dto.HealthRecordDtos.HealthSummaryResponse;
import com.pettis.healthrecords.model.HealthRecord;
import com.pettis.healthrecords.model.RecordType;
import com.pettis.healthrecords.model.Severity;
import com.pettis.healthrecords.repository.HealthRecordRepository;
import com.pettis.healthrecords.service.HealthRecordService;
import com.pettis.healthrecords.service.HealthRecordService.InvalidRecordException;
import com.pettis.petid.model.Pet;
import com.pettis.petid.repository.PetRepository;
import com.pettis.petid.service.PetService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Stage 3 unit tests - plain JUnit, no Spring context, no database. */
class HealthRecordUnitTests {

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 15);

    // ---------- cross-field rules (HealthRecordService.validate) ----------

    @Test
    void validRecordHasNoProblems() {
        assertTrue(HealthRecordService.validate(request(RecordType.VET_VISIT, TODAY, null, TODAY.plusDays(7)), TODAY)
                .isEmpty());
    }

    @Test
    void allergyWithoutSeverityIsRejected() {
        Map<String, String> problems =
                HealthRecordService.validate(request(RecordType.ALLERGY, TODAY, null, null), TODAY);
        assertEquals(Set.of("severity"), problems.keySet());
    }

    @Test
    void allergyWithSeverityIsAccepted() {
        assertTrue(HealthRecordService.validate(request(RecordType.ALLERGY, TODAY, Severity.MILD, null), TODAY)
                .isEmpty());
    }

    @Test
    void severityIsOptionalForOtherTypes() {
        for (RecordType t : List.of(RecordType.MEDICAL_HISTORY, RecordType.TREATMENT, RecordType.VET_VISIT)) {
            assertTrue(HealthRecordService.validate(request(t, TODAY, null, null), TODAY).isEmpty(), t.name());
        }
    }

    @Test
    void futureRecordDateIsRejected() {
        Map<String, String> problems =
                HealthRecordService.validate(request(RecordType.TREATMENT, TODAY.plusDays(1), null, null), TODAY);
        assertEquals(Set.of("recordDate"), problems.keySet());
    }

    @Test
    void recordDateTodayIsAccepted() {
        assertTrue(HealthRecordService.validate(request(RecordType.TREATMENT, TODAY, null, null), TODAY).isEmpty());
    }

    @Test
    void followUpBeforeRecordDateIsRejected() {
        Map<String, String> problems = HealthRecordService.validate(
                request(RecordType.VET_VISIT, TODAY.minusDays(5), null, TODAY.minusDays(6)), TODAY);
        assertEquals(Set.of("followUpDate"), problems.keySet());
    }

    @Test
    void followUpOnTheRecordDateOrInThePastIsAccepted() {
        // Same day is allowed, and a follow-up that already passed is still valid history
        assertTrue(HealthRecordService.validate(
                request(RecordType.VET_VISIT, TODAY.minusDays(5), null, TODAY.minusDays(5)), TODAY).isEmpty());
        assertTrue(HealthRecordService.validate(
                request(RecordType.VET_VISIT, TODAY.minusDays(5), null, TODAY.minusDays(1)), TODAY).isEmpty());
    }

    @Test
    void allProblemsAreReportedTogether() {
        Map<String, String> problems = HealthRecordService.validate(
                request(RecordType.ALLERGY, TODAY.plusDays(3), null, TODAY.plusDays(1)), TODAY);
        assertEquals(Set.of("recordDate", "followUpDate", "severity"), problems.keySet());
    }

    @Test
    void invalidRecordExceptionIsA400WithFieldErrors() {
        InvalidRecordException ex = new InvalidRecordException(Map.of("severity", "Please choose"));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("Please choose", ex.getMessage());
        assertEquals(Map.of("severity", "Please choose"), ex.getFieldErrors());
    }

    // ---------- DTO bean validation (the same annotations @Valid runs in the controller) ----------

    @Test
    void dtoRequiresPetTypeTitleAndDate() {
        HealthRecordRequest empty = new HealthRecordRequest(null, null, "  ", null, null, null, null, null, null,
                null, null, null, null);
        assertEquals(Set.of("petId", "type", "title", "recordDate"), violatedFields(empty));
    }

    @Test
    void dtoLimitsTitleTo120Characters() {
        HealthRecordRequest ok = withTitle("x".repeat(120));
        HealthRecordRequest tooLong = withTitle("x".repeat(121));
        assertTrue(violatedFields(ok).isEmpty());
        assertEquals(Set.of("title"), violatedFields(tooLong));
    }

    @Test
    void dtoLimitsOptionalTextFields() {
        HealthRecordRequest r = new HealthRecordRequest(1L, RecordType.VET_VISIT, "Visit", TODAY,
                "d".repeat(4001), null, "v".repeat(101), "c".repeat(121), "g".repeat(501), "t".repeat(501),
                "m".repeat(301), null, "u".repeat(601));
        assertEquals(Set.of("details", "vetName", "clinicName", "diagnosis", "treatment", "medication",
                "attachmentUrl"), violatedFields(r));
    }

    // ---------- summary ----------

    @Test
    void summaryOfAnEmptyPet() {
        HealthSummaryResponse s = HealthRecordService.summarize(7L, List.of(), TODAY);
        assertEquals(7L, s.petId());
        assertTrue(s.allergies().isEmpty());
        assertEquals(0, s.totalRecords());
        for (RecordType t : RecordType.values()) {
            assertEquals(0L, s.countsByType().get(t), t.name());
        }
        assertNull(s.lastVetVisit());
        assertNull(s.nextFollowUp());
    }

    @Test
    void summaryOfAPetWithOnlyAllergies() {
        Pet pet = pet(1L, owner(1L));
        List<HealthRecord> list = List.of(
                record(pet, 1L, RecordType.ALLERGY, "Pollen", TODAY.minusDays(30), Severity.MILD, null),
                record(pet, 2L, RecordType.ALLERGY, "Penicillin", TODAY.minusDays(60), Severity.SEVERE, null),
                record(pet, 3L, RecordType.ALLERGY, "chicken", TODAY.minusDays(10), Severity.MODERATE, null),
                record(pet, 4L, RecordType.ALLERGY, "Beef", TODAY.minusDays(10), Severity.MODERATE, null));

        HealthSummaryResponse s = HealthRecordService.summarize(1L, list, TODAY);

        assertEquals(List.of("Penicillin", "Beef", "chicken", "Pollen"),
                s.allergies().stream().map(AllergyItem::title).toList());
        assertEquals(List.of(Severity.SEVERE, Severity.MODERATE, Severity.MODERATE, Severity.MILD),
                s.allergies().stream().map(AllergyItem::severity).toList());
        assertEquals("Luna", s.allergies().get(0).petName());
        assertEquals(4L, s.countsByType().get(RecordType.ALLERGY));
        assertEquals(0L, s.countsByType().get(RecordType.VET_VISIT));
        assertEquals(4, s.totalRecords());
        assertNull(s.lastVetVisit());
        assertNull(s.nextFollowUp());
    }

    @Test
    void summaryWithPastAndFutureFollowUps() {
        Pet pet = pet(1L, owner(1L));
        LocalDate latestVisit = TODAY.minusDays(3);
        List<HealthRecord> list = List.of(
                // newest vet visit, follow-up already passed
                record(pet, 1L, RecordType.VET_VISIT, "Check-up", latestVisit, null, TODAY.minusDays(1)),
                // older vet visit, follow-up far in the future
                record(pet, 2L, RecordType.VET_VISIT, "Dental", TODAY.minusDays(40), null, TODAY.plusDays(60)),
                // a treatment (newer than both visits) with the nearest future follow-up
                record(pet, 3L, RecordType.TREATMENT, "Antibiotics", TODAY, null, TODAY.plusDays(5)),
                record(pet, 4L, RecordType.MEDICAL_HISTORY, "Spayed", TODAY.minusDays(400), null, null));

        HealthSummaryResponse s = HealthRecordService.summarize(null, list, TODAY);

        assertNull(s.petId());
        assertEquals(latestVisit, s.lastVetVisit(), "only VET_VISIT records count as vet visits");
        assertEquals(TODAY.plusDays(5), s.nextFollowUp(), "earliest follow-up from today on");
        assertEquals(2L, s.countsByType().get(RecordType.VET_VISIT));
        assertEquals(1L, s.countsByType().get(RecordType.TREATMENT));
        assertEquals(1L, s.countsByType().get(RecordType.MEDICAL_HISTORY));
        assertEquals(0L, s.countsByType().get(RecordType.ALLERGY));
        assertEquals(4, s.totalRecords());
    }

    @Test
    void followUpTodayCountsAsNext() {
        Pet pet = pet(1L, owner(1L));
        List<HealthRecord> list = List.of(
                record(pet, 1L, RecordType.VET_VISIT, "A", TODAY.minusDays(10), null, TODAY),
                record(pet, 2L, RecordType.VET_VISIT, "B", TODAY.minusDays(20), null, TODAY.plusDays(2)));
        assertEquals(TODAY, HealthRecordService.summarize(1L, list, TODAY).nextFollowUp());
    }

    @Test
    void onlyPastFollowUpsGiveNoNextFollowUp() {
        Pet pet = pet(1L, owner(1L));
        List<HealthRecord> list = List.of(
                record(pet, 1L, RecordType.VET_VISIT, "A", TODAY.minusDays(10), null, TODAY.minusDays(1)));
        assertNull(HealthRecordService.summarize(1L, list, TODAY).nextFollowUp());
    }

    @Test
    void allergyWithoutSeverityFromSqlSortsLast() {
        Pet pet = pet(1L, owner(1L));
        List<HealthRecord> list = List.of(
                record(pet, 1L, RecordType.ALLERGY, "Unknown", TODAY, null, null),
                record(pet, 2L, RecordType.ALLERGY, "Dust", TODAY, Severity.MILD, null));
        assertEquals(List.of("Dust", "Unknown"),
                HealthRecordService.summarize(1L, list, TODAY).allergies().stream().map(AllergyItem::title).toList());
    }

    // ---------- attachment type check (no Cloudinary, no disk) ----------

    @Test
    void attachmentRejectsOtherTypesBeforeStoringAnything() {
        Fixture f = new Fixture();
        var gif = new org.springframework.mock.web.MockMultipartFile("file", "a.gif", "image/gif", new byte[] {1});
        ApiException ex = assertThrows(ApiException.class, () -> f.service.storeAttachment(gif));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());

        var fakePdf = new org.springframework.mock.web.MockMultipartFile("file", "a.pdf", "application/pdf",
                "<html>not a pdf</html>".getBytes());
        ex = assertThrows(ApiException.class, () -> f.service.storeAttachment(fakePdf));
        assertEquals("This file is not a valid PDF", ex.getMessage());

        var tooBig = new org.springframework.mock.web.MockMultipartFile("file", "a.pdf", "application/pdf",
                new byte[(int) HealthRecordService.MAX_ATTACHMENT_BYTES + 1]);
        ex = assertThrows(ApiException.class, () -> f.service.storeAttachment(tooBig));
        assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, ex.getStatus());
    }

    // ---------- ownership: another user's records and pets are a 404 ----------

    @Test
    void ownerCanReadOwnRecord() {
        Fixture f = new Fixture();
        HealthRecordResponse r = f.service.get(f.alice, f.aliceRecord.getId());
        assertEquals(f.aliceRecord.getId(), r.id());
        assertEquals("Luna", r.petName());
    }

    @Test
    void otherUserGetsNotFoundForGetUpdateAndDelete() {
        Fixture f = new Fixture();
        Long id = f.aliceRecord.getId();
        HealthRecordRequest req = request(RecordType.TREATMENT, TODAY, null, null, f.bobPet.getId());

        assertNotFound(() -> f.service.get(f.bob, id));
        assertNotFound(() -> f.service.update(f.bob, id, req));
        assertNotFound(() -> f.service.delete(f.bob, id));

        assertTrue(f.saved.isEmpty(), "nothing saved");
        assertTrue(f.deleted.isEmpty(), "nothing deleted");
        assertEquals("Ear drops", f.aliceRecord.getTitle(), "record untouched");
        assertSame(f.alicePet, f.aliceRecord.getPet());
    }

    @Test
    void creatingARecordForAnotherUsersPetIsRejected() {
        Fixture f = new Fixture();
        HealthRecordRequest req = request(RecordType.TREATMENT, TODAY, null, null, f.alicePet.getId());
        ApiException ex = assertThrows(ApiException.class, () -> f.service.create(f.bob, req));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        assertTrue(f.saved.isEmpty());
    }

    @Test
    void movingOwnRecordToAnotherUsersPetIsRejected() {
        Fixture f = new Fixture();
        HealthRecordRequest req = request(RecordType.TREATMENT, TODAY, null, null, f.bobPet.getId());
        assertNotFound(() -> f.service.update(f.alice, f.aliceRecord.getId(), req));
        assertTrue(f.saved.isEmpty());
        assertSame(f.alicePet, f.aliceRecord.getPet());
    }

    @Test
    void listAndSummaryForAnotherUsersPetAreNotFound() {
        Fixture f = new Fixture();
        assertNotFound(() -> f.service.list(f.bob, f.alicePet.getId(), null));
        assertNotFound(() -> f.service.list(f.bob, f.alicePet.getId(), RecordType.ALLERGY));
        assertNotFound(() -> f.service.summary(f.bob, f.alicePet.getId()));
    }

    @Test
    void listWithoutPetOnlyReturnsTheCallersRecords() {
        Fixture f = new Fixture();
        assertEquals(List.of(f.aliceRecord.getId()), f.service.list(f.alice, null, null).stream()
                .map(HealthRecordResponse::id).toList());
        assertTrue(f.service.list(f.bob, null, null).isEmpty());
        assertEquals(1, f.service.summary(f.alice, null).totalRecords());
        assertEquals(0, f.service.summary(f.bob, null).totalRecords());
    }

    @Test
    void ownerCanUpdateAndDeleteOwnRecord() {
        Fixture f = new Fixture();
        LocalDate today = f.service.today(); // the service uses the real clock in the app timezone
        HealthRecordRequest req = request(RecordType.TREATMENT, today, null, today.plusDays(3), f.alicePet.getId());
        HealthRecordResponse r = f.service.update(f.alice, f.aliceRecord.getId(), req);
        assertEquals("Title", r.title());
        assertEquals(3L, r.daysUntilFollowUp());
        assertEquals(1, f.saved.size());

        f.service.delete(f.alice, f.aliceRecord.getId());
        assertEquals(List.of(f.aliceRecord), f.deleted);
    }

    @Test
    void serviceRuleViolationSavesNothing() {
        Fixture f = new Fixture();
        HealthRecordRequest allergy = request(RecordType.ALLERGY, f.service.today(), null, null, f.alicePet.getId());
        InvalidRecordException ex = assertThrows(InvalidRecordException.class, () -> f.service.create(f.alice, allergy));
        assertEquals(Set.of("severity"), ex.getFieldErrors().keySet());
        assertTrue(f.saved.isEmpty());
    }

    // ---------- follow-up done ----------

    @Test
    void followUpDoneCanBeToggledOnAndOff() {
        Fixture f = new Fixture();
        f.aliceRecord.setFollowUpDate(f.service.today().plusDays(5));

        HealthRecordResponse on = f.service.setFollowUpDone(f.alice, f.aliceRecord.getId(), true);
        assertTrue(on.followUpDone());
        assertEquals(Boolean.TRUE, f.aliceRecord.getFollowUpDone());

        HealthRecordResponse off = f.service.setFollowUpDone(f.alice, f.aliceRecord.getId(), false);
        assertFalse(off.followUpDone());
        assertEquals(Boolean.FALSE, f.aliceRecord.getFollowUpDone());
        assertEquals(2, f.saved.size());
    }

    @Test
    void followUpDoneOnAnotherUsersRecordIsNotFound() {
        Fixture f = new Fixture();
        f.aliceRecord.setFollowUpDate(f.service.today().plusDays(5));
        assertNotFound(() -> f.service.setFollowUpDone(f.bob, f.aliceRecord.getId(), true));
        assertTrue(f.saved.isEmpty());
        assertFalse(f.aliceRecord.isFollowUpDoneFlag());
    }

    @Test
    void followUpDoneWithoutFollowUpDateIsBadRequest() {
        Fixture f = new Fixture(); // aliceRecord has no follow-up date
        ApiException ex = assertThrows(ApiException.class,
                () -> f.service.setFollowUpDone(f.alice, f.aliceRecord.getId(), true));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("This record has no follow-up date to mark as done", ex.getMessage());
        assertTrue(f.saved.isEmpty());
    }

    @Test
    void nullFollowUpDoneFromOldRowsCountsAsFalse() {
        Fixture f = new Fixture();
        f.aliceRecord.setFollowUpDone(null);
        assertFalse(f.aliceRecord.isFollowUpDoneFlag());
        assertFalse(f.service.get(f.alice, f.aliceRecord.getId()).followUpDone());
        assertFalse(new HealthRecord().isFollowUpDoneFlag(), "new records start as not done");
    }

    @Test
    void summaryIgnoresFollowUpsMarkedDone() {
        Pet pet = pet(1L, owner(1L));
        HealthRecord doneSoon = record(pet, 1L, RecordType.VET_VISIT, "A", TODAY.minusDays(10), null, TODAY.plusDays(2));
        doneSoon.setFollowUpDone(true);
        HealthRecord openLater = record(pet, 2L, RecordType.TREATMENT, "B", TODAY.minusDays(5), null, TODAY.plusDays(9));
        HealthRecord oldRowNull = record(pet, 3L, RecordType.VET_VISIT, "C", TODAY.minusDays(20), null, TODAY.plusDays(20));
        oldRowNull.setFollowUpDone(null); // a row from before the column existed

        assertEquals(TODAY.plusDays(9),
                HealthRecordService.summarize(1L, List.of(doneSoon, openLater, oldRowNull), TODAY).nextFollowUp());

        openLater.setFollowUpDone(true);
        oldRowNull.setFollowUpDone(true);
        assertNull(HealthRecordService.summarize(1L, List.of(doneSoon, openLater, oldRowNull), TODAY).nextFollowUp());
    }

    @Test
    void changingTheFollowUpDateResetsDoneButOtherEditsKeepIt() {
        Fixture f = new Fixture();
        LocalDate today = f.service.today();
        f.aliceRecord.setFollowUpDate(today.plusDays(5));
        f.aliceRecord.setFollowUpDone(true);
        Long id = f.aliceRecord.getId();
        Long petId = f.alicePet.getId();

        // Same follow-up date: still done
        f.service.update(f.alice, id, request(RecordType.TREATMENT, today, null, today.plusDays(5), petId));
        assertTrue(f.aliceRecord.isFollowUpDoneFlag());

        // New follow-up date: a new follow-up, not done yet
        f.service.update(f.alice, id, request(RecordType.TREATMENT, today, null, today.plusDays(8), petId));
        assertFalse(f.aliceRecord.isFollowUpDoneFlag());
    }

    // ---------- helpers ----------

    private static void assertNotFound(org.junit.jupiter.api.function.Executable call) {
        ApiException ex = assertThrows(ApiException.class, call);
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus(), ex.getMessage());
    }

    private static final Validator VALIDATOR = Validation.byDefaultProvider().configure()
            .messageInterpolator(new org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator())
            .buildValidatorFactory().getValidator();

    private static Set<String> violatedFields(HealthRecordRequest req) {
        return VALIDATOR.validate(req).stream()
                .map(ConstraintViolation::getPropertyPath)
                .map(Object::toString)
                .collect(Collectors.toSet());
    }

    private static HealthRecordRequest withTitle(String title) {
        return new HealthRecordRequest(1L, RecordType.TREATMENT, title, TODAY, null, null, null, null, null, null,
                null, null, null);
    }

    private static HealthRecordRequest request(RecordType type, LocalDate date, Severity severity, LocalDate followUp) {
        return request(type, date, severity, followUp, 1L);
    }

    private static HealthRecordRequest request(RecordType type, LocalDate date, Severity severity, LocalDate followUp,
                                               Long petId) {
        return new HealthRecordRequest(petId, type, "Title", date, null, severity, null, null, null, null, null,
                followUp, null);
    }

    private static User owner(Long id) {
        User u = new User();
        u.setId(id);
        u.setEmail("user" + id + "@example.com");
        return u;
    }

    private static Pet pet(Long id, User owner) {
        Pet p = new Pet();
        p.setId(id);
        p.setName(id == 1L ? "Luna" : "Rocky");
        p.setOwner(owner);
        return p;
    }

    private static HealthRecord record(Pet pet, Long id, RecordType type, String title, LocalDate date,
                                       Severity severity, LocalDate followUp) {
        HealthRecord r = new HealthRecord();
        r.setId(id);
        r.setPet(pet);
        r.setType(type);
        r.setTitle(title);
        r.setRecordDate(date);
        r.setSeverity(severity);
        r.setFollowUpDate(followUp);
        return r;
    }

    private static boolean sameUser(Object a, Object b) {
        return a instanceof User ua && b instanceof User ub && ua.getId().equals(ub.getId());
    }

    /**
     * Two users (Alice owns pet 1 and record 10, Bob owns pet 2). The fake repositories answer the owner-scoped
     * queries the way the JPQL does, and fail the test if the service calls an unscoped lookup like findById.
     */
    private static final class Fixture {
        final User alice = owner(1L);
        final User bob = owner(2L);
        final Pet alicePet = pet(1L, alice);
        final Pet bobPet = pet(2L, bob);
        final HealthRecord aliceRecord = record(alicePet, 10L, RecordType.TREATMENT, "Ear drops",
                TODAY.minusDays(2), null, null);
        final List<HealthRecord> saved = new ArrayList<>();
        final List<HealthRecord> deleted = new ArrayList<>();
        final PetRepository petRepo;
        final HealthRecordRepository repo;
        final HealthRecordService service;

        Fixture() {
            List<Pet> pets = List.of(alicePet, bobPet);
            petRepo = (PetRepository) Proxy.newProxyInstance(
                    PetRepository.class.getClassLoader(), new Class<?>[] {PetRepository.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "findByIdAndOwner" -> pets.stream()
                                .filter(p -> p.getId().equals(args[0]) && sameUser(p.getOwner(), args[1]))
                                .findFirst();
                        case "toString" -> "FakePetRepository";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        default -> throw new AssertionError("Unscoped pet lookup: " + method.getName());
                    });

            repo = (HealthRecordRepository) Proxy.newProxyInstance(
                    HealthRecordRepository.class.getClassLoader(), new Class<?>[] {HealthRecordRepository.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "findByIdAndOwner" -> aliceRecord.getId().equals(args[0])
                                && sameUser(aliceRecord.getPet().getOwner(), args[1])
                                ? Optional.of(aliceRecord) : Optional.empty();
                        case "findForOwner" -> sameUser(alice, args[0]) ? List.of(aliceRecord) : List.of();
                        case "findForOwnerAndPet", "findForOwnerAndPetAndType" ->
                                sameUser(alice, args[0]) && alicePet.getId().equals(args[1])
                                        ? List.of(aliceRecord) : List.of();
                        case "save", "saveAndFlush" -> {
                            saved.add((HealthRecord) args[0]);
                            yield args[0];
                        }
                        case "delete" -> {
                            deleted.add((HealthRecord) args[0]);
                            yield null;
                        }
                        case "toString" -> "FakeHealthRecordRepository";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        default -> throw new AssertionError("Unscoped record lookup: " + method.getName());
                    });

            AppProperties props = new AppProperties("http://localhost:3000", "http://localhost:8080",
                    "Asia/Dhaka", null, null, null, null, null);
            service = new HealthRecordService(repo, new PetService(petRepo, null, props), null, props);
        }
    }

    @Test
    void fakeRepositoriesRejectUnscopedLookups() {
        // Guards the fixture itself: if the service ever switched to findById, the ownership tests would fail.
        Fixture f = new Fixture();
        assertThrows(AssertionError.class, () -> f.repo.findById(10L));
        assertThrows(AssertionError.class, () -> f.repo.findAll());
        assertThrows(AssertionError.class, () -> f.petRepo.findById(1L));
        assertFalse(f.saved.contains(f.aliceRecord));
    }
}
