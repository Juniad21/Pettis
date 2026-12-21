package com.pettis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pettis.assistant.model.ChatMessage;
import com.pettis.auth.model.User;
import com.pettis.communities.model.Community;
import com.pettis.communities.model.CommunityMember;
import com.pettis.communities.model.CommunityRole;
import com.pettis.communities.model.CommunityThread;
import com.pettis.demo.DemoDataSeeder;
import com.pettis.demo.DemoDataSeeder.Report;
import com.pettis.demo.DemoDataSeeder.Row;
import com.pettis.demo.DemoSeedStore;
import com.pettis.education.model.EducationResource;
import com.pettis.healthrecords.model.HealthRecord;
import com.pettis.healthrecords.model.RecordType;
import com.pettis.lostfound.model.PetReport;
import com.pettis.messaging.model.CommunityChatMessage;
import com.pettis.messaging.model.DirectMessage;
import com.pettis.notifications.model.UserNotification;
import com.pettis.petid.dto.PetDtos.PetRequest;
import com.pettis.petid.model.Pet;
import com.pettis.petid.model.ScanAlert;
import com.pettis.posts.model.PetPost;
import com.pettis.sos.model.SosOffer;
import com.pettis.sos.model.SosRequest;
import com.pettis.sos.model.SosStatus;
import com.pettis.vaccinations.model.Vaccination;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Demo data seeder tests with an in-memory {@link DemoSeedStore}: no database, no network, no real accounts. The
 * users file here uses example.com addresses only. Also checks that no real email address is in any file git
 * tracks (or would add).
 */
class DemoDataSeederUnitTests {

    private static final String PASSWORD = "demo-pass-for-tests";
    private static final Instant NOW = Instant.parse("2026-12-08T06:00:00Z");
    private static final ZoneId DHAKA = ZoneId.of("Asia/Dhaka");

    @TempDir
    Path dir;

    // ---------- In-memory store: natural-key lookups by reflection ----------

    static final class MemoryStore implements DemoSeedStore {
        final List<Object> rows = new ArrayList<>();
        final Map<String, User> users = new HashMap<>();
        final List<String> passwordsUsed = new ArrayList<>();
        Class<?> failOn;
        private long nextId = 1;

        @Override
        public <T> Optional<T> findOne(Class<T> type, Map<String, Object> where) {
            return rows.stream().filter(type::isInstance).map(type::cast).filter(e -> matches(e, where)).findFirst();
        }

        @Override
        public long count(Class<?> type, Map<String, Object> where) {
            return rows.stream().filter(type::isInstance).filter(e -> matches(e, where)).count();
        }

        @Override
        public <T> T save(T entity) {
            if (failOn != null && failOn.isInstance(entity)) {
                throw new IllegalStateException("simulated database error");
            }
            if (id(entity) == null) {
                invoke(entity, "setId", nextId++);
                rows.add(entity);
            }
            return entity;
        }

        @Override
        public <T> T inTransaction(Supplier<T> work) {
            return work.get();
        }

        @Override
        public Optional<User> findUserByEmail(String email) {
            return Optional.ofNullable(users.get(email.toLowerCase(Locale.ROOT)));
        }

        @Override
        public User register(String fullName, String email, String password) {
            passwordsUsed.add(password);
            User u = new User();
            u.setId(nextId++);
            u.setFullName(fullName);
            u.setEmail(email.toLowerCase(Locale.ROOT));
            u.setPasswordHash("hashed");
            users.put(u.getEmail(), u);
            return u;
        }

        @Override
        public void resetPassword(User user, String rawPassword) {
            passwordsUsed.add(rawPassword);
            user.setPasswordHash("reset:" + rawPassword.length());
        }

        @Override
        public Pet createPet(User owner, PetRequest req) {
            Pet p = new Pet();
            p.setOwner(owner);
            p.setName(req.name());
            p.setSpecies(req.species());
            p.setBreed(req.breed());
            p.setAgeYears(req.ageYears());
            p.setPhotoUrl(req.photoUrl());
            p.setOwnerName(req.ownerName());
            p.setOwnerPhone(req.ownerPhone());
            p.setTagCode("TAG" + nextId);
            return save(p);
        }

        <T> List<T> all(Class<T> type) {
            return rows.stream().filter(type::isInstance).map(type::cast).toList();
        }

        private static boolean matches(Object e, Map<String, Object> where) {
            for (Map.Entry<String, Object> w : where.entrySet()) {
                Object actual = property(e, w.getKey());
                Object expected = w.getValue();
                if (id(actual) != null || id(expected) != null) {
                    if (!Objects.equals(id(actual), id(expected))) {
                        return false;
                    }
                } else if (!Objects.equals(actual, expected)) {
                    return false;
                }
            }
            return true;
        }

        private static Object property(Object e, String name) {
            String cap = Character.toUpperCase(name.charAt(0)) + name.substring(1);
            for (String getter : new String[] {"get" + cap, "is" + cap}) {
                try {
                    return e.getClass().getMethod(getter).invoke(e);
                } catch (NoSuchMethodException ignored) {
                    // try the next form
                } catch (ReflectiveOperationException ex) {
                    throw new IllegalStateException(ex);
                }
            }
            throw new AssertionError("No property " + name + " on " + e.getClass().getSimpleName());
        }

        private static Object id(Object o) {
            if (o == null || o instanceof String || o instanceof Number || o instanceof Enum || o instanceof Boolean) {
                return null;
            }
            try {
                Method m = o.getClass().getMethod("getId");
                return m.invoke(o);
            } catch (ReflectiveOperationException ex) {
                return null;
            }
        }

        private static void invoke(Object o, String name, Long value) {
            try {
                o.getClass().getMethod(name, Long.class).invoke(o, value);
            } catch (ReflectiveOperationException ex) {
                throw new IllegalStateException(ex);
            }
        }
    }

    // ---------- helpers ----------

    private Path usersFile() throws IOException {
        Path f = dir.resolve("demo-users.local.json");
        Files.writeString(f, """
                {"accounts":[
                  {"person":"Tester One","displayName":"Tester One","email":"one@example.com","role":"OWNER"},
                  {"person":"Tester One","displayName":"One (second)","email":"one.b@example.com"},
                  {"person":"Tester One","displayName":"One (third)","email":"ONE.C@example.com"},
                  {"person":"Tester Two","email":"two@example.com"},
                  {"person":"Tester Three","email":"three@example.com"},
                  {"person":"Tester Four","email":"four@example.com"},
                  {"person":"No Email Person","email":""}
                ]}""", StandardCharsets.UTF_8);
        return f;
    }

    private static DemoDataSeeder seeder(MemoryStore store, String password, List<Path> files, boolean enabled) {
        Map<String, String> env = new HashMap<>();
        if (password != null) {
            env.put(DemoDataSeeder.PASSWORD_VARIABLE, password);
        }
        return new DemoDataSeeder(store, env::get, files, null, DHAKA, () -> NOW, enabled);
    }

    private static Row row(Report r, String feature) {
        return r.row(feature).orElseThrow(() -> new AssertionError("no row " + feature));
    }

    // ---------- tests ----------

    @Test
    void doesNothingUnlessEnabled() throws IOException {
        MemoryStore store = new MemoryStore();
        seeder(store, PASSWORD, List.of(usersFile()), false).onReady();
        assertTrue(store.rows.isEmpty());
        assertTrue(store.users.isEmpty());
    }

    @Test
    void missingUsersFileCreatesNoAccounts() {
        MemoryStore store = new MemoryStore();
        Report r = seeder(store, PASSWORD, List.of(dir.resolve("nope.json")), true).run();

        assertTrue(store.users.isEmpty());
        assertTrue(store.rows.isEmpty());
        assertEquals(0, row(r, "Accounts").created());
        assertTrue(row(r, "Accounts").note().contains(DemoDataSeeder.USERS_FILE), "says how to create the file");
        for (String skipped : List.of("Marketplace", "Care hub", "Tele-vet")) {
            assertTrue(row(r, skipped).note().contains("DemoActivitySeeder"));
        }
    }

    @Test
    void missingOrShortPasswordCreatesNoAccounts() throws IOException {
        for (String bad : new String[] {null, "", "short7!"}) {
            MemoryStore store = new MemoryStore();
            Report r = seeder(store, bad, List.of(usersFile()), true).run();
            assertTrue(store.users.isEmpty(), "password: " + bad);
            assertTrue(store.rows.isEmpty());
            assertTrue(row(r, "Accounts").note().contains(DemoDataSeeder.PASSWORD_VARIABLE));
            assertTrue(row(r, "Accounts").note().contains("8"));
        }
    }

    @Test
    void seedsEveryFeatureOnceAndIsIdempotent() throws IOException {
        MemoryStore store = new MemoryStore();
        DemoDataSeeder s = seeder(store, PASSWORD, List.of(usersFile()), true);

        Report first = s.run();
        assertEquals(6, row(first, "Accounts").created(), "the entry without an email is skipped");
        assertTrue(row(first, "Accounts").note().contains("No Email Person"));
        assertEquals(List.of(PASSWORD), store.passwordsUsed.stream().distinct().toList());
        assertTrue(store.users.containsKey("one.c@example.com"), "emails are stored in lower case");
        assertFalse(first.table().contains(PASSWORD), "the password is never in the summary");

        // Pets: 2-3 per account, created through the pet service (tag codes)
        for (User u : store.users.values()) {
            if (isFictional(u)) {
                continue; // providers and volunteers have no pets
            }
            long pets = store.all(Pet.class).stream().filter(p -> p.getOwner() == u).count();
            assertTrue(pets >= 2 && pets <= 3, u.getFullName() + " has " + pets);
        }
        assertTrue(store.all(Pet.class).stream().allMatch(p -> p.getTagCode() != null && p.getPhotoUrl() == null));

        assertFalse(store.all(ScanAlert.class).isEmpty());
        assertTrue(store.all(ScanAlert.class).stream().noneMatch(ScanAlert::isNotified), "no ntfy pushes");

        // Vaccinations: past, upcoming and overdue; at most 4 reminders (they send real emails)
        List<Vaccination> vax = store.all(Vaccination.class);
        LocalDate today = LocalDate.ofInstant(NOW, DHAKA);
        assertTrue(vax.stream().anyMatch(v -> v.getNextDueOn() != null && v.getNextDueOn().isBefore(today)));
        assertTrue(vax.stream().anyMatch(v -> v.getNextDueOn() != null && v.getNextDueOn().isAfter(today)));
        assertTrue(vax.stream().noneMatch(v -> v.getVaccinatedOn().isAfter(today)));
        assertTrue(vax.stream().allMatch(v -> v.getNextDueOn() == null || v.getNextDueOn().isAfter(v.getVaccinatedOn())));
        long reminders = vax.stream().filter(Vaccination::isReminderEnabled).count();
        assertTrue(reminders >= 1 && reminders <= DemoDataSeeder.MAX_REMINDERS, "reminders: " + reminders);
        assertTrue(vax.stream().filter(Vaccination::isReminderEnabled).allMatch(v -> v.getNextDueOn() != null));
        for (Pet p : store.all(Pet.class)) {
            long n = vax.stream().filter(v -> v.getPet() == p).count();
            assertTrue(n >= 3 && n <= 5, p.getName() + " has " + n);
        }

        // Health: follow-ups and exactly one clear allergy
        List<HealthRecord> health = store.all(HealthRecord.class);
        assertEquals(1, health.stream().filter(h -> h.getType() == RecordType.ALLERGY).count());
        assertTrue(health.stream().anyMatch(h -> h.getFollowUpDate() != null && h.getFollowUpDate().isAfter(today)));

        // Education text only, no links
        assertTrue(store.all(EducationResource.class).stream().allMatch(e -> e.getVideoQuery() == null
                && !e.getContent().contains("http")));

        // AI assistant: two people, two short conversations each
        assertEquals(2, store.all(ChatMessage.class).stream().map(m -> m.getUser().getId()).distinct().count());

        // Lost & Found without photos, with a missing/found pair; SOS with accepted help
        List<PetReport> reports = store.all(PetReport.class);
        assertTrue(reports.size() >= 4 && reports.size() <= 6);
        assertTrue(reports.stream().allMatch(x -> x.getPhotoUrl() == null && x.getContactEmail() == null));
        List<SosRequest> sos = store.all(SosRequest.class);
        assertEquals(4, sos.size());
        assertTrue(sos.stream().anyMatch(x -> x.getStatus() == SosStatus.ACKNOWLEDGED && x.getRespondingUser() != null));
        assertTrue(sos.stream().allMatch(x -> x.getApproxArea() != null));
        assertFalse(store.all(SosOffer.class).isEmpty());

        // Posts: 8-10, text only
        List<PetPost> posts = store.all(PetPost.class);
        assertTrue(posts.size() >= 8 && posts.size() <= 10);

        // Communities: the 8 starters, mixed roles, pinned welcome thread, 15-30 chat messages per room
        List<Community> communities = store.all(Community.class);
        assertEquals(8, communities.size());
        assertEquals(6, communities.stream().map(c -> c.getCreatedBy().getId()).distinct().count(),
                "created by different demo users");
        assertTrue(store.all(CommunityMember.class).stream().anyMatch(m -> m.getRole() == CommunityRole.MODERATOR));
        for (Community c : communities) {
            List<CommunityThread> threads = store.all(CommunityThread.class).stream()
                    .filter(t -> t.getCommunity() == c).toList();
            assertTrue(threads.size() >= 2 && threads.size() <= 3);
            assertTrue(threads.stream().anyMatch(CommunityThread::isPinned));
            long chat = store.all(CommunityChatMessage.class).stream().filter(m -> m.getCommunity() == c).count();
            assertTrue(chat >= 15 && chat <= 30, c.getName() + ": " + chat);
        }
        assertTrue(store.all(CommunityChatMessage.class).stream().allMatch(m -> m.getMediaUrl() == null));
        assertTrue(store.all(DirectMessage.class).stream().anyMatch(m -> m.getReadAt() == null), "some unread DMs");
        assertTrue(store.all(UserNotification.class).stream().anyMatch(n -> n.getReadAt() == null));
        Instant threeDaysAgo = NOW.minusSeconds(3 * 24 * 3600 + 60);
        assertTrue(store.all(CommunityChatMessage.class).stream()
                .allMatch(m -> !m.getCreatedAt().isBefore(threeDaysAgo) && !m.getCreatedAt().isAfter(NOW)));

        // Second run: nothing new anywhere, nothing deleted
        int before = store.rows.size();
        Report second = s.run();
        assertEquals(before, store.rows.size());
        for (Row r : second.rows()) {
            assertEquals(0, r.created(), r.feature() + " created rows on the second run");
        }
        assertEquals(6, row(second, "Accounts").existed());
        assertTrue(row(second, "Vaccinations").existed() > 0);
    }

    /** The seeder also registers fictional providers and volunteers, which are not in the users file. */
    private static boolean isFictional(User u) {
        return u.getEmail().endsWith("@pettis.example");
    }

    private static long fictional(MemoryStore store) {
        return store.users.values().stream().filter(DemoDataSeederUnitTests::isFictional).count();
    }

    @Test
    void existingAccountsAreReusedUntouched() throws IOException {
        MemoryStore store = new MemoryStore();
        User existing = store.register("Original Name", "two@example.com", "their-own-password");
        store.passwordsUsed.clear();

        seeder(store, PASSWORD, List.of(usersFile()), true).run();

        assertEquals("Original Name", existing.getFullName());
        assertEquals("hashed", existing.getPasswordHash());
        assertEquals(5, store.passwordsUsed.size() - fictional(store), "only the five missing accounts were registered");
        assertTrue(store.all(Pet.class).stream().anyMatch(p -> p.getOwner() == existing), "demo records were added");
    }

    @Test
    void passwordResetOnlyForListedExistingAccounts() throws IOException {
        MemoryStore store = new MemoryStore();
        User listed = store.register("Original Name", "two@example.com", "lost-password");
        store.passwordsUsed.clear();
        Map<String, String> env = new HashMap<>();
        env.put(DemoDataSeeder.PASSWORD_VARIABLE, PASSWORD);
        env.put(DemoDataSeeder.RESET_VARIABLE, " Two@Example.com , someone-else@example.com");

        Report r = new DemoDataSeeder(store, env::get, List.of(usersFile()), null, DHAKA, () -> NOW, true).run();

        assertEquals("reset:" + PASSWORD.length(), listed.getPasswordHash());
        assertEquals("Original Name", listed.getFullName());
        assertTrue(row(r, "Accounts").note().contains("password reset"));
        // five new accounts registered plus exactly one reset; the unknown email is ignored
        assertEquals(6, store.passwordsUsed.size() - fictional(store));
    }

    @Test
    void oneFailingFeatureDoesNotStopTheOthers() throws IOException {
        MemoryStore store = new MemoryStore();
        store.failOn = SosRequest.class;
        Report r = seeder(store, PASSWORD, List.of(usersFile()), true).run();

        assertTrue(row(r, "SOS requests").note().contains("failed"));
        assertEquals(0, row(r, "SOS requests").created());
        assertTrue(row(r, "Pet posts").created() > 0);
        assertTrue(row(r, "Community chat").created() > 0);
        assertFalse(r.table().contains(PASSWORD));
    }

    @Test
    void usersFileAcceptsAnArrayAndDefaultsTheRole() throws Exception {
        var json = new com.fasterxml.jackson.databind.ObjectMapper().readTree(
                "[{\"person\":\"A\",\"email\":\" A@Example.com \"},{\"email\":\"no-person@example.com\"}]");
        java.lang.reflect.Method parse = DemoDataSeeder.class.getDeclaredMethod("parseAccounts",
                com.fasterxml.jackson.databind.JsonNode.class);
        parse.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<DemoDataSeeder.Account> list = (List<DemoDataSeeder.Account>) parse.invoke(null, json);
        assertEquals(1, list.size(), "entries without a person are ignored");
        assertEquals("a@example.com", list.get(0).email());
        assertEquals("OWNER", list.get(0).role());
    }

    // ---------- privacy ----------

    /**
     * No real email address (BRAC University or Gmail) in any file git tracks or would add. The real addresses
     * live only in backend/seed/demo-users.local.json, which .gitignore excludes.
     */
    @Test
    void noRealEmailAddressesInTrackedFiles() throws Exception {
        Path root = Path.of("").toAbsolutePath();
        if (!Files.isDirectory(root.resolve(".git")) && root.getParent() != null) {
            root = root.getParent();
        }
        Process git;
        try {
            git = new ProcessBuilder("git", "ls-files", "--cached", "--others", "--exclude-standard")
                    .directory(root.toFile()).redirectErrorStream(true).start();
        } catch (IOException e) {
            Assumptions.abort("git is not available");
            return;
        }
        List<String> files = new String(git.getInputStream().readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        Assumptions.assumeTrue(git.waitFor() == 0 && !files.isEmpty(), "not a git checkout");
        assertFalse(files.contains("backend/seed/demo-users.local.json"), "the users file must stay untracked");

        String domains = String.join("|", "g\\.bracu\\.ac\\.bd", "gmail\\.com");
        Pattern email = Pattern.compile("[A-Za-z0-9._%+-]+@(" + domains + ")", Pattern.CASE_INSENSITIVE);
        List<String> leaks = new ArrayList<>();
        for (String name : files) {
            Path f = root.resolve(name);
            if (name.contains("node_modules/") || !Files.isRegularFile(f) || Files.size(f) > 2_000_000) {
                continue;
            }
            String text = new String(Files.readAllBytes(f), StandardCharsets.ISO_8859_1);
            if (email.matcher(text).find()) {
                leaks.add(name);
            }
        }
        assertEquals(List.of(), leaks, "real email addresses must not be in tracked files");
    }
}
