// Loads the first demo data set into the database.
// Feature: Demo data.
package com.pettis.demo;

import com.pettis.assistant.model.ChatMessage;
import com.pettis.assistant.model.ChatRole;
import com.pettis.auth.model.AccountRole;
import com.pettis.auth.model.User;
import com.pettis.blooddonors.model.BloodDonorProfile;
import com.pettis.blooddonors.model.BloodSpecies;
import com.pettis.blooddonors.service.BloodRules;
import com.pettis.bookings.model.ProviderType;
import com.pettis.bookings.model.ServiceOffering;
import com.pettis.bookings.model.ServiceProvider;
import com.pettis.common.config.AppProperties;
import com.pettis.communities.model.Community;
import com.pettis.communities.model.CommunityMember;
import com.pettis.communities.model.CommunityPost;
import com.pettis.communities.model.CommunityRole;
import com.pettis.communities.model.CommunityThread;
import com.pettis.communities.service.CommunitySeeder;
import com.pettis.communities.service.CommunitySupport;
import com.pettis.demo.DemoContent.*;
import com.pettis.education.model.EducationResource;
import com.pettis.healthrecords.model.HealthRecord;
import com.pettis.lostfound.model.LostFoundResolvedReason;
import com.pettis.lostfound.model.PetReport;
import com.pettis.lostfound.model.PetReportGender;
import com.pettis.lostfound.model.PetReportStatus;
import com.pettis.lostfound.model.PetSighting;
import com.pettis.messaging.model.ChatMessageType;
import com.pettis.messaging.model.ChatScope;
import com.pettis.messaging.model.CommunityChatMessage;
import com.pettis.messaging.model.CommunityChatRead;
import com.pettis.messaging.model.DirectConversation;
import com.pettis.messaging.model.DirectMessage;
import com.pettis.messaging.model.MessageReaction;
import com.pettis.messaging.service.ChatRealtime;
import com.pettis.nearby.external.NearbyRealPlaceImporter;
import com.pettis.notifications.model.NotificationType;
import com.pettis.notifications.model.UserNotification;
import com.pettis.petid.dto.PetDtos.PetRequest;
import com.pettis.petid.model.AlertStatus;
import com.pettis.petid.model.Pet;
import com.pettis.petid.model.ScanAlert;
import com.pettis.posts.model.PetPost;
import com.pettis.posts.model.PostComment;
import com.pettis.posts.model.PostLike;
import com.pettis.posts.model.PostVisibility;
import com.pettis.rescue.model.FosterRequest;
import com.pettis.rescue.model.FosterStatus;
import com.pettis.rescue.model.RescueCase;
import com.pettis.rescue.model.RescueSource;
import com.pettis.rescue.model.RescueStatus;
import com.pettis.rescue.model.VolunteerProfile;
import com.pettis.rescue.model.VolunteerSkill;
import com.pettis.sos.model.SosOffer;
import com.pettis.sos.model.SosOfferStatus;
import com.pettis.sos.model.SosRequest;
import com.pettis.sos.model.SosStatus;
import com.pettis.sos.model.SosUrgency;
import com.pettis.sos.service.SosPrivacy;
import com.pettis.vaccinations.model.Vaccination;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * One-time demo data loader. Runs only when app.seed.enabled=true (APP_SEED_ENABLED in backend/.env), after the
 * app has started. It is idempotent: every record is looked up by a natural key first, so running it again adds
 * only what is missing and never deletes or changes existing data.
 * <ul>
 *   <li>Accounts come from the untracked file seed/demo-users.local.json (never from code). Their password comes
 *       from the SEED_DEMO_PASSWORD environment variable (8+ characters) and is hashed by AuthService. Without the
 *       file or the password, no accounts are created and a clear message is logged.</li>
 *   <li>Existing accounts are reused as they are (name and password untouched); only missing demo records are
 *       added for them.</li>
 *   <li>Each feature runs in its own try/catch and transaction; a failure is logged and the next feature runs.</li>
 *   <li>At most {@value #MAX_REMINDERS} vaccinations get the email reminder flag (those send real emails).</li>
 *   <li>A summary table is logged at the end.</li>
 * </ul>
 * {@link DemoActivitySeeder} runs after this one and fills the remaining modules (shop, bookings, transport, refills,
 * blood, rescue, games and more) from fictional @pettis.example owners, with or without the users file.
 */
@Component
public class DemoDataSeeder {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    public static final String USERS_FILE = "seed/demo-users.local.json";
    public static final String PASSWORD_VARIABLE = "SEED_DEMO_PASSWORD";
    /** Optional, comma separated emails whose existing accounts get SEED_DEMO_PASSWORD on this run (opt-in). */
    public static final String RESET_VARIABLE = "SEED_RESET_PASSWORD_FOR";
    public static final int MIN_PASSWORD_LENGTH = 8;
    public static final int MAX_REMINDERS = 4;
    static final String DEMO_SCAN_AGENT = "Pettis demo data - scan near ";
    /** Modules this class leaves to another seeder. */
    static final List<String> SEEDED_ELSEWHERE = List.of("Marketplace", "Care hub", "Tele-vet");
    static final String ELSEWHERE = "see DemoActivitySeeder";

    /** One entry of the users file. role is informational: this branch has no user roles (everyone is OWNER). */
    public record Account(String person, String displayName, String email, String role) {}

    /** One line of the summary table. */
    public record Row(String feature, int created, int existed, String note) {}

    /** The summary of one run. */
    public static final class Report {
        private final List<Row> rows = new ArrayList<>();

        void add(String feature, Tally t) {
            rows.add(new Row(feature, t.created, t.existed, t.note));
        }

        void add(String feature, int created, int existed, String note) {
            rows.add(new Row(feature, created, existed, note));
        }

        public List<Row> rows() {
            return List.copyOf(rows);
        }

        public Optional<Row> row(String feature) {
            return rows.stream().filter(r -> r.feature().equals(feature)).findFirst();
        }

        public String table() {
            StringBuilder sb = new StringBuilder();
            sb.append(String.format(Locale.ROOT, "%n%-26s %8s %8s  %s%n", "Feature", "Created", "Existed",
                    "Skipped / notes"));
            for (Row r : rows) {
                sb.append(String.format(Locale.ROOT, "%-26s %8d %8d  %s%n", r.feature(), r.created(), r.existed(),
                        r.note() == null ? "" : r.note()));
            }
            return sb.toString();
        }
    }

    /** Counts for one feature. */
    static final class Tally {
        int created;
        int existed;
        String note;
    }

    private final DemoSeedStore store;
    private final Function<String, String> env;
    private final List<Path> userFiles;
    private final NearbyRealPlaceImporter importer;
    private final ZoneId zone;
    private final Supplier<Instant> clock;
    private final boolean enabled;

    @Autowired
    public DemoDataSeeder(DemoSeedStore store, Environment environment, NearbyRealPlaceImporter importer,
                          AppProperties app, @Value("${app.seed.enabled:false}") boolean enabled) {
        this(store, environment::getProperty,
                List.of(Path.of(USERS_FILE), Path.of("backend").resolve(USERS_FILE)), importer,
                ZoneId.of(app.timezone()), Instant::now, enabled);
    }

    /** For tests: environment lookup, file locations, importer (null = skip) and clock. */
    public DemoDataSeeder(DemoSeedStore store, Function<String, String> env, List<Path> userFiles,
                          NearbyRealPlaceImporter importer, ZoneId zone, Supplier<Instant> clock, boolean enabled) {
        this.store = store;
        this.env = env;
        this.userFiles = userFiles;
        this.importer = importer;
        this.zone = zone;
        this.clock = clock;
        this.enabled = enabled;
    }

    // ===== IMPORTANT: runs only when app.seed.enabled is true =====
    @Order(10)
    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        if (!enabled) {
            log.info("Demo data seeder is off (set APP_SEED_ENABLED=true in backend/.env and restart to load demo data)");
            return;
        }
        try {
            Report report = run();
            log.info("Demo data seeding finished:{}", report.table());
        } catch (RuntimeException e) {
            log.warn("Demo data seeding stopped ({})", e.getClass().getSimpleName());
        }
    }

    /** Lower-case emails from SEED_RESET_PASSWORD_FOR (empty when not set). */
    static Set<String> resetEmails(String value) {
        if (value == null || value.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(value.split(",")).map(s -> s.trim().toLowerCase(Locale.ROOT)).filter(s -> !s.isEmpty())
                .collect(Collectors.toSet());
    }

    /** Seeds everything it can and returns the summary. Never deletes anything. */
    public Report run() {
        Report report = new Report();
        List<User> users = new ArrayList<>();
        Tally accountTally = new Tally();
        List<Account> accounts = readAccounts(accountTally);
        String password = env.apply(PASSWORD_VARIABLE);
        boolean passwordOk = password != null && password.length() >= MIN_PASSWORD_LENGTH;
        Set<String> resetFor = resetEmails(env.apply(RESET_VARIABLE));
        if (accounts != null) {
            if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
                accountTally.note = "no accounts created: set " + PASSWORD_VARIABLE + " (at least "
                        + MIN_PASSWORD_LENGTH + " characters) in backend/.env";
                log.warn("Demo data: {}. Existing accounts from the file are still used.", accountTally.note);
            }
            for (Account a : accounts) {
                if (a.email() == null || a.email().isBlank()) {
                    log.info("Demo data: skipping \"{}\" (no email in the users file)", a.person());
                    accountTally.note = append(accountTally.note, "skipped " + a.person() + " (no email)");
                    continue;
                }
                try {
                    Optional<User> existing = store.findUserByEmail(a.email());
                    if (existing.isPresent()) {
                        accountTally.existed++;
                        users.add(existing.get());
                        if (passwordOk && resetFor.contains(a.email().trim().toLowerCase(Locale.ROOT))) {
                            store.resetPassword(existing.get(), password);
                            log.info("Demo data: password of \"{}\" set to {} ({} is on)", a.person(),
                                    PASSWORD_VARIABLE, RESET_VARIABLE);
                            accountTally.note = append(accountTally.note, "password reset for " + a.person());
                        }
                    } else if (password != null && password.length() >= MIN_PASSWORD_LENGTH) {
                        String name = a.displayName() == null || a.displayName().isBlank() ? a.person()
                                : a.displayName();
                        users.add(store.register(name, a.email(), password));
                        accountTally.created++;
                    }
                } catch (RuntimeException e) {
                    log.warn("Demo data: account for \"{}\" failed ({})", a.person(), e.getClass().getSimpleName());
                    accountTally.note = append(accountTally.note, "failed for " + a.person());
                }
            }
        }
        report.add("Accounts", accountTally);
        if (users.isEmpty()) {
            report.add("Everything else", 0, 0, "skipped: no demo accounts available");
            SEEDED_ELSEWHERE.forEach(f -> report.add(f, 0, 0, ELSEWHERE));
            return report;
        }

        Map<User, List<Pet>> pets = new LinkedHashMap<>();
        feature(report, "Pets", t -> seedPets(t, users, pets));
        feature(report, "Scan alerts", t -> seedScans(t, users, pets));
        feature(report, "Vaccinations", t -> seedVaccinations(t, users, pets));
        feature(report, "Health records", t -> seedHealth(t, users, pets));
        feature(report, "Education resources", this::seedEducation);
        feature(report, "AI assistant messages", t -> seedAssistant(t, users, pets));
        List<PetReport> reports = new ArrayList<>();
        feature(report, "Lost & Found reports", t -> seedReports(t, users, pets, reports));
        feature(report, "Lost & Found sightings", t -> seedSightings(t, reports, pets));
        feature(report, "SOS requests", t -> seedSos(t, users, pets));
        feature(report, "Pet posts", t -> seedPosts(t, users, pets));
        Map<String, Community> rooms = new LinkedHashMap<>();
        feature(report, "Communities", t -> seedCommunities(t, users, rooms));
        feature(report, "Community threads", t -> seedThreads(t, users, rooms));
        feature(report, "Community chat", t -> seedRoomChat(t, users, rooms));
        feature(report, "Direct messages", t -> seedDirect(t, users));
        feature(report, "Notifications", t -> seedNotifications(t, users, rooms));
        feature(report, "Service providers", t -> seedProviders(t, passwordOk ? password : null));
        feature(report, "Volunteers & blood donors", t -> seedRescue(t, users, pets, passwordOk ? password : null));
        // Not in one transaction: the import takes a while and saves each place on its own
        Tally places = new Tally();
        try {
            importPlaces(places);
        } catch (RuntimeException e) {
            places.note = "failed: " + e.getClass().getSimpleName();
        }
        report.add("Nearby real places", places);
        SEEDED_ELSEWHERE.forEach(f -> report.add(f, 0, 0, ELSEWHERE));
        return report;
    }

    // ---------- Users file ----------

    /** The accounts in the users file, or null when there is no usable file (the reason is in the tally). */
    List<Account> readAccounts(Tally t) {
        Path file = userFiles.stream().filter(Files::isRegularFile).findFirst().orElse(null);
        if (file == null) {
            t.note = "no accounts: create backend/" + USERS_FILE + " (see docs/demo-data.md)";
            log.warn("Demo data: the users file was not found. Create backend/{} as described in "
                    + "docs/demo-data.md; no accounts are created without it.", USERS_FILE);
            return null;
        }
        try {
            return parseAccounts(JSON.readTree(Files.readString(file)));
        } catch (IOException | RuntimeException e) {
            t.note = "no accounts: the users file could not be read (" + e.getClass().getSimpleName() + ")";
            log.warn("Demo data: {}", t.note);
            return null;
        }
    }

    /** {"accounts":[{"person","displayName","email","role"}...]} or a bare array of the same objects. */
    static List<Account> parseAccounts(JsonNode root) {
        JsonNode list = root != null && root.isObject() ? root.path("accounts") : root;
        List<Account> out = new ArrayList<>();
        if (list == null || !list.isArray()) {
            throw new IllegalArgumentException("expected an \"accounts\" array");
        }
        for (JsonNode n : list) {
            String person = text(n, "person");
            if (person == null) {
                continue;
            }
            String email = text(n, "email");
            String role = text(n, "role");
            out.add(new Account(person, text(n, "displayName"),
                    email == null ? "" : email.trim().toLowerCase(Locale.ROOT),
                    role == null ? "OWNER" : role.toUpperCase(Locale.ROOT)));
        }
        return out;
    }

    // ---------- Features ----------

    private interface Step {
        void run(Tally t);
    }

    private void feature(Report report, String name, Step step) {
        Tally t = new Tally();
        try {
            store.inTransaction(() -> {
                step.run(t);
                return null;
            });
        } catch (RuntimeException e) {
            log.warn("Demo data: {} failed ({}); continuing with the next feature", name,
                    e.getClass().getSimpleName());
            t.note = append(t.note, "failed: " + e.getClass().getSimpleName() + " (rolled back)");
            t.created = 0;
        }
        report.add(name, t);
    }

    private void seedPets(Tally t, List<User> users, Map<User, List<Pet>> pets) {
        for (int i = 0; i < users.size(); i++) {
            User u = users.get(i);
            List<Pet> mine = new ArrayList<>();
            for (PetSeed s : DemoContent.PET_SETS.get(i % DemoContent.PET_SETS.size())) {
                Optional<Pet> existing = store.findOne(Pet.class, key("owner", u, "name", s.name()));
                if (existing.isPresent()) {
                    t.existed++;
                    mine.add(existing.get());
                } else {
                    mine.add(store.createPet(u, new PetRequest(s.name(), s.species(), s.breed(), s.age(), null,
                            u.getFullName(), DemoContent.DEMO_PHONE, s.careNotes(), true)));
                    t.created++;
                }
            }
            pets.put(u, mine);
        }
    }

    private void seedScans(Tally t, List<User> users, Map<User, List<Pet>> pets) {
        Instant now = clock.get();
        int n = 0;
        for (int i = 0; i < Math.min(3, users.size()); i++) {
            Pet pet = pets.get(users.get(i)).get(0);
            for (int k = 0; k < 2; k++) {
                Area area = DemoContent.AREAS.get((i * 2 + k) % DemoContent.AREAS.size());
                String agent = DEMO_SCAN_AGENT + area.name();
                int index = n++;
                ensure(t, ScanAlert.class, key("pet", pet, "userAgent", agent), () -> {
                    ScanAlert a = new ScanAlert();
                    a.setPet(pet);
                    a.setScannedAt(now.minus(Duration.ofHours(5 + index * 19L)));
                    a.setLatitude(area.lat());
                    a.setLongitude(area.lng());
                    a.setStatus(index % 3 == 0 ? AlertStatus.NEW : index % 3 == 1 ? AlertStatus.SEEN
                            : AlertStatus.RESOLVED);
                    a.setNotified(false); // no ntfy push for demo data
                    a.setUserAgent(agent);
                    return a;
                });
            }
        }
    }

    private void seedVaccinations(Tally t, List<User> users, Map<User, List<Pet>> pets) {
        LocalDate today = LocalDate.now(zone);
        long reminders = 0;
        for (List<Pet> list : pets.values()) {
            for (Pet p : list) {
                reminders += store.count(Vaccination.class, key("pet", p, "reminderEnabled", true));
            }
        }
        int turnedOn = 0;
        for (User u : users) {
            for (Pet p : pets.get(u)) {
                for (VaccineSeed s : DemoContent.vaccinesFor(p.getSpecies())) {
                    boolean reminder = s.reminderCandidate() && reminders < MAX_REMINDERS;
                    boolean created = ensure(t, Vaccination.class, key("pet", p, "vaccineName", s.name()), () -> {
                        Vaccination v = new Vaccination();
                        v.setPet(p);
                        v.setVaccineName(s.name());
                        v.setVaccinatedOn(today.minusDays(s.givenDaysAgo()));
                        v.setNextDueOn(s.dueInDays() == null ? null : today.plusDays(s.dueInDays()));
                        v.setNotes(s.notes());
                        v.setReminderEnabled(reminder);
                        v.setReminderDaysBefore(7);
                        return v;
                    });
                    if (created && reminder) {
                        reminders++;
                        turnedOn++;
                    }
                }
            }
        }
        t.note = turnedOn + " new with email reminders on (at most " + MAX_REMINDERS + " in total; real emails)";
    }

    private void seedHealth(Tally t, List<User> users, Map<User, List<Pet>> pets) {
        LocalDate today = LocalDate.now(zone);
        boolean allergyDone = false;
        for (User u : users) {
            for (Pet p : pets.get(u)) {
                boolean allergyPet = !allergyDone && "Mishti".equals(p.getName());
                allergyDone |= allergyPet;
                for (HealthSeed s : DemoContent.healthFor(p.getSpecies(), allergyPet)) {
                    ensure(t, HealthRecord.class, key("pet", p, "title", s.title()), () -> {
                        HealthRecord r = new HealthRecord();
                        r.setPet(p);
                        r.setType(s.type());
                        r.setTitle(s.title());
                        r.setRecordDate(today.minusDays(s.daysAgo()));
                        r.setDetails(s.details());
                        r.setSeverity(s.severity());
                        r.setDiagnosis(s.diagnosis());
                        r.setTreatment(s.treatment());
                        r.setMedication(s.medication());
                        r.setFollowUpDate(s.followUpInDays() == null ? null : today.plusDays(s.followUpInDays()));
                        r.setFollowUpDone(false);
                        return r;
                    });
                }
            }
        }
    }

    void seedEducation(Tally t) {
        for (ResourceSeed s : DemoContent.RESOURCES) {
            ensure(t, EducationResource.class, key("title", s.title()), () -> {
                EducationResource r = new EducationResource();
                r.setTitle(s.title());
                r.setSummary(s.summary());
                r.setContent(s.content());
                r.setCategory(s.category());
                r.setSpecies(s.species());
                r.setLanguage("en");
                r.setVideoQuery(null); // no invented video links
                return r;
            });
        }
    }

    private void seedAssistant(Tally t, List<User> users, Map<User, List<Pet>> pets) {
        List<User> two = distinctPeople(users, 2);
        int chat = 0;
        for (User u : two) {
            Pet pet = pets.get(u).get(0);
            for (int c = 0; c < 2; c++) {
                List<ChatTurn> turns = DemoContent.ASSISTANT_CHATS.get(chat++ % DemoContent.ASSISTANT_CHATS.size());
                for (ChatTurn turn : turns) {
                    ensure(t, ChatMessage.class, key("user", u, "content", turn.question()),
                            () -> chatMessage(u, ChatRole.USER, turn.question(), pet));
                    ensure(t, ChatMessage.class, key("user", u, "content", turn.answer()),
                            () -> chatMessage(u, ChatRole.ASSISTANT, turn.answer(), pet));
                }
            }
        }
    }

    static ChatMessage chatMessage(User u, ChatRole role, String content, Pet pet) {
        ChatMessage m = new ChatMessage();
        m.setUser(u);
        m.setRole(role);
        m.setContent(content);
        m.setPetId(pet.getId());
        m.setPetName(pet.getName());
        m.setFallback(false);
        return m;
    }

    private void seedReports(Tally t, List<User> users, Map<User, List<Pet>> pets, List<PetReport> out) {
        LocalDate today = LocalDate.now(zone);
        Instant now = clock.get();
        for (ReportSeed s : DemoContent.REPORTS) {
            User reporter = users.get(s.reporter() % users.size());
            List<Pet> own = pets.get(reporter);
            Pet pet = s.ownerPet() >= 0 ? own.get(Math.min(s.ownerPet(), own.size() - 1)) : null;
            Area area = DemoContent.AREAS.get(s.areaIndex());
            Optional<PetReport> existing = store.findOne(PetReport.class,
                    key("reporter", reporter, "description", s.description()));
            if (existing.isPresent()) {
                t.existed++;
                out.add(existing.get());
                continue;
            }
            PetReport r = new PetReport();
            r.setReporter(reporter);
            r.setType(s.type());
            r.setPetId(pet == null ? null : pet.getId());
            r.setPetName(pet == null ? s.petName() : pet.getName());
            r.setSpecies(pet == null ? s.species() : pet.getSpecies());
            r.setBreed(pet == null ? s.breed() : pet.getBreed());
            r.setColor(s.color());
            r.setSizeLabel(s.size());
            r.setGender(PetReportGender.UNKNOWN);
            r.setDescription(s.description());
            r.setDistinguishingMarks(s.marks());
            r.setPhotoUrl(null); // no photos in demo data
            r.setEventDate(today.minusDays(s.daysAgo()));
            r.setLocationText(s.place() + ", " + area.name() + ", Dhaka");
            r.setLatitude(area.lat());
            r.setLongitude(area.lng());
            r.setContactName(reporter.getFullName());
            r.setContactPhone(DemoContent.DEMO_PHONE);
            r.setContactEmail(null);
            if (s.resolved()) {
                r.setStatus(PetReportStatus.RESOLVED);
                r.setResolvedAt(now.minus(Duration.ofDays(1)));
                r.setResolvedReason(LostFoundResolvedReason.FOUND_OTHER_WAY);
                r.setResolvedNote("Back home safe.");
            }
            out.add(store.save(r));
            t.created++;
        }
    }

    private void seedSightings(Tally t, List<PetReport> reports, Map<User, List<Pet>> pets) {
        Instant now = clock.get();
        for (SightingSeed s : DemoContent.SIGHTINGS) {
            if (s.report() >= reports.size()) {
                continue;
            }
            PetReport r = reports.get(s.report());
            if (r.getPetId() == null) {
                continue;
            }
            Pet pet = pets.values().stream().flatMap(List::stream)
                    .filter(p -> p.getId().equals(r.getPetId())).findFirst().orElse(null);
            if (pet == null) {
                continue;
            }
            Area area = DemoContent.AREAS.get(s.areaIndex());
            ensure(t, PetSighting.class, key("reportId", r.getId(), "message", s.message()), () -> {
                PetSighting x = new PetSighting();
                x.setPetId(pet.getId());
                x.setReportId(r.getId());
                x.setTagCode(pet.getTagCode());
                x.setFinderName(s.finder());
                x.setMessage(s.message());
                x.setLatitude(area.lat() + 0.002);
                x.setLongitude(area.lng() - 0.002);
                x.setLocationText(s.place());
                x.setCreatedAt(now.minus(Duration.ofHours(6 + t.created * 5L)));
                return x;
            });
        }
    }

    private void seedSos(Tally t, List<User> users, Map<User, List<Pet>> pets) {
        Instant now = clock.get();
        for (SosSeed s : DemoContent.SOS) {
            User owner = users.get(s.owner() % users.size());
            List<Pet> own = pets.get(owner);
            Pet pet = own.get(Math.min(s.pet(), own.size() - 1));
            User helper = users.get(s.helper() % users.size());
            Optional<SosRequest> existing = store.findOne(SosRequest.class,
                    key("owner", owner, "description", s.description()));
            if (existing.isPresent()) {
                t.existed++;
                continue;
            }
            SosRequest r = new SosRequest();
            r.setOwner(owner);
            r.setPet(pet);
            r.setPetName(pet.getName());
            r.setSpecies(pet.getSpecies());
            r.setBreed(pet.getBreed());
            r.setAgeYears(pet.getAgeYears());
            r.setAssistanceType(s.type());
            r.setUrgency(s.urgency());
            r.setDescription(s.description());
            r.setIncidentAddress(s.address());
            Area area = DemoContent.AREAS.get(s.areaIndex());
            r.setLatitude(area.lat());
            r.setLongitude(area.lng());
            r.setLandmark(s.landmark());
            r.setContactPhone(DemoContent.DEMO_PHONE);
            r.setContactName(owner.getFullName());
            r.setStatus(s.status());
            r.setApproxArea(SosPrivacy.approximateArea(s.address()));
            boolean accepted = s.status() == SosStatus.ACKNOWLEDGED || s.status() == SosStatus.RESOLVED;
            if (accepted && helper != owner) {
                r.setRespondingUser(helper);
                r.setAcceptedAt(now.minus(Duration.ofMinutes(40)));
            }
            if (s.status() == SosStatus.RESOLVED) {
                r.setResolvedAt(now.minus(Duration.ofMinutes(10)));
                r.setThankYouNote(s.thanks());
            }
            SosRequest saved = store.save(r);
            t.created++;
            if (helper != owner) {
                SosOffer o = new SosOffer();
                o.setSosRequest(saved);
                o.setHelper(helper);
                o.setMessage(s.offer());
                o.setEtaMinutes(15);
                o.setStatus(accepted ? SosOfferStatus.ACCEPTED : SosOfferStatus.PENDING);
                store.save(o);
                t.created++;
            }
        }
    }

    private void seedPosts(Tally t, List<User> users, Map<User, List<Pet>> pets) {
        Instant now = clock.get();
        int i = 0;
        for (PostSeed s : DemoContent.POSTS) {
            User author = users.get(s.author() % users.size());
            List<Pet> own = pets.get(author);
            Pet pet = own.get(Math.min(s.pet(), own.size() - 1));
            Instant at = now.minus(Duration.ofHours(3 + 9L * i++));
            PetPost post = store.findOne(PetPost.class, key("author", author, "caption", s.caption()))
                    .map(p -> {
                        t.existed++;
                        return p;
                    })
                    .orElseGet(() -> {
                        PetPost p = new PetPost();
                        p.setAuthor(author);
                        p.setPet(pet);
                        p.setPetName(pet.getName());
                        p.setSpecies(pet.getSpecies());
                        p.setCaption(s.caption());
                        p.setTags(s.tags());
                        p.setVisibility(PostVisibility.PUBLIC);
                        p.setCreatedAt(at);
                        p.setUpdatedAt(at);
                        t.created++;
                        return store.save(p);
                    });
            for (int liker : s.likers()) {
                User u = users.get(liker % users.size());
                if (u == author) {
                    continue;
                }
                ensure(t, PostLike.class, key("post", post, "user", u), () -> {
                    PostLike l = new PostLike();
                    l.setPost(post);
                    l.setUser(u);
                    l.setActive(true);
                    l.setCreatedAt(at.plus(Duration.ofMinutes(20)));
                    return l;
                });
            }
            int c = 0;
            for (String[] comment : s.comments()) {
                User u = users.get(Integer.parseInt(comment[0]) % users.size());
                long minutes = 30L + 15L * c++;
                ensure(t, PostComment.class, key("post", post, "author", u, "body", comment[1]), () -> {
                    PostComment pc = new PostComment();
                    pc.setPost(post);
                    pc.setAuthor(u);
                    pc.setBody(comment[1]);
                    pc.setCreatedAt(at.plus(Duration.ofMinutes(minutes)));
                    return pc;
                });
            }
        }
    }

    // ---------- Communities ----------

    private void seedCommunities(Tally t, List<User> users, Map<String, Community> rooms) {
        Instant now = clock.get();
        int i = 0;
        for (CommunitySeeder.Starter s : CommunitySeeder.STARTERS) {
            User creator = users.get(i++ % users.size());
            Community c = store.findOne(Community.class, key("slug", CommunitySupport.slugify(s.name())))
                    .map(x -> {
                        t.existed++;
                        return x;
                    })
                    .orElseGet(() -> {
                        Community x = new Community();
                        x.setName(s.name());
                        x.setSlug(CommunitySupport.slugify(s.name()));
                        x.setDescription(s.description());
                        x.setTopic(s.topic());
                        x.setCreatedBy(creator);
                        x.setCreatedAt(now.minus(Duration.ofDays(3)));
                        t.created++;
                        return store.save(x);
                    });
            rooms.put(s.name(), c);
            // Mixed roles: the creator owns a new community, the next person moderates, the rest are members
            for (int k = 0; k < users.size(); k++) {
                User u = users.get(k);
                CommunityRole role = u == creator ? CommunityRole.OWNER
                        : k == (i % users.size()) ? CommunityRole.MODERATOR : CommunityRole.MEMBER;
                long joinedMinutesAgo = 3L * 24 * 60 - 30L * k;
                ensure(t, CommunityMember.class, key("community", c, "user", u), () -> {
                    CommunityMember m = new CommunityMember();
                    m.setCommunity(c);
                    m.setUser(u);
                    m.setRole(role);
                    m.setJoinedAt(now.minus(Duration.ofMinutes(joinedMinutesAgo)));
                    return m;
                });
            }
        }
    }

    private void seedThreads(Tally t, List<User> users, Map<String, Community> rooms) {
        Instant now = clock.get();
        int r = 0;
        for (CommunitySeeder.Starter s : CommunitySeeder.STARTERS) {
            Community c = rooms.get(s.name());
            if (c == null) {
                continue;
            }
            User host = users.get(r % users.size());
            ensure(t, CommunityThread.class, key("community", c, "title", s.welcomeTitle()), () -> {
                CommunityThread w = new CommunityThread();
                w.setCommunity(c);
                w.setAuthor(host);
                w.setTitle(s.welcomeTitle());
                w.setBody(s.welcomeBody());
                w.setPinned(true);
                w.setCreatedAt(now.minus(Duration.ofDays(3)));
                w.setLastActivityAt(now.minus(Duration.ofDays(3)));
                return w;
            });
            int k = 0;
            for (ThreadSeed ts : DemoContent.threadsFor(s.name())) {
                User author = users.get((r + 3 + k) % users.size());
                Instant started = now.minus(Duration.ofHours(60 - 20L * k - r));
                CommunityThread thread = store.findOne(CommunityThread.class, key("community", c, "title", ts.title()))
                        .map(x -> {
                            t.existed++;
                            return x;
                        })
                        .orElseGet(() -> {
                            CommunityThread x = new CommunityThread();
                            x.setCommunity(c);
                            x.setAuthor(author);
                            x.setTitle(ts.title());
                            x.setBody(ts.body());
                            x.setCreatedAt(started);
                            x.setLastActivityAt(started.plus(Duration.ofHours(ts.replies().length)));
                            t.created++;
                            return store.save(x);
                        });
                for (int j = 0; j < ts.replies().length; j++) {
                    User replier = users.get((r + 4 + j) % users.size());
                    String body = ts.replies()[j];
                    Instant at = started.plus(Duration.ofHours(j + 1L));
                    ensure(t, CommunityPost.class, key("thread", thread, "body", body), () -> {
                        CommunityPost p = new CommunityPost();
                        p.setThread(thread);
                        p.setAuthor(replier);
                        p.setBody(body);
                        p.setCreatedAt(at);
                        return p;
                    });
                }
                k++;
            }
            r++;
        }
    }

    private void seedRoomChat(Tally t, List<User> users, Map<String, Community> rooms) {
        Instant now = clock.get();
        int r = 0;
        for (Map.Entry<String, Community> e : rooms.entrySet()) {
            Community c = e.getValue();
            List<ChatLine> lines = DemoContent.chatFor(e.getKey());
            List<CommunityChatMessage> saved = new ArrayList<>();
            for (int i = 0; i < lines.size(); i++) {
                ChatLine line = lines.get(i);
                User sender = users.get(line.sender() % users.size());
                boolean sticker = line.text().startsWith("sticker:");
                String sticky = sticker ? line.text().substring("sticker:".length()) : null;
                String body = sticker ? "" : line.text();
                // spread over the last 3 days, oldest first, each room a little offset
                Instant at = now.minus(Duration.ofMinutes(3L * 24 * 60 - 7L * r - (long) i * 200));
                Map<String, Object> k = sticker ? key("community", c, "sender", sender, "stickerKey", sticky)
                        : key("community", c, "sender", sender, "body", body);
                saved.add(store.findOne(CommunityChatMessage.class, k).map(x -> {
                    t.existed++;
                    return x;
                }).orElseGet(() -> {
                    CommunityChatMessage m = new CommunityChatMessage();
                    m.setCommunity(c);
                    m.setSender(sender);
                    m.setMessageType(sticker ? ChatMessageType.STICKER : ChatMessageType.TEXT);
                    m.setBody(body);
                    m.setStickerKey(sticky);
                    m.setCreatedAt(at);
                    t.created++;
                    return store.save(m);
                }));
            }
            for (int i = 0; i < DemoContent.ROOM_REACTION_LINES.length; i++) {
                int[] rx = DemoContent.ROOM_REACTION_LINES[i];
                if (rx[0] >= saved.size()) {
                    continue;
                }
                CommunityChatMessage m = saved.get(rx[0]);
                User reactor = users.get(rx[1] % users.size());
                String emoji = DemoContent.ROOM_REACTION_EMOJI.get(i);
                ensure(t, MessageReaction.class,
                        key("scope", ChatScope.COMMUNITY, "messageId", m.getId(), "user", reactor), () -> {
                            MessageReaction x = new MessageReaction();
                            x.setScope(ChatScope.COMMUNITY);
                            x.setMessageId(m.getId());
                            x.setUser(reactor);
                            x.setEmoji(emoji);
                            x.setCreatedAt(m.getCreatedAt().plus(Duration.ofMinutes(3)));
                            return x;
                        });
            }
            // Read markers: everyone has read the room except the first account, who has a few unread messages
            long last = saved.get(saved.size() - 1).getId();
            long almost = saved.get(Math.max(0, saved.size() - 4)).getId();
            for (int k = 0; k < users.size(); k++) {
                User u = users.get(k);
                long upTo = k == 0 ? almost : last;
                ensure(t, CommunityChatRead.class, key("communityId", c.getId(), "userId", u.getId()), () -> {
                    CommunityChatRead read = new CommunityChatRead();
                    read.setCommunityId(c.getId());
                    read.setUserId(u.getId());
                    read.setLastReadMessageId(upTo);
                    read.setUpdatedAt(now);
                    return read;
                });
            }
            r++;
        }
    }

    private void seedDirect(Tally t, List<User> users) {
        Instant now = clock.get();
        int d = 0;
        for (DmSeed s : DemoContent.DMS) {
            User a = users.get(s.a() % users.size());
            User b = users.get(s.b() % users.size());
            if (a == b || a.getId().equals(b.getId())) {
                continue;
            }
            User low = a.getId() < b.getId() ? a : b;
            User high = low == a ? b : a;
            Instant start = now.minus(Duration.ofHours(50 - 11L * d++));
            DirectConversation conv = store.findOne(DirectConversation.class, key("userA", low, "userB", high))
                    .map(x -> {
                        t.existed++;
                        return x;
                    })
                    .orElseGet(() -> {
                        DirectConversation x = new DirectConversation();
                        x.setUserA(low);
                        x.setUserB(high);
                        x.setStartedById(a.getId());
                        x.setCreatedAt(start);
                        t.created++;
                        return store.save(x);
                    });
            Instant lastAt = null;
            for (int i = 0; i < s.lines().length; i++) {
                String[] line = s.lines()[i];
                User sender = "a".equals(line[0]) ? a : b;
                boolean sticker = line[1].startsWith("sticker:");
                String sticky = sticker ? line[1].substring("sticker:".length()) : null;
                String body = sticker ? "" : line[1];
                Instant at = start.plus(Duration.ofMinutes(25L * i));
                boolean unread = i >= s.lines().length - s.unreadTail();
                Map<String, Object> k = sticker
                        ? key("conversation", conv, "sender", sender, "stickerKey", sticky)
                        : key("conversation", conv, "sender", sender, "body", body);
                boolean created = ensure(t, DirectMessage.class, k, () -> {
                    DirectMessage m = new DirectMessage();
                    m.setConversation(conv);
                    m.setSender(sender);
                    m.setBody(body);
                    m.setMessageType(sticker ? ChatMessageType.STICKER : ChatMessageType.TEXT);
                    m.setStickerKey(sticky);
                    m.setCreatedAt(at);
                    m.setDeliveredAt(at.plusSeconds(5));
                    m.setReadAt(unread ? null : at.plus(Duration.ofMinutes(2)));
                    return m;
                });
                if (created) {
                    lastAt = at;
                }
            }
            if (lastAt != null && (conv.getLastMessageAt() == null || conv.getLastMessageAt().isBefore(lastAt))) {
                conv.setLastMessageAt(lastAt);
                store.save(conv);
            }
        }
    }

    // ---------- Service providers (Module 3, Zarif) ----------

    private record OfferingSeed(String name, String description, Integer price, int minutes) {}

    private record ProviderSeed(String email, String person, ProviderType type, String business, String area,
                                String address, double lat, double lng, String phone, String hours,
                                String description, List<OfferingSeed> offerings) {}

    /** Fictional Dhaka businesses; every account uses a fictional @pettis.example address. */
    static final List<String> PROVIDER_EMAILS = List.of("pawcare.clinic@pettis.example",
            "banani.vet@pettis.example", "fluffy.grooming@pettis.example", "shine.paws@pettis.example",
            "goodboy.training@pettis.example", "smart.tails@pettis.example", "petride.dhaka@pettis.example",
            "safe.paws.transport@pettis.example");

    private static List<ProviderSeed> providerSeeds() {
        return List.of(
                new ProviderSeed(PROVIDER_EMAILS.get(0), "Nadia Karim", ProviderType.VET_CLINIC,
                        "PawCare Clinic Dhanmondi", "Dhanmondi", "Road 27, Dhanmondi, Dhaka", 23.7461, 90.3742,
                        "01711-000101", "Sat-Thu 9am-9pm",
                        "Small-animal clinic for check-ups, vaccinations and minor procedures.",
                        List.of(new OfferingSeed("General check-up", "Full physical exam and weight check.", 800, 30),
                                new OfferingSeed("Vaccination visit", "Core vaccines with a printed record.", 1200, 30),
                                new OfferingSeed("Dental cleaning", "Scaling and polishing under light sedation.",
                                        3500, 90))),
                new ProviderSeed(PROVIDER_EMAILS.get(1), "Shafiq Alam", ProviderType.VET_CLINIC,
                        "Banani Animal Hospital", "Banani", "Road 11, Banani, Dhaka", 23.7937, 90.4066,
                        "01711-000102", "Every day 10am-10pm",
                        "Animal hospital with in-house lab and X-ray.",
                        List.of(new OfferingSeed("Consultation", "Visit with a staff veterinarian.", 1000, 30),
                                new OfferingSeed("Blood test panel", "Complete blood count and chemistry.", 2500, 45))),
                new ProviderSeed(PROVIDER_EMAILS.get(2), "Rumana Haque", ProviderType.GROOMING,
                        "Fluffy Grooming Studio", "Gulshan", "Gulshan Avenue, Gulshan 1, Dhaka", 23.7808, 90.4168,
                        "01711-000103", "Sat-Thu 11am-8pm",
                        "Gentle grooming for dogs and cats, with a cat-only quiet room.",
                        List.of(new OfferingSeed("Bath and blow-dry", "Shampoo, conditioner and dry.", 900, 60),
                                new OfferingSeed("Full groom", "Bath, haircut, nails and ears.", 1800, 120),
                                new OfferingSeed("Nail trim", "Quick nail trim and filing.", 300, 15))),
                new ProviderSeed(PROVIDER_EMAILS.get(3), "Tariq Hossain", ProviderType.GROOMING,
                        "Shine Paws Mobile Grooming", "Uttara", "Sector 7, Uttara, Dhaka", 23.8728, 90.3984,
                        "01711-000104", "Every day 9am-6pm",
                        "Grooming van that comes to your home.",
                        List.of(new OfferingSeed("Home bath", "Bath at your doorstep.", 1200, 60),
                                new OfferingSeed("De-shedding treatment", "For heavy shedders.", null, 90))),
                new ProviderSeed(PROVIDER_EMAILS.get(4), "Imtiaz Rahman", ProviderType.TRAINING,
                        "Good Boy Training Academy", "Mirpur", "Section 10, Mirpur, Dhaka", 23.8069, 90.3687,
                        "01711-000105", "Fri-Sat 8am-12pm",
                        "Positive-reinforcement obedience classes for puppies and adult dogs.",
                        List.of(new OfferingSeed("Puppy basics session", "Sit, stay, recall and leash manners.",
                                        1500, 60),
                                new OfferingSeed("Behaviour assessment", "One-to-one assessment and a plan.", 2000, 90),
                                new OfferingSeed("Group class (single)", "Drop-in group obedience class.", 700, 60))),
                new ProviderSeed(PROVIDER_EMAILS.get(5), "Farzana Ahmed", ProviderType.TRAINING,
                        "Smart Tails Behaviour Centre", "Bashundhara", "Block C, Bashundhara R/A, Dhaka", 23.8193,
                        90.4526, "01711-000106", "Sun-Thu 4pm-9pm",
                        "Help with barking, leash pulling, anxiety and cat litter problems.",
                        List.of(new OfferingSeed("Anxiety coaching", "For dogs who panic when left alone.", 2200, 60),
                                new OfferingSeed("Cat behaviour visit", "Litter, scratching and play advice.", 1800,
                                        60))),
                new ProviderSeed(PROVIDER_EMAILS.get(6), "Kamal Uddin", ProviderType.TRANSPORT,
                        "PetRide Dhaka", "Mohakhali", "Mohakhali DOHS, Dhaka", 23.7809, 90.3984, "01711-000107",
                        "Every day 7am-11pm", "AC car with crates for dogs and cats, clinic and airport runs.",
                        List.of()),
                new ProviderSeed(PROVIDER_EMAILS.get(7), "Sumon Das", ProviderType.TRANSPORT,
                        "Safe Paws Transport", "Motijheel", "Motijheel C/A, Dhaka", 23.7330, 90.4172, "01711-000108",
                        "Sat-Thu 8am-8pm", "Van with secured carriers for large dogs and multi-pet moves.",
                        List.of()));
    }

    /**
     * About 8 fictional Dhaka providers with 2-3 offerings each. Accounts are created through the same register path
     * and SEED_DEMO_PASSWORD as the other demo accounts, then switched to PROVIDER. Existing ones are reused.
     */
    void seedProviders(Tally t, String password) {
        for (ProviderSeed s : providerSeeds()) {
            Optional<User> existing = store.findUserByEmail(s.email());
            User user;
            if (existing.isPresent()) {
                user = existing.get();
            } else if (password != null) {
                user = store.register(s.person(), s.email(), password);
            } else {
                t.note = "no new provider accounts: set " + PASSWORD_VARIABLE;
                continue;
            }
            if (user.getRole() != AccountRole.PROVIDER) {
                if (user.getRole() != null && user.getRole() != AccountRole.OWNER) {
                    continue; // never turn a vet into a provider
                }
                user.setRole(AccountRole.PROVIDER);
                user.setPhone(s.phone());
                user = store.save(user);
            }
            Optional<ServiceProvider> found = store.findOne(ServiceProvider.class, Map.of("user", user));
            if (found.isPresent()) {
                t.existed++;
                continue;
            }
            ServiceProvider sp = new ServiceProvider();
            sp.setUser(user);
            sp.setType(s.type());
            sp.setBusinessName(s.business());
            sp.setDescription(s.description());
            sp.setCity("Dhaka");
            sp.setArea(s.area());
            sp.setAddress(s.address());
            sp.setLatitude(s.lat());
            sp.setLongitude(s.lng());
            sp.setPhone(s.phone());
            sp.setOpeningHours(s.hours());
            sp = store.save(sp);
            for (OfferingSeed o : s.offerings()) {
                ServiceOffering offering = new ServiceOffering();
                offering.setProvider(sp);
                offering.setName(o.name());
                offering.setDescription(o.description());
                offering.setPrice(o.price() == null ? null : java.math.BigDecimal.valueOf(o.price()));
                offering.setDurationMinutes(o.minutes());
                store.save(offering);
            }
            t.created++;
        }
    }

    /** One fictional volunteer account (Module 3, Pronoy). */
    private record VolunteerSeed(String person, String email, String area, double lat, double lng,
                                 List<VolunteerSkill> skills, boolean vehicle, int fosterCapacity, String bio) {}

    private static List<VolunteerSeed> volunteerSeeds() {
        return List.of(
                new VolunteerSeed("Rafi Ahmed", "rafi.volunteer@pettis.example", "Dhanmondi", 23.7465, 90.3760,
                        List.of(VolunteerSkill.FIRST_AID, VolunteerSkill.RESCUE_HANDLING, VolunteerSkill.TRANSPORT),
                        true, 0, "Weekend rescuer with a car and a first-aid kit."),
                new VolunteerSeed("Nadia Karim", "nadia.volunteer@pettis.example", "Mirpur", 23.8223, 90.3654,
                        List.of(VolunteerSkill.FOSTER_CARE, VolunteerSkill.VET_ASSISTANCE), false, 2,
                        "Vet nursing student, happy to foster kittens and small dogs."),
                new VolunteerSeed("Tanvir Hasan", "tanvir.volunteer@pettis.example", "Gulshan", 23.7925, 90.4078,
                        List.of(VolunteerSkill.CAPTURE_AND_CALMING, VolunteerSkill.RESCUE_HANDLING), false, 0,
                        "Experienced with scared street dogs."));
    }

    /** Fictional volunteer accounts (@pettis.example, same password mechanism as the other demo accounts). */
    List<User> seedVolunteers(Tally t, String password) {
        List<User> volunteerUsers = new ArrayList<>();
        int phone = 101;
        for (VolunteerSeed s : volunteerSeeds()) {
            String number = "01700-000" + phone++;
            Optional<User> existing = store.findUserByEmail(s.email());
            User user;
            if (existing.isPresent()) {
                user = existing.get();
            } else if (password != null) {
                user = store.register(s.person(), s.email(), password);
            } else {
                t.note = "no new volunteer accounts: set " + PASSWORD_VARIABLE;
                continue;
            }
            if (user.getRole() != AccountRole.VOLUNTEER) {
                if (user.getRole() != null && user.getRole() != AccountRole.OWNER) {
                    continue; // never turn a vet or provider into a volunteer
                }
                user.setRole(AccountRole.VOLUNTEER);
                user.setPhone(number);
                user = store.save(user);
            }
            volunteerUsers.add(user);
            User owner = user;
            ensure(t, VolunteerProfile.class, key("user", user), () -> {
                VolunteerProfile p = new VolunteerProfile();
                p.setUser(owner);
                p.setCity("Dhaka");
                p.setArea(s.area());
                p.setLatitude(s.lat());
                p.setLongitude(s.lng());
                p.setRadiusKm(15);
                p.getSkills().addAll(s.skills());
                p.setHasVehicle(s.vehicle());
                p.setCanFoster(s.fosterCapacity() > 0);
                p.setFosterCapacity(s.fosterCapacity());
                p.setBio(s.bio());
                p.setPhone(number);
                return p;
            });
        }
        return volunteerUsers;
    }

    /**
     * Module 3 (Pronoy): the volunteers, blood donor profiles for up to three demo dogs and cats, one open stray
     * rescue case and one open foster request. Idempotent like every other step.
     */
    private void seedRescue(Tally t, List<User> users, Map<User, List<Pet>> pets, String password) {
        List<User> volunteerUsers = seedVolunteers(t, password);
        LocalDate today = LocalDate.now(zone);
        String[][] areas = {{"Dhanmondi", "23.7461", "90.3742"}, {"Banani", "23.7937", "90.4066"},
                {"Uttara", "23.8759", "90.3795"}};
        int i = 0;
        for (List<Pet> list : pets.values()) {
            for (Pet pet : list) {
                BloodSpecies species = BloodRules.speciesOf(pet.getSpecies());
                if (species == null || i >= areas.length) {
                    continue;
                }
                String[] area = areas[i++];
                boolean dog = species == BloodSpecies.DOG;
                ensure(t, BloodDonorProfile.class, key("pet", pet), () -> {
                    BloodDonorProfile d = new BloodDonorProfile();
                    d.setPet(pet);
                    d.setOwner(pet.getOwner());
                    d.setSpecies(species);
                    d.setBloodType(dog ? BloodRules.DOG_NEGATIVE : "A");
                    d.setWeightKg(dog ? 28.5 : 4.6);
                    d.setAgeYears(Math.max(BloodRules.MIN_AGE_YEARS, Math.min(BloodRules.MAX_AGE_YEARS,
                            pet.getAgeYears() == null ? 3 : pet.getAgeYears())));
                    d.setVaccinationUpToDate(true);
                    d.setHealthyNoMedication(true);
                    d.setLastDonationDate(today.minusDays(120));
                    d.setCity("Dhaka");
                    d.setArea(area[0]);
                    d.setLatitude(Double.parseDouble(area[1]));
                    d.setLongitude(Double.parseDouble(area[2]));
                    d.setAvailable(true);
                    d.setNotes("Demo donor - calm with vets.");
                    return d;
                });
            }
        }

        User reporter = users.get(0);
        String strayText = "Injured street dog limping near the lake. Friendly but scared, left front paw hurt.";
        ensure(t, RescueCase.class, key("description", strayText), () -> {
            RescueCase c = new RescueCase();
            c.setReporter(reporter);
            c.setSource(RescueSource.STRAY_REPORT);
            c.setSpecies("Dog");
            c.setDescription(strayText);
            c.setCondition(SosUrgency.HIGH);
            c.setAddress("Near Dhanmondi Lake, Dhaka");
            c.setLatitude(23.7457);
            c.setLongitude(90.3781);
            c.setStatus(RescueStatus.OPEN);
            return c;
        });

        User poster = users.size() > 1 ? users.get(1) : users.get(0);
        String fosterText = "Two-month-old kitten found alone near a market. Eats on her own and uses a litter tray.";
        ensure(t, FosterRequest.class, key("animalDescription", fosterText), () -> {
            FosterRequest f = new FosterRequest();
            f.setPoster(poster);
            f.setSpecies("Cat");
            f.setAnimalDescription(fosterText);
            f.setCareNeeded("A warm, quiet room and a deworming visit. Food can be provided.");
            f.setEstimatedDays(14);
            f.setCity("Dhaka");
            f.setArea("Mirpur");
            f.setStatus(FosterStatus.OPEN);
            return f;
        });
        if (volunteerUsers.isEmpty() && t.note == null) {
            t.note = "no volunteer accounts available";
        }
    }

    private void seedNotifications(Tally t, List<User> users, Map<String, Community> rooms) {
        Instant now = clock.get();
        User me = users.get(0);
        User other = users.get(Math.min(3, users.size() - 1));
        if (other == me && users.size() > 1) {
            other = users.get(1);
        }
        Community dogs = rooms.get("Dog Lovers Bangladesh");
        Community health = rooms.get("Pet Health and Nutrition");
        String name = other.getFullName();
        List<Object[]> items = new ArrayList<>();
        items.add(new Object[] {NotificationType.MESSAGE, "New message from " + name,
                "Also, are you coming to the park meetup?", "/communities/messages", null, 2});
        if (dogs != null) {
            items.add(new Object[] {NotificationType.COMMUNITY_MESSAGE, "3 new messages in " + dogs.getName(),
                    "Good night everyone.", "/communities/messages?room=" + dogs.getId(),
                    ChatRealtime.roomGroup(dogs.getId()), 3});
            items.add(new Object[] {NotificationType.NEW_REPLY, "New reply in \"Best time for walks in summer?\"",
                    "Check the pavement with your hand first!", "/communities/" + dogs.getId(), null, 1});
        }
        if (health != null) {
            items.add(new Object[] {NotificationType.MENTION, name + " mentioned you in " + health.getName(),
                    "Thanks, very useful.", "/communities/messages?room=" + health.getId(), null, 1});
            items.add(new Object[] {NotificationType.MEMBER_JOINED, "A new member joined " + health.getName(),
                    "Say hello in the chat.", "/communities/" + health.getId(), null, 1});
        }
        int i = 0;
        for (Object[] it : items) {
            long minutesAgo = 15L + 95L * i++;
            ensure(t, UserNotification.class, key("user", me, "title", it[1]), () -> {
                UserNotification n = new UserNotification();
                n.setUser(me);
                n.setType((NotificationType) it[0]);
                n.setTitle((String) it[1]);
                n.setBody((String) it[2]);
                n.setLink((String) it[3]);
                n.setGroupKey((String) it[4]);
                n.setCount((Integer) it[5]);
                n.setReadAt(null);
                n.setCreatedAt(now.minus(Duration.ofMinutes(minutesAgo)));
                return n;
            });
        }
    }

    private void importPlaces(Tally t) {
        if (importer == null) {
            t.note = "skipped: importer not available";
            return;
        }
        NearbyRealPlaceImporter.ImportResult r = importer.importGreaterDhaka();
        t.created = r.created();
        t.existed = r.updated();
        t.note = r.summary() + " (\"existed\" = updated rows)";
    }

    // ---------- Helpers ----------

    /** Saves make() unless an entity with the key exists. Returns true when one was created. */
    private <T> boolean ensure(Tally t, Class<T> type, Map<String, Object> key, Supplier<T> make) {
        if (store.findOne(type, key).isPresent()) {
            t.existed++;
            return false;
        }
        store.save(make.get());
        t.created++;
        return true;
    }

    /** Up to n users that are different people (first account of each person, in file order). */
    private static List<User> distinctPeople(List<User> users, int n) {
        List<User> out = new ArrayList<>();
        for (int i : new int[] {0, 3, 4, 5, 1, 2}) {
            if (i < users.size() && !out.contains(users.get(i)) && out.size() < n) {
                out.add(users.get(i));
            }
        }
        return out;
    }

    static Map<String, Object> key(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }

    private static String text(JsonNode n, String field) {
        JsonNode v = n.path(field);
        return v.isTextual() && !v.asText().isBlank() ? v.asText().trim() : null;
    }

    private static String append(String note, String more) {
        return note == null ? more : note + "; " + more;
    }
}
