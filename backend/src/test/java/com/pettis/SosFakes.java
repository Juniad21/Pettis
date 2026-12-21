package com.pettis;

import com.pettis.auth.model.User;
import com.pettis.common.config.AppProperties;
import com.pettis.common.ratelimit.SosOfferRateLimiter;
import com.pettis.notifications.external.NotificationService;
import com.pettis.petid.model.Pet;
import com.pettis.petid.repository.PetRepository;
import com.pettis.petid.service.PetService;
import com.pettis.sos.model.SosAssistanceType;
import com.pettis.sos.model.SosOffer;
import com.pettis.sos.model.SosOfferStatus;
import com.pettis.sos.model.SosRequest;
import com.pettis.sos.model.SosStatus;
import com.pettis.sos.model.SosUrgency;
import com.pettis.sos.repository.SosOfferRepository;
import com.pettis.sos.repository.SosRequestRepository;
import com.pettis.sos.service.SosBoardService;
import com.pettis.sos.service.SosPrivacy;
import com.pettis.sos.service.SosService;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

/**
 * Shared in-memory fakes for the SOS unit tests (no Spring, no database, no network). Alice owns pet 1 (Luna),
 * Bob owns pet 2 (Rocky), Carol has no pet. The fake repositories answer the custom queries the way the JPQL does
 * and fail the test on any unscoped lookup such as findById or findAll. The clock is a field tests can move.
 */
final class SosFakes {

    final User alice = user(1L, "Alice Rahman", "alice-topic");
    final User bob = user(2L, "Bob Karim", "bob-topic");
    final User carol = user(3L, "Carol Das", "carol-topic");
    final Pet alicePet = pet(1L, alice, "Luna");
    final Pet bobPet = pet(2L, bob, "Rocky");

    final List<SosRequest> requests = new ArrayList<>();
    final List<SosRequest> deletedRequests = new ArrayList<>();
    final List<SosOffer> offers = new ArrayList<>();
    /** Every ntfy call: "topic|title|message|clickUrl". */
    final List<String> sent = new ArrayList<>();
    final List<String> notifiedTopics = new ArrayList<>();
    String lastClickUrl;

    Instant now = Instant.parse("2026-12-06T10:00:00Z");

    final PetRepository petRepo;
    final SosRequestRepository requestRepo;
    final SosOfferRepository offerRepo;
    final SosService sosService;
    final SosBoardService board;

    SosFakes() {
        this(false);
    }

    SosFakes(boolean notificationsThrow) {
        List<Pet> pets = List.of(alicePet, bobPet);
        petRepo = (PetRepository) Proxy.newProxyInstance(
                PetRepository.class.getClassLoader(), new Class<?>[] {PetRepository.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "findByIdAndOwner" -> pets.stream()
                            .filter(p -> p.getId().equals(args[0]) && SosPrivacy.sameUser(p.getOwner(), (User) args[1]))
                            .findFirst();
                    case "toString" -> "FakePetRepository";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new AssertionError("Unscoped pet lookup: " + method.getName());
                });

        requestRepo = (SosRequestRepository) Proxy.newProxyInstance(
                SosRequestRepository.class.getClassLoader(), new Class<?>[] {SosRequestRepository.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "findByIdAndOwner" -> requests.stream()
                            .filter(s -> s.getId().equals(args[0]) && SosPrivacy.sameUser(s.getOwner(), (User) args[1]))
                            .findFirst();
                    case "findByOwnerOrderByCreatedAtDesc" -> newestFirst(requests.stream()
                            .filter(s -> SosPrivacy.sameUser(s.getOwner(), (User) args[0])).toList());
                    case "findForOwnerAndStatus" -> newestFirst(requests.stream()
                            .filter(s -> SosPrivacy.sameUser(s.getOwner(), (User) args[0]) && s.getStatus() == args[1])
                            .toList());
                    case "countByOwnerAndStatusIn" -> requests.stream()
                            .filter(s -> SosPrivacy.sameUser(s.getOwner(), (User) args[0])
                                    && ((Collection<?>) args[1]).contains(s.getStatus()))
                            .count();
                    case "findBoardItem" -> requests.stream().filter(s -> s.getId().equals(args[0])).findFirst();
                    case "findBoard" -> board(args);
                    case "save", "saveAndFlush" -> {
                        SosRequest s = (SosRequest) args[0];
                        if (s.getId() == null) {
                            s.setId((long) requests.size() + deletedRequests.size() + 100);
                            s.setCreatedAt(tick());
                            requests.add(s);
                        }
                        yield s;
                    }
                    case "delete" -> {
                        deletedRequests.add((SosRequest) args[0]);
                        requests.remove(args[0]);
                        yield null;
                    }
                    case "toString" -> "FakeSosRequestRepository";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new AssertionError("Unscoped SOS lookup: " + method.getName());
                });

        offerRepo = (SosOfferRepository) Proxy.newProxyInstance(
                SosOfferRepository.class.getClassLoader(), new Class<?>[] {SosOfferRepository.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "findForRequest" -> offers.stream()
                            .filter(o -> o.getSosRequest().getId().equals(args[0]))
                            .sorted(Comparator.comparing(SosOffer::getCreatedAt).thenComparing(SosOffer::getId))
                            .toList();
                    case "findByIdAndRequestId" -> offers.stream()
                            .filter(o -> o.getId().equals(args[0]) && o.getSosRequest().getId().equals(args[1]))
                            .findFirst();
                    case "findForHelper" -> offers.stream()
                            .filter(o -> SosPrivacy.sameUser(o.getHelper(), (User) args[0]))
                            .sorted(Comparator.comparing(SosOffer::getCreatedAt).thenComparing(SosOffer::getId)
                                    .reversed())
                            .toList();
                    case "countByRequestIds" -> {
                        Collection<?> ids = (Collection<?>) args[0];
                        Collection<?> statuses = (Collection<?>) args[1];
                        Map<Long, Long> counts = offers.stream()
                                .filter(o -> ids.contains(o.getSosRequest().getId()) && statuses.contains(o.getStatus()))
                                .collect(Collectors.groupingBy(o -> o.getSosRequest().getId(), Collectors.counting()));
                        yield counts.entrySet().stream().map(e -> new Object[] {e.getKey(), e.getValue()}).toList();
                    }
                    case "requestIdsOfferedBy" -> offers.stream()
                            .filter(o -> SosPrivacy.sameUser(o.getHelper(), (User) args[0])
                                    && ((Collection<?>) args[1]).contains(o.getSosRequest().getId())
                                    && ((Collection<?>) args[2]).contains(o.getStatus()))
                            .map(o -> o.getSosRequest().getId()).distinct().toList();
                    case "save", "saveAndFlush" -> {
                        SosOffer o = (SosOffer) args[0];
                        if (o.getId() == null) {
                            o.setId((long) offers.size() + 500);
                            o.setCreatedAt(tick());
                            offers.add(o);
                        }
                        yield o;
                    }
                    case "toString" -> "FakeSosOfferRepository";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new AssertionError("Unscoped offer lookup: " + method.getName());
                });

        AppProperties props = new AppProperties("http://localhost:3000", "http://localhost:8080",
                "Asia/Dhaka", null, null, new AppProperties.Ntfy(false, "http://localhost:1"), null, null);
        NotificationService notifications = new NotificationService(props) {
            @Override
            public boolean send(String topic, String title, String message, String clickUrl, String tags) {
                if (notificationsThrow) {
                    throw new IllegalStateException("ntfy down");
                }
                sent.add(topic + "|" + title + "|" + message + "|" + clickUrl);
                notifiedTopics.add(topic);
                lastClickUrl = clickUrl;
                return true;
            }
        };
        sosService = new SosService(requestRepo, offerRepo, new PetService(petRepo, null, props), notifications, props);
        board = new SosBoardService(requestRepo, offerRepo, sosService, notifications,
                new SosOfferRateLimiter(() -> now, SosOfferRateLimiter.PER_HOUR), props, () -> now);
    }

    /** Emulates SosRequestRepository.findBoard (the JPQL in the interface). */
    @SuppressWarnings("unchecked")
    private PageImpl<SosRequest> board(Object[] args) {
        User viewer = (User) args[0];
        Collection<SosStatus> statuses = (Collection<SosStatus>) args[1];
        Collection<SosAssistanceType> types = (Collection<SosAssistanceType>) args[2];
        Collection<SosUrgency> urgencies = (Collection<SosUrgency>) args[3];
        Instant openSince = (Instant) args[4];
        String area = (String) args[5];
        Pageable pageable = (Pageable) args[6];
        List<SosRequest> all = requests.stream()
                .filter(s -> !SosPrivacy.sameUser(s.getOwner(), viewer))
                .filter(s -> statuses.contains(s.getStatus()) && types.contains(s.getAssistanceType())
                        && urgencies.contains(s.getUrgency()))
                .filter(s -> s.getStatus() != SosStatus.OPEN || !s.getCreatedAt().isBefore(openSince))
                .filter(s -> like(s.getApproxArea() == null ? "" : s.getApproxArea().toLowerCase(), area))
                .sorted(Comparator.comparing((SosRequest s) -> s.getUrgency().ordinal())
                        .thenComparing(SosRequest::getCreatedAt, Comparator.reverseOrder())
                        .thenComparing(SosRequest::getId, Comparator.reverseOrder()))
                .toList();
        int from = (int) Math.min(pageable.getOffset(), all.size());
        int to = Math.min(from + pageable.getPageSize(), all.size());
        return new PageImpl<>(all.subList(from, to), pageable, all.size());
    }

    /** Enough of SQL LIKE for "%" and "%text%" patterns with escaped wildcards. */
    private static boolean like(String value, String pattern) {
        if (pattern.equals("%")) {
            return true;
        }
        String inner = pattern.substring(1, pattern.length() - 1)
                .replace("\\%", "%").replace("\\_", "_").replace("\\\\", "\\");
        return value.contains(inner);
    }

    private Instant tick() {
        now = now.plusSeconds(1);
        return now;
    }

    void advance(Duration d) {
        now = now.plus(d);
    }

    SosRequest find(Long id) {
        return requests.stream().filter(s -> s.getId().equals(id)).findFirst().orElseThrow();
    }

    SosOffer offer(Long id) {
        return offers.stream().filter(o -> o.getId().equals(id)).findFirst().orElseThrow();
    }

    List<SosOffer> offersWithStatus(SosOfferStatus status) {
        return offers.stream().filter(o -> o.getStatus() == status).toList();
    }

    private static List<SosRequest> newestFirst(List<SosRequest> list) {
        return list.stream().sorted(Comparator.comparing(SosRequest::getId).reversed()).toList();
    }

    static User user(Long id, String fullName, String topic) {
        User u = new User();
        u.setId(id);
        u.setEmail("user" + id + "@example.com");
        u.setFullName(fullName);
        u.setNtfyTopic(topic);
        return u;
    }

    static Pet pet(Long id, User owner, String name) {
        Pet p = new Pet();
        p.setId(id);
        p.setName(name);
        p.setSpecies("Cat");
        p.setBreed("Siamese");
        p.setAgeYears(4);
        p.setOwner(owner);
        return p;
    }
}
