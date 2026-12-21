package com.pettis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pettis.auth.model.User;
import com.pettis.common.config.AppProperties;
import com.pettis.common.exception.ApiException;
import com.pettis.common.ratelimit.LostFoundSightingRateLimiter;
import com.pettis.lostfound.dto.PetReportDtos.PetReportRequest;
import com.pettis.lostfound.dto.PetReportDtos.PetReportResponse;
import com.pettis.lostfound.dto.PetReportDtos.ResolveRequest;
import com.pettis.lostfound.dto.PetSightingDtos.ActivityEvent;
import com.pettis.lostfound.dto.PetSightingDtos.ActivityType;
import com.pettis.lostfound.dto.PetSightingDtos.FollowUpRunResult;
import com.pettis.lostfound.dto.PetSightingDtos.SightingRequest;
import com.pettis.lostfound.dto.PetSightingDtos.TagMissingStatus;
import com.pettis.lostfound.exception.PetReportFieldException;
import com.pettis.lostfound.exception.PetSightingValidationException;
import com.pettis.lostfound.external.LostFoundWeatherProperties;
import com.pettis.lostfound.external.LostFoundWeatherService;
import com.pettis.lostfound.model.LostFoundResolvedReason;
import com.pettis.lostfound.model.PetReport;
import com.pettis.lostfound.model.PetReportGender;
import com.pettis.lostfound.model.PetReportSize;
import com.pettis.lostfound.model.PetReportStatus;
import com.pettis.lostfound.model.PetReportType;
import com.pettis.lostfound.model.PetSighting;
import com.pettis.lostfound.repository.LostFoundFollowUpRepository;
import com.pettis.lostfound.repository.LostFoundScanReadRepository;
import com.pettis.lostfound.repository.PetReportRepository;
import com.pettis.lostfound.repository.PetSightingRepository;
import com.pettis.lostfound.service.LostFoundFollowUpScheduler;
import com.pettis.lostfound.service.LostFoundLinkProperties;
import com.pettis.lostfound.service.LostFoundScanLinkService;
import com.pettis.lostfound.service.PetReportService;
import com.pettis.notifications.external.NotificationService;
import com.pettis.petid.model.Pet;
import com.pettis.petid.model.ScanAlert;
import com.pettis.petid.repository.PetRepository;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/**
 * QR scan + Lost &amp; Found link unit tests: plain JUnit, no Spring context, no database and no network.
 * Repositories are JDK proxies over in-memory lists (they filter like the real derived queries), ntfy is a
 * NotificationService subclass that records messages, and Open-Meteo is a fake fetcher.
 */
class LostFoundScanLinkUnitTests {

    private static final ZoneId DHAKA = ZoneId.of("Asia/Dhaka");
    private static final Instant T0 = Instant.parse("2026-03-10T03:00:00Z"); // 09:00 in Dhaka
    private static final AppProperties PROPS =
            new AppProperties("http://localhost:3000", null, "Asia/Dhaka", null, null, null, null, null);
    private static final String SALT = "unit-test-salt";
    private static final String IP = "203.0.113.7";

    private World w;

    @BeforeEach
    void setUp() {
        w = new World();
    }

    // =====================================================================
    // In-memory world: users, pets, reports, scans, sightings, ntfy
    // =====================================================================

    static final class World {
        final AtomicReference<Instant> now = new AtomicReference<>(T0);
        final List<Pet> pets = new ArrayList<>();
        final List<PetReport> reports = new ArrayList<>();
        final List<ScanAlert> scans = new ArrayList<>();
        final List<PetSighting> sightings = new ArrayList<>();
        final List<String[]> pushes = new ArrayList<>();
        final List<Long> markedFollowedUp = new ArrayList<>();
        /** Topics whose ntfy call throws, and whether every call reports "not delivered". */
        final List<String> throwingTopics = new ArrayList<>();
        boolean ntfyThrowsForAll;
        boolean ntfyDelivers = true;
        long nextId = 1000;

        final User owner = user(1, "Junaid");
        final User stranger = user(2, "Stranger");
        final Pet bruno = pet(10, owner, "Bruno", "PET-BRUNO1");
        final Pet milo = pet(11, owner, "Milo", "PET-MILO01");
        final Pet strangersCat = pet(20, stranger, "Kitty", "PET-KITTY1");

        final LostFoundLinkProperties linkProps = new LostFoundLinkProperties();

        World() {
            linkProps.setIpSalt(SALT);
        }

        Pet pet(long id, User o, String name, String tag) {
            Pet p = new Pet();
            p.setId(id);
            p.setOwner(o);
            p.setName(name);
            p.setSpecies("Dog");
            p.setAgeYears(3);
            p.setOwnerName(o.getFullName());
            p.setOwnerPhone("+8801712345345");
            p.setTagCode(tag);
            p.setPhotoUrl("https://img.example/" + name + ".jpg");
            p.setAlertsEnabled(true);
            pets.add(p);
            return p;
        }

        PetReport report(long id, User reporter, Long petId, PetReportType type, PetReportStatus status,
                         Instant createdAt) {
            PetReport r = new PetReport();
            r.setId(id);
            r.setReporter(reporter);
            r.setPetId(petId);
            r.setType(type);
            r.setStatus(status);
            r.setPetName(petId == null ? null : pets.stream().filter(p -> p.getId().equals(petId))
                    .findFirst().map(Pet::getName).orElse(null));
            r.setSpecies("Dog");
            r.setColor("Brown");
            r.setDescription("Brown lab with a red collar");
            r.setPhotoUrl("https://img.example/report-" + id + ".jpg");
            r.setEventDate(createdAt.atZone(DHAKA).toLocalDate());
            r.setLocationText("Mirpur 10, Dhaka");
            r.setLatitude(23.8070);
            r.setLongitude(90.3685);
            r.setContactName("Junaid");
            r.setContactPhone("+8801712345345");
            r.setContactEmail("owner@example.com");
            r.setCreatedAt(createdAt);
            r.setUpdatedAt(createdAt);
            if (status == PetReportStatus.RESOLVED) {
                r.setResolvedAt(createdAt.plus(Duration.ofDays(2)));
            }
            reports.add(r);
            return r;
        }

        ScanAlert scan(Pet pet, Instant at) {
            ScanAlert a = new ScanAlert();
            a.setId(nextId++);
            a.setPet(pet);
            a.setScannedAt(at);
            scans.add(a);
            return a;
        }

        PetSighting sighting(Pet pet, Instant at, String message) {
            PetSighting s = new PetSighting();
            s.setId(nextId++);
            s.setPetId(pet.getId());
            s.setTagCode(pet.getTagCode());
            s.setMessage(message);
            s.setCreatedAt(at);
            sightings.add(s);
            return s;
        }

        // ---------- fake repositories ----------

        PetRepository petRepo() {
            return fake(PetRepository.class, Map.of(
                    "findByTagCodeWithOwner", a -> pets.stream().filter(p -> p.getTagCode().equals(a[0])).findFirst(),
                    "findByIdAndOwner", a -> pets.stream().filter(p -> p.getId().equals(a[0])
                            && p.getOwner().getId().equals(((User) a[1]).getId())).findFirst()));
        }

        PetReportRepository reportRepo() {
            Map<String, Function<Object[], Object>> m = new HashMap<>();
            m.put("findByPetIdAndTypeAndStatusOrderByCreatedAtDesc", a -> reports.stream()
                    .filter(r -> Objects.equals(r.getPetId(), a[0]) && r.getType() == a[1] && r.getStatus() == a[2])
                    .sorted(Comparator.comparing(PetReport::getCreatedAt).reversed()).toList());
            m.put("findByIdAndReporter", a -> reports.stream().filter(r -> Objects.equals(r.getId(), a[0])
                    && r.getReporter().getId().equals(((User) a[1]).getId())).findFirst());
            m.put("countByReporterAndStatus", a -> reports.stream().filter(r ->
                    r.getReporter().getId().equals(((User) a[0]).getId()) && r.getStatus() == a[1]).count());
            m.put("save", a -> {
                PetReport r = (PetReport) a[0];
                if (r.getId() == null) {
                    r.setId(nextId++);
                    r.setCreatedAt(now.get());
                    r.setUpdatedAt(now.get());
                }
                if (!reports.contains(r)) {
                    reports.add(r);
                }
                return r;
            });
            return fake(PetReportRepository.class, m);
        }

        LostFoundScanReadRepository scanRepo() {
            return fake(LostFoundScanReadRepository.class, Map.of(
                    "findTop200ByPetIdAndScannedAtGreaterThanEqualOrderByScannedAtDesc", a -> scansOf(a[0]).stream()
                            .filter(s -> !s.getScannedAt().isBefore((Instant) a[1])).toList(),
                    "findFirstByPetIdOrderByScannedAtDesc", a -> scansOf(a[0]).stream().findFirst(),
                    "existsByPetIdAndScannedAtGreaterThanEqual", a -> scansOf(a[0]).stream()
                            .anyMatch(s -> !s.getScannedAt().isBefore((Instant) a[1]))));
        }

        private List<ScanAlert> scansOf(Object petId) {
            return scans.stream().filter(s -> s.getPet().getId().equals(petId))
                    .sorted(Comparator.comparing(ScanAlert::getScannedAt).reversed()).toList();
        }

        PetSightingRepository sightingRepo() {
            Map<String, Function<Object[], Object>> m = new HashMap<>();
            m.put("save", a -> {
                PetSighting s = (PetSighting) a[0];
                if (s.getId() == null) {
                    s.setId(nextId++);
                }
                if (!sightings.contains(s)) {
                    sightings.add(s);
                }
                return s;
            });
            m.put("saveAll", a -> new ArrayList<>((Collection<?>) a[0]));
            m.put("findTop200ByPetIdAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc", a -> sightingsOf(a[0]).stream()
                    .filter(s -> !s.getCreatedAt().isBefore((Instant) a[1])).toList());
            m.put("findTop200ByReportIdOrderByCreatedAtDesc", a -> sightings.stream()
                    .filter(s -> Objects.equals(s.getReportId(), a[0]))
                    .sorted(Comparator.comparing(PetSighting::getCreatedAt).reversed()).toList());
            m.put("findFirstByPetIdOrderByCreatedAtDesc", a -> sightingsOf(a[0]).stream().findFirst());
            m.put("existsByPetIdAndCreatedAtGreaterThanEqual", a -> sightingsOf(a[0]).stream()
                    .anyMatch(s -> !s.getCreatedAt().isBefore((Instant) a[1])));
            return fake(PetSightingRepository.class, m);
        }

        private List<PetSighting> sightingsOf(Object petId) {
            return sightings.stream().filter(s -> s.getPetId().equals(petId))
                    .sorted(Comparator.comparing(PetSighting::getCreatedAt).reversed()).toList();
        }

        LostFoundFollowUpRepository followUpRepo() {
            return fake(LostFoundFollowUpRepository.class, Map.of(
                    "findByTypeAndStatusCreatedBefore", a -> reports.stream().filter(r -> r.getType() == a[0]
                            && r.getStatus() == a[1] && r.getCreatedAt().isBefore((Instant) a[2])).toList(),
                    "findByReporterAndTypeAndStatus", a -> reports.stream().filter(r ->
                            r.getReporter().getId().equals(((User) a[0]).getId()) && r.getType() == a[1]
                                    && r.getStatus() == a[2]).toList(),
                    "findPetIdsByReporterAndTypeAndStatus", a -> reports.stream().filter(r ->
                            r.getReporter().getId().equals(((User) a[0]).getId()) && r.getType() == a[1]
                                    && r.getStatus() == a[2] && r.getPetId() != null)
                            .map(PetReport::getPetId).distinct().toList(),
                    "markFollowedUp", a -> {
                        markedFollowedUp.add((Long) a[0]);
                        reports.stream().filter(r -> r.getId().equals(a[0]))
                                .forEach(r -> r.setLastFollowUpAt((Instant) a[1]));
                        return 1;
                    }));
        }

        NotificationService ntfy() {
            return new NotificationService(PROPS) {
                @Override
                public boolean send(String topic, String title, String message, String clickUrl, String tags) {
                    if (ntfyThrowsForAll || throwingTopics.contains(topic)) {
                        throw new IllegalStateException("ntfy is down");
                    }
                    pushes.add(new String[] {topic, title, message, clickUrl});
                    return ntfyDelivers;
                }
            };
        }

        PetReportService reportService() {
            return new PetReportService(reportRepo(), petRepo(), PROPS);
        }

        LostFoundScanLinkService link() {
            return new LostFoundScanLinkService(petRepo(), reportRepo(), reportService(), sightingRepo(), scanRepo(),
                    followUpRepo(), ntfy(), PROPS, linkProps, now::get);
        }

        LostFoundFollowUpScheduler scheduler(LostFoundWeatherService weather) {
            return new LostFoundFollowUpScheduler(followUpRepo(), scanRepo(), sightingRepo(), ntfy(), weather,
                    PROPS, linkProps, now::get);
        }

        LostFoundFollowUpScheduler scheduler() {
            return scheduler(offlineWeather());
        }

        LostFoundWeatherService offlineWeather() {
            return new LostFoundWeatherService(new LostFoundWeatherProperties(), now::get, uri -> {
                throw new IllegalStateException("no network in unit tests");
            });
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T fake(Class<T> type, Map<String, Function<Object[], Object>> impl) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "toString":
                    return "Fake" + type.getSimpleName();
                case "hashCode":
                    return System.identityHashCode(proxy);
                case "equals":
                    return proxy == args[0];
                default:
                    Function<Object[], Object> f = impl.get(method.getName());
                    if (f == null) {
                        throw new UnsupportedOperationException(method.getName());
                    }
                    return f.apply(args);
            }
        });
    }

    private static User user(long id, String name) {
        User u = new User();
        u.setId(id);
        u.setFullName(name);
        u.setEmail(name.toLowerCase() + "@example.com");
        u.setNtfyTopic("pettis-topic-" + id);
        return u;
    }

    private static SightingRequest sighting(String message) {
        return new SightingRequest(message, "Rahim", "+880 1811 222333", "rahim@example.com", 23.81, 90.41,
                "Near Mirpur 10 circle", null);
    }

    private static PetReportRequest missingRequest(Long petId) {
        return new PetReportRequest(PetReportType.MISSING, petId, "Bruno", "Dog", "Labrador", "Brown",
                PetReportSize.MEDIUM, PetReportGender.MALE, 3, "Friendly dog with a red collar", null, null,
                LocalDate.of(2026, 3, 9), "Mirpur 10, Dhaka", null, null, "Junaid", "+880 1712 345345", null);
    }

    // =====================================================================
    // Missing status by tag (public)
    // =====================================================================

    @Test
    void missingStatusForPetWithOpenReportShowsPhotoDescriptionDateAndArea() {
        PetReport r = w.report(1, w.owner, w.bruno.getId(), PetReportType.MISSING, PetReportStatus.OPEN, T0);
        TagMissingStatus s = w.link().missingStatusByTag("pet-bruno1 ");
        assertTrue(s.missing());
        assertEquals(r.getId(), s.reportId());
        assertEquals("Bruno", s.petName());
        assertEquals(r.getPhotoUrl(), s.petPhotoUrl());
        assertEquals(r.getDescription(), s.description());
        assertEquals(r.getEventDate(), s.missingSince());
        assertEquals("Mirpur 10, Dhaka", s.lastSeenLocationText());
    }

    @Test
    void missingStatusFallsBackToThePetPhotoWhenTheReportHasNone() {
        PetReport r = w.report(1, w.owner, w.bruno.getId(), PetReportType.MISSING, PetReportStatus.OPEN, T0);
        r.setPhotoUrl(null);
        assertEquals(w.bruno.getPhotoUrl(), w.link().missingStatusByTag("PET-BRUNO1").petPhotoUrl());
    }

    @Test
    void missingStatusForResolvedReportIsNotMissingAndHidesDetails() {
        w.report(1, w.owner, w.bruno.getId(), PetReportType.MISSING, PetReportStatus.RESOLVED, T0);
        TagMissingStatus s = w.link().missingStatusByTag("PET-BRUNO1");
        assertNotMissing(s);
    }

    @Test
    void missingStatusWithNoReportIsNotMissingAndHidesDetails() {
        assertNotMissing(w.link().missingStatusByTag("PET-BRUNO1"));
    }

    @Test
    void foundTypeReportsAndOtherUsersReportsNeverMarkAPetMissing() {
        w.report(1, w.owner, w.bruno.getId(), PetReportType.FOUND, PetReportStatus.OPEN, T0);
        // A report by someone else that names Bruno's id is ignored (only the pet's owner can mark it missing)
        w.report(2, w.stranger, w.bruno.getId(), PetReportType.MISSING, PetReportStatus.OPEN, T0);
        assertNotMissing(w.link().missingStatusByTag("PET-BRUNO1"));
    }

    private static void assertNotMissing(TagMissingStatus s) {
        assertFalse(s.missing());
        assertNull(s.reportId());
        assertEquals("Bruno", s.petName()); // the public QR page already shows the name
        assertNull(s.petPhotoUrl());
        assertNull(s.description());
        assertNull(s.missingSince());
        assertNull(s.lastSeenLocationText());
    }

    @Test
    void unknownOrBlankTagGives404WithGenericMessage() {
        LostFoundScanLinkService link = w.link();
        for (String tag : new String[] {"PET-NOPE00", " ", "X".repeat(41)}) {
            ApiException e = assertThrows(ApiException.class, () -> link.missingStatusByTag(tag));
            assertEquals(HttpStatus.NOT_FOUND, e.getStatus());
            assertEquals(LostFoundScanLinkService.TAG_NOT_FOUND, e.getMessage());
        }
    }

    @Test
    void tagMissingStatusHasNoOwnerOrContactFields() {
        List<String> fields = java.util.Arrays.stream(TagMissingStatus.class.getRecordComponents())
                .map(c -> c.getName().toLowerCase()).toList();
        assertTrue(fields.stream().noneMatch(f -> f.contains("email") || f.contains("phone")
                || f.contains("contact") || f.contains("owner")), fields.toString());
    }

    // =====================================================================
    // Sightings (public)
    // =====================================================================

    @Test
    void sightingIsSavedLinkedToOpenReportAndOwnerIsNotified() {
        PetReport r = w.report(1, w.owner, w.bruno.getId(), PetReportType.MISSING, PetReportStatus.OPEN, T0);
        assertTrue(w.link().submitSighting("PET-BRUNO1", sighting("I found him near the mosque"), IP));

        assertEquals(1, w.sightings.size());
        PetSighting s = w.sightings.get(0);
        assertEquals(w.bruno.getId(), s.getPetId());
        assertEquals(r.getId(), s.getReportId());
        assertEquals("PET-BRUNO1", s.getTagCode());
        assertFalse(s.isSeenByOwner());

        assertEquals(1, w.pushes.size());
        String[] push = w.pushes.get(0);
        assertEquals("pettis-topic-1", push[0]);
        assertEquals("Someone found Bruno!", push[1]);
        assertTrue(push[2].contains("I found him near the mosque"), push[2]);
        assertTrue(push[2].contains("Near Mirpur 10 circle"), push[2]);
        assertTrue(push[2].contains("https://www.google.com/maps?q=23.810000,90.410000"), push[2]);
        assertFalse(push[2].contains("1811"), "the finder's phone is not sent through ntfy");
        assertEquals("http://localhost:3000/lost-found/1#activity", push[3]);
    }

    @Test
    void sightingWithoutOpenReportHasNoReportIdAndADifferentTitle() {
        assertTrue(w.link().submitSighting("PET-BRUNO1",
                new SightingRequest("Saw this dog", null, null, null, null, null, null, ""), IP));
        assertNull(w.sightings.get(0).getReportId());
        assertEquals("Someone reports seeing Bruno", w.pushes.get(0)[1]);
        assertFalse(w.pushes.get(0)[2].contains("maps"), "no map link without coordinates");
    }

    @Test
    void honeypotIsSilentlyIgnored() {
        w.report(1, w.owner, w.bruno.getId(), PetReportType.MISSING, PetReportStatus.OPEN, T0);
        // Even an otherwise invalid request: a bot learns nothing from a validation error
        SightingRequest bot = new SightingRequest("", null, null, "not-an-email", 999.0, null, null,
                "http://spam.example");
        assertFalse(w.link().submitSighting("PET-BRUNO1", bot, IP));
        assertFalse(w.link().submitSighting("PET-NOPE00", bot, IP)); // not even a 404
        assertTrue(w.sightings.isEmpty());
        assertTrue(w.pushes.isEmpty());
    }

    @Test
    void sightingRateLimitPerTagPerClient() {
        LostFoundScanLinkService link = w.link();
        for (int i = 0; i < LostFoundSightingRateLimiter.PER_TAG_PER_CLIENT; i++) {
            assertTrue(link.submitSighting("PET-BRUNO1", sighting("msg " + i), IP));
        }
        ApiException e = assertThrows(ApiException.class,
                () -> link.submitSighting("PET-BRUNO1", sighting("one more"), IP));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, e.getStatus());
        assertEquals(LostFoundSightingRateLimiter.TOO_MANY_FOR_TAG, e.getMessage());
        // Another tag from the same client, and the same tag from another client, still work
        assertTrue(link.submitSighting("PET-MILO01", sighting("milo"), IP));
        assertTrue(link.submitSighting("PET-BRUNO1", sighting("other person"), "198.51.100.9"));
        // After an hour the window has passed
        w.now.set(T0.plus(Duration.ofMinutes(61)));
        assertTrue(link.submitSighting("PET-BRUNO1", sighting("later"), IP));
        assertEquals(LostFoundSightingRateLimiter.PER_TAG_PER_CLIENT + 3, w.sightings.size());
    }

    @Test
    void sightingRateLimitPerClientAcrossTags() {
        LostFoundScanLinkService link = w.link();
        String[] tags = {"PET-BRUNO1", "PET-MILO01", "PET-KITTY1", "PET-NOPE01", "PET-NOPE02"};
        int accepted = 0;
        for (String tag : tags) {
            for (int i = 0; i < 4; i++) { // 5 tags x 4 = 20 attempts, under the per-tag limit
                try {
                    link.submitSighting(tag, sighting("msg"), IP);
                } catch (ApiException e) {
                    assertEquals(HttpStatus.NOT_FOUND, e.getStatus()); // unknown tags still count
                }
                accepted++;
            }
        }
        assertEquals(LostFoundSightingRateLimiter.PER_CLIENT, accepted);
        ApiException e = assertThrows(ApiException.class,
                () -> link.submitSighting("PET-BRUNO1", sighting("21st"), IP));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, e.getStatus());
        assertEquals(LostFoundSightingRateLimiter.TOO_MANY_FROM_CLIENT, e.getMessage());
    }

    @Test
    void notificationFailureNeverFailsTheRequest() {
        w.report(1, w.owner, w.bruno.getId(), PetReportType.MISSING, PetReportStatus.OPEN, T0);
        w.ntfyThrowsForAll = true;
        assertTrue(w.link().submitSighting("PET-BRUNO1", sighting("found him"), IP));
        assertEquals(1, w.sightings.size());

        w.ntfyThrowsForAll = false;
        w.ntfyDelivers = false; // ntfy reachable but refused
        assertTrue(w.link().submitSighting("PET-BRUNO1", sighting("found him again"), IP));
        assertEquals(2, w.sightings.size());
    }

    @Test
    void sightingValidationReturnsFieldErrors() {
        LostFoundScanLinkService link = w.link();
        PetSightingValidationException e = assertThrows(PetSightingValidationException.class,
                () -> link.submitSighting("PET-BRUNO1",
                        new SightingRequest("  ", "x".repeat(101), "abc", "nope", 23.8, null, "y".repeat(201), null),
                        IP));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        assertEquals(java.util.Set.of("message", "finderName", "finderPhone", "finderEmail", "longitude",
                "locationText"), e.getFieldErrors().keySet());

        assertThrows(PetSightingValidationException.class, () -> link.submitSighting("PET-BRUNO1",
                new SightingRequest("m".repeat(501), null, null, null, null, null, null, null), IP));
        assertThrows(PetSightingValidationException.class, () -> link.submitSighting("PET-BRUNO1",
                new SightingRequest("hi", null, null, null, 91.0, 10.0, null, null), IP));
        assertThrows(PetSightingValidationException.class, () -> link.submitSighting("PET-BRUNO1", null, IP));
        assertTrue(w.sightings.isEmpty());
    }

    @Test
    void controlCharactersAreStrippedAndTextStaysPlain() {
        w.link().submitSighting("PET-BRUNO1", new SightingRequest("Hi\u0000 there‮\r\n<b>dog</b>\u0007",
                "Ra\u0008him\n", null, null, null, null, "Road\t12", null), IP);
        PetSighting s = w.sightings.get(0);
        assertEquals("Hi there\n<b>dog</b>", s.getMessage()); // kept as plain text, rendered escaped by React
        assertEquals("Rahim", s.getFinderName());
        assertEquals("Road 12", s.getLocationText());
    }

    @Test
    void ipIsStoredOnlyAsSaltedHash() throws IllegalAccessException {
        w.link().submitSighting("PET-BRUNO1", sighting("found"), IP);
        PetSighting s = w.sightings.get(0);
        String hash = s.getClientIpHash();
        assertEquals(64, hash.length());
        assertTrue(hash.matches("[0-9a-f]{64}"));
        assertEquals(LostFoundScanLinkService.hashIp(SALT, IP), hash);
        assertNotEquals(LostFoundScanLinkService.hashIp("other-salt", IP), hash);
        assertNotEquals(LostFoundScanLinkService.hashIp(SALT, "198.51.100.9"), hash);
        // No field of the stored sighting contains the raw IP
        for (Field f : PetSighting.class.getDeclaredFields()) {
            f.setAccessible(true);
            Object v = f.get(s);
            assertFalse(v != null && v.toString().contains(IP), f.getName());
        }
    }

    @Test
    void clientIpComesFromFirstForwardedForValue() {
        assertEquals("203.0.113.7", LostFoundScanLinkService.resolveClientIp("203.0.113.7, 172.68.1.1", "127.0.0.1"));
        assertEquals("127.0.0.1", LostFoundScanLinkService.resolveClientIp(null, "127.0.0.1"));
        assertEquals("127.0.0.1", LostFoundScanLinkService.resolveClientIp("  ", "127.0.0.1"));
    }

    // =====================================================================
    // Activity timeline (owner)
    // =====================================================================

    @Test
    void activityMergesAndSortsEventsNewestFirstAndMarksSightingsSeen() {
        PetReport r = w.report(1, w.owner, w.bruno.getId(), PetReportType.MISSING, PetReportStatus.OPEN, T0);
        w.scan(w.bruno, T0.minus(Duration.ofHours(5)));          // before the report: left out
        ScanAlert scan = w.scan(w.bruno, T0.plus(Duration.ofHours(1)));
        scan.setLatitude(23.80);
        scan.setLongitude(90.36);
        w.scan(w.milo, T0.plus(Duration.ofHours(2)));            // another pet: left out
        w.scan(w.strangersCat, T0.plus(Duration.ofHours(2)));    // another user's pet: left out
        PetSighting s = w.sighting(w.bruno, T0.plus(Duration.ofHours(3)), "Saw him at the bazaar");
        s.setFinderPhone("+8801811222333");
        w.sighting(w.milo, T0.plus(Duration.ofHours(4)), "Milo, not Bruno");

        List<ActivityEvent> events = w.link().activity(r.getId(), w.owner);
        assertEquals(List.of(ActivityType.SIGHTING, ActivityType.SCAN, ActivityType.REPORT_CREATED),
                events.stream().map(ActivityEvent::type).toList());
        assertEquals("Saw him at the bazaar", events.get(0).message());
        assertEquals("+8801811222333", events.get(0).finderPhone());
        assertEquals(Boolean.FALSE, events.get(0).seenByOwner()); // shown as "New" this time
        assertEquals(23.80, events.get(1).latitude());
        assertEquals(T0, events.get(2).at());

        assertTrue(s.isSeenByOwner(), "opening the activity marks sightings as seen");
        assertEquals(Boolean.TRUE, w.link().activity(r.getId(), w.owner).get(0).seenByOwner());
    }

    @Test
    void activityOfAnotherUsersReportIs404() {
        PetReport r = w.report(1, w.owner, w.bruno.getId(), PetReportType.MISSING, PetReportStatus.OPEN, T0);
        PetSighting s = w.sighting(w.bruno, T0.plus(Duration.ofHours(1)), "hello");
        ApiException e = assertThrows(ApiException.class, () -> w.link().activity(r.getId(), w.stranger));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatus());
        assertFalse(s.isSeenByOwner());
    }

    @Test
    void activityOfResolvedReportEndsWithFoundAndLeavesOutLaterEvents() {
        PetReport r = w.report(1, w.owner, w.bruno.getId(), PetReportType.MISSING, PetReportStatus.RESOLVED, T0);
        r.setEventDate(LocalDate.of(2026, 3, 7)); // last seen 3 days before the report
        r.setResolvedReason(LostFoundResolvedReason.FOUND_VIA_QR_SCAN);
        w.scan(w.bruno, T0.plus(Duration.ofHours(1)));
        w.scan(w.bruno, r.getResolvedAt().plus(Duration.ofHours(1))); // after found: left out

        List<ActivityEvent> events = w.link().activity(r.getId(), w.owner);
        assertEquals(List.of(ActivityType.FOUND, ActivityType.SCAN, ActivityType.REPORT_CREATED),
                events.stream().map(ActivityEvent::type).toList());
        assertEquals(LostFoundResolvedReason.FOUND_VIA_QR_SCAN, events.get(0).reason());
        assertEquals(5L, events.get(0).daysMissing()); // 7 Mar -> 12 Mar
    }

    @Test
    void missingPetIdsAreOnlyTheUsersPetsWithOpenMissingReports() {
        w.report(1, w.owner, w.bruno.getId(), PetReportType.MISSING, PetReportStatus.OPEN, T0);
        w.report(2, w.owner, w.milo.getId(), PetReportType.MISSING, PetReportStatus.RESOLVED, T0);
        w.report(3, w.stranger, w.strangersCat.getId(), PetReportType.MISSING, PetReportStatus.OPEN, T0);
        assertEquals(List.of(w.bruno.getId()), w.link().missingPetIds(w.owner));
        assertEquals(List.of(w.strangersCat.getId()), w.link().missingPetIds(w.stranger));
    }

    @Test
    void openMissingReportIdIsOnlyForTheOwner() {
        PetReport r = w.report(1, w.owner, w.bruno.getId(), PetReportType.MISSING, PetReportStatus.OPEN, T0);
        assertEquals(r.getId(), w.link().openMissingReportId(w.owner, w.bruno.getId()));
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class,
                () -> w.link().openMissingReportId(w.stranger, w.bruno.getId())).getStatus());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class,
                () -> w.link().openMissingReportId(w.owner, w.milo.getId())).getStatus());
    }

    // =====================================================================
    // One open missing report per pet, resolving
    // =====================================================================

    @Test
    void onlyOneOpenMissingReportPerPet() {
        PetReportService svc = w.reportService();
        PetReportResponse first = svc.create(w.owner, missingRequest(w.bruno.getId()));
        PetReportFieldException e = assertThrows(PetReportFieldException.class,
                () -> svc.create(w.owner, missingRequest(w.bruno.getId())));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        assertTrue(e.getMessage().startsWith(PetReportService.OPEN_MISSING_EXISTS), e.getMessage());
        assertTrue(e.getMessage().contains("#" + first.id()), e.getMessage());
        assertEquals(java.util.Set.of("petId"), e.getFieldErrors().keySet());

        // Other pets and reports without a pet are not affected
        assertNotNull(svc.create(w.owner, missingRequest(w.milo.getId())));
        assertNotNull(svc.create(w.owner, missingRequest(null)));

        // Once the first is resolved a new one may be opened, and the old one cannot be reopened beside it
        svc.setResolved(w.owner, first.id(), true);
        PetReportResponse second = svc.create(w.owner, missingRequest(w.bruno.getId()));
        assertNotNull(second);
        assertThrows(PetReportFieldException.class, () -> svc.setResolved(w.owner, first.id(), false));
    }

    @Test
    void resolveDefaultsToFoundViaQrScanWhenTheTagWasScannedAfterTheReport() {
        PetReport r = w.report(1, w.owner, w.bruno.getId(), PetReportType.MISSING, PetReportStatus.OPEN, T0);
        w.scan(w.bruno, T0.plus(Duration.ofHours(2)));
        w.now.set(T0.plus(Duration.ofDays(1)));
        PetReportResponse res = w.link().resolve(w.owner, r.getId(), new ResolveRequest(true, null, null));
        assertEquals(PetReportStatus.RESOLVED, res.status());
        assertEquals(LostFoundResolvedReason.FOUND_VIA_QR_SCAN, res.resolvedReason());
        assertNotNull(res.resolvedAt());
    }

    @Test
    void resolveDefaultsToFoundViaQrScanWhenAFinderWroteIn() {
        PetReport r = w.report(1, w.owner, w.bruno.getId(), PetReportType.MISSING, PetReportStatus.OPEN, T0);
        w.sighting(w.bruno, T0.plus(Duration.ofHours(2)), "found");
        assertEquals(LostFoundResolvedReason.FOUND_VIA_QR_SCAN,
                w.link().resolve(w.owner, r.getId(), new ResolveRequest(true, null, null)).resolvedReason());
    }

    @Test
    void resolveDefaultsToFoundOtherWayWithoutActivityAfterTheReport() {
        PetReport r = w.report(1, w.owner, w.bruno.getId(), PetReportType.MISSING, PetReportStatus.OPEN, T0);
        w.scan(w.bruno, T0.minus(Duration.ofHours(2)));  // before the report
        w.scan(w.milo, T0.plus(Duration.ofHours(2)));    // another pet
        assertEquals(LostFoundResolvedReason.FOUND_OTHER_WAY,
                w.link().resolve(w.owner, r.getId(), new ResolveRequest(true, null, null)).resolvedReason());
    }

    @Test
    void resolveKeepsAnExplicitReasonAndNoteAndReopenClearsThem() {
        PetReport r = w.report(1, w.owner, w.bruno.getId(), PetReportType.MISSING, PetReportStatus.OPEN, T0);
        w.scan(w.bruno, T0.plus(Duration.ofHours(2)));
        LostFoundScanLinkService link = w.link();
        PetReportResponse res = link.resolve(w.owner, r.getId(),
                new ResolveRequest(true, LostFoundResolvedReason.NO_LONGER_MISSING, "  He came home\u0000 by himself "));
        assertEquals(LostFoundResolvedReason.NO_LONGER_MISSING, res.resolvedReason());
        assertEquals("He came home by himself", res.resolvedNote());

        PetReportResponse reopened = link.resolve(w.owner, r.getId(), new ResolveRequest(false, null, "ignored"));
        assertEquals(PetReportStatus.OPEN, reopened.status());
        assertNull(reopened.resolvedAt());
        assertNull(reopened.resolvedReason());
        assertNull(reopened.resolvedNote());
        assertNull(reopened.daysMissing());
    }

    @Test
    void resolveOfAnotherUsersReportIs404() {
        PetReport r = w.report(1, w.owner, w.bruno.getId(), PetReportType.MISSING, PetReportStatus.OPEN, T0);
        LostFoundScanLinkService link = w.link();
        for (boolean resolved : new boolean[] {true, false}) {
            ApiException e = assertThrows(ApiException.class,
                    () -> link.resolve(w.stranger, r.getId(), new ResolveRequest(resolved, null, null)));
            assertEquals(HttpStatus.NOT_FOUND, e.getStatus());
        }
        assertEquals(PetReportStatus.OPEN, r.getStatus());
    }

    @Test
    void aScanAloneNeverResolvesAndTheQrStatusClearsAfterResolve() {
        PetReport r = w.report(1, w.owner, w.bruno.getId(), PetReportType.MISSING, PetReportStatus.OPEN, T0);
        LostFoundScanLinkService link = w.link();
        w.scan(w.bruno, T0.plus(Duration.ofHours(1)));
        link.submitSighting("PET-BRUNO1", sighting("found"), IP);
        assertTrue(link.missingStatusByTag("PET-BRUNO1").missing());
        assertEquals(PetReportStatus.OPEN, r.getStatus());

        link.resolve(w.owner, r.getId(), new ResolveRequest(true, null, null));
        assertFalse(link.missingStatusByTag("PET-BRUNO1").missing());
    }

    @Test
    void daysMissingCountsFromLastSeenDateToResolvedDate() {
        PetReport r = new PetReport();
        r.setEventDate(LocalDate.of(2026, 3, 1));
        r.setCreatedAt(Instant.parse("2026-03-02T00:00:00Z"));
        assertNull(PetReportService.daysMissing(r, DHAKA));
        r.setResolvedAt(Instant.parse("2026-03-05T20:00:00Z")); // 6 Mar 02:00 in Dhaka
        assertEquals(5L, PetReportService.daysMissing(r, DHAKA));
    }

    // =====================================================================
    // Follow-up reminder
    // =====================================================================

    @Test
    void followUpPicksOnlyOldInactiveOpenMissingReports() {
        Instant now = T0.plus(Duration.ofDays(10));
        w.now.set(now);
        PetReport due = w.report(1, w.owner, w.bruno.getId(), PetReportType.MISSING, PetReportStatus.OPEN,
                now.minus(Duration.ofDays(5)));
        PetReport tooNew = w.report(2, w.owner, null, PetReportType.MISSING, PetReportStatus.OPEN,
                now.minus(Duration.ofDays(2)));
        Pet rex = w.pet(12, w.owner, "Rex", "PET-REX001");
        PetReport recentScan = w.report(3, w.owner, rex.getId(), PetReportType.MISSING, PetReportStatus.OPEN,
                now.minus(Duration.ofDays(6)));
        w.scan(rex, now.minus(Duration.ofDays(1)));
        Pet luna = w.pet(13, w.owner, "Luna", "PET-LUNA01");
        PetReport recentSighting = w.report(4, w.owner, luna.getId(), PetReportType.MISSING, PetReportStatus.OPEN,
                now.minus(Duration.ofDays(6)));
        w.sighting(luna, now.minus(Duration.ofHours(30)), "seen");
        PetReport resolved = w.report(5, w.owner, w.milo.getId(), PetReportType.MISSING, PetReportStatus.RESOLVED,
                now.minus(Duration.ofDays(9)));
        PetReport foundType = w.report(6, w.owner, null, PetReportType.FOUND, PetReportStatus.OPEN,
                now.minus(Duration.ofDays(9)));

        FollowUpRunResult result = w.scheduler().runForAll();
        assertEquals(1, result.sent());
        assertEquals(List.of(due.getId()), w.markedFollowedUp);
        assertEquals(now, due.getLastFollowUpAt());
        for (PetReport other : List.of(tooNew, recentScan, recentSighting, resolved, foundType)) {
            assertNull(other.getLastFollowUpAt(), "report " + other.getId());
        }
        String[] push = w.pushes.get(0);
        assertEquals("pettis-topic-1", push[0]);
        assertEquals("No new sightings for Bruno in 5 days", push[1]);
        assertTrue(push[2].contains("shelters"), push[2]);
        assertTrue(push[2].contains("posters"), push[2]);
        assertTrue(push[2].contains("http://localhost:3000/lost-found/1"), push[2]);
        assertFalse(push[2].contains("Search conditions"), "weather fails silently");
    }

    @Test
    void followUpRespectsLastFollowUpAtSoAtMostOnceEveryThreeDays() {
        Instant now = T0.plus(Duration.ofDays(10));
        w.now.set(now);
        PetReport recent = w.report(1, w.owner, w.bruno.getId(), PetReportType.MISSING, PetReportStatus.OPEN,
                now.minus(Duration.ofDays(8)));
        recent.setLastFollowUpAt(now.minus(Duration.ofDays(2)));
        PetReport old = w.report(2, w.owner, w.milo.getId(), PetReportType.MISSING, PetReportStatus.OPEN,
                now.minus(Duration.ofDays(8)));
        old.setLastFollowUpAt(now.minus(Duration.ofDays(4)));

        LostFoundFollowUpScheduler scheduler = w.scheduler();
        assertEquals(1, scheduler.runForAll().sent());
        assertEquals(List.of(old.getId()), w.markedFollowedUp);
        // Running again the same day (or the next) sends nothing more
        assertEquals(0, scheduler.runForAll().sent());
        w.now.set(now.plus(Duration.ofDays(1)));
        assertEquals(1, scheduler.runForAll().sent()); // only "recent" is now 3 days past its last reminder
        assertEquals(List.of(old.getId(), recent.getId()), w.markedFollowedUp);
    }

    @Test
    void followUpKeepsGoingAfterOneFailure() {
        Instant now = T0.plus(Duration.ofDays(10));
        w.now.set(now);
        PetReport broken = w.report(1, w.stranger, w.strangersCat.getId(), PetReportType.MISSING,
                PetReportStatus.OPEN, now.minus(Duration.ofDays(6)));
        PetReport ok = w.report(2, w.owner, w.bruno.getId(), PetReportType.MISSING, PetReportStatus.OPEN,
                now.minus(Duration.ofDays(5)));
        w.throwingTopics.add(w.stranger.getNtfyTopic());

        FollowUpRunResult result = w.scheduler().runForAll();
        assertEquals(1, result.sent());
        assertEquals(1, result.failed());
        assertNull(broken.getLastFollowUpAt(), "a failed reminder is retried next time");
        assertEquals(now, ok.getLastFollowUpAt());
    }

    @Test
    void followUpIncludesTheSearchConditionsLabelWhenWeatherIsAvailable() throws Exception {
        Instant now = T0.plus(Duration.ofDays(10));
        w.now.set(now);
        w.report(1, w.owner, w.bruno.getId(), PetReportType.MISSING, PetReportStatus.OPEN, now.minus(Duration.ofDays(4)));
        var json = new ObjectMapper().readTree("""
                {"current": {"time": "2026-03-20T09:00", "temperature_2m": 24, "apparent_temperature": 24,
                 "precipitation": 0, "weather_code": 0, "wind_speed_10m": 6},
                 "hourly": {"time": []}}""");
        LostFoundWeatherService weather = new LostFoundWeatherService(new LostFoundWeatherProperties(), w.now::get,
                uri -> json);
        w.scheduler(weather).runForAll();
        assertTrue(w.pushes.get(0)[2].contains("Search conditions right now: GOOD"), w.pushes.get(0)[2]);
    }

    @Test
    void manualFollowUpRunIsOnlyForTheUsersOwnReports() {
        PetReport r = w.report(1, w.owner, w.bruno.getId(), PetReportType.MISSING, PetReportStatus.OPEN, T0);
        LostFoundFollowUpScheduler scheduler = w.scheduler();

        // Rules applied to the user's own reports only: a fresh report is not due
        assertEquals(0, scheduler.runForUser(w.owner, null).sent());
        assertEquals(0, scheduler.runForUser(w.stranger, null).checked());

        ApiException e = assertThrows(ApiException.class, () -> scheduler.runForUser(w.stranger, r.getId()));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatus());

        // "Send me a follow-up reminder now" for one's own report
        assertEquals(1, scheduler.runForUser(w.owner, r.getId()).sent());
        assertEquals("Keep searching for Bruno", w.pushes.get(0)[1]);
        ApiException again = assertThrows(ApiException.class, () -> scheduler.runForUser(w.owner, r.getId()));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, again.getStatus());

        // A resolved report gets nothing
        r.setStatus(PetReportStatus.RESOLVED);
        w.now.set(T0.plus(Duration.ofMinutes(5)));
        assertThrows(ApiException.class, () -> scheduler.runForUser(w.owner, r.getId()));
        assertEquals(1, w.pushes.size());
    }

    @Test
    void isDueRules() {
        Instant now = T0;
        Instant fourDaysAgo = now.minus(Duration.ofDays(4));
        assertTrue(LostFoundFollowUpScheduler.isDue(fourDaysAgo, fourDaysAgo, null, now, 3));
        assertTrue(LostFoundFollowUpScheduler.isDue(fourDaysAgo, fourDaysAgo, now.minus(Duration.ofDays(3)), now, 3));
        assertFalse(LostFoundFollowUpScheduler.isDue(now.minus(Duration.ofDays(2)), null, null, now, 3));
        assertFalse(LostFoundFollowUpScheduler.isDue(fourDaysAgo, now.minus(Duration.ofDays(1)), null, now, 3));
        assertFalse(LostFoundFollowUpScheduler.isDue(fourDaysAgo, fourDaysAgo, now.minus(Duration.ofDays(2)), now, 3));
        assertFalse(LostFoundFollowUpScheduler.isDue(null, null, null, now, 3));
    }

    // =====================================================================
    // Small helpers
    // =====================================================================

    @Test
    void ntfyTitlesAreAsciiAndMapLinksArePlain() {
        assertEquals("Bruno", LostFoundScanLinkService.asciiTitle("Bruno", "your pet"));
        assertEquals("your pet", LostFoundScanLinkService.asciiTitle("বাঘা", "your pet"));
        assertEquals("Mishti", LostFoundScanLinkService.asciiTitle("Mishti \uD83D\uDC31", "your pet"));
        assertEquals("https://www.google.com/maps?q=23.810000,90.410000",
                LostFoundScanLinkService.mapsLink(23.81, 90.41));
        assertNull(LostFoundScanLinkService.mapsLink(23.81, null));
    }

    @Test
    void buildActivityPutsFoundFirstOnTheSameInstant() {
        PetReport r = new PetReport();
        r.setCreatedAt(T0);
        r.setStatus(PetReportStatus.RESOLVED);
        r.setResolvedAt(T0.plus(Duration.ofHours(1)));
        ScanAlert a = new ScanAlert();
        a.setScannedAt(T0.plus(Duration.ofHours(1)));
        List<ActivityEvent> events = LostFoundScanLinkService.buildActivity(r, List.of(a), List.of(),
                r.getResolvedAt(), DHAKA);
        assertEquals(List.of(ActivityType.FOUND, ActivityType.SCAN, ActivityType.REPORT_CREATED),
                events.stream().map(ActivityEvent::type).toList());
    }

    @Test
    void optionalStaysEmptyForUnknownPet() {
        // Guard for the fake itself: an unknown tag is empty, not an exception
        assertEquals(Optional.empty(), w.petRepo().findByTagCodeWithOwner("PET-NOPE00"));
    }
}
