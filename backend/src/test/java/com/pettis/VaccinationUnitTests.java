package com.pettis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pettis.auth.model.User;
import com.pettis.common.config.AppProperties;
import com.pettis.notifications.external.EmailService;
import com.pettis.notifications.external.EmailService.SendResult;
import com.pettis.petid.model.Pet;
import com.pettis.vaccinations.dto.VaccinationDtos.ReminderResult;
import com.pettis.vaccinations.model.DueStatus;
import com.pettis.vaccinations.model.Vaccination;
import com.pettis.vaccinations.repository.VaccinationRepository;
import com.pettis.vaccinations.service.VaccinationReminderService;
import com.pettis.vaccinations.service.VaccinationService;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * Stage 2 unit tests - plain JUnit, no Spring context, no database. Email tests talk only to a fake
 * provider (JDK HttpServer on a random local port); nothing reaches Brevo, Resend or SendGrid.
 */
class VaccinationUnitTests {

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 15);
    /** Obviously fake key; the tests check it never shows up in a result message. */
    private static final String FAKE_KEY = "xkeysib-FAKE-test-key-0000";
    private static final ObjectMapper JSON = new ObjectMapper();

    // ---------- due status ----------

    @Test
    void dueStatusNoneWithoutDueDate() {
        assertEquals(DueStatus.NONE, VaccinationService.dueStatus(TODAY, null));
    }

    @Test
    void dueStatusOverdueWhenInThePast() {
        assertEquals(DueStatus.OVERDUE, VaccinationService.dueStatus(TODAY, TODAY.minusDays(1)));
    }

    @Test
    void dueStatusDueSoonToday() {
        assertEquals(DueStatus.DUE_SOON, VaccinationService.dueStatus(TODAY, TODAY));
    }

    @Test
    void dueStatusDueSoonAtThirtyDays() {
        assertEquals(DueStatus.DUE_SOON, VaccinationService.dueStatus(TODAY, TODAY.plusDays(30)));
    }

    @Test
    void dueStatusUpcomingAfterThirtyOneDays() {
        assertEquals(DueStatus.UPCOMING, VaccinationService.dueStatus(TODAY, TODAY.plusDays(31)));
    }

    @Test
    void daysUntilCountsWholeDays() {
        assertNull(VaccinationService.daysUntil(TODAY, null));
        assertEquals(0L, VaccinationService.daysUntil(TODAY, TODAY));
        assertEquals(7L, VaccinationService.daysUntil(TODAY, TODAY.plusDays(7)));
        assertEquals(-3L, VaccinationService.daysUntil(TODAY, TODAY.minusDays(3)));
        // Across a month boundary and a leap day
        assertEquals(29L, VaccinationService.daysUntil(LocalDate.of(2028, 2, 1), LocalDate.of(2028, 3, 1)));
    }

    // ---------- EmailService configuration ----------

    @Test
    void emailServiceWithoutKeyIsNotConfiguredAndDoesNotThrow() {
        EmailService email = new EmailService("brevo", "", "", "Pettis");
        assertFalse(email.isConfigured());
        assertEquals("brevo", email.provider());
        SendResult r = email.send("owner@example.com", "Owner", "Subject", "<p>Hi</p>");
        assertFalse(r.success());
        assertTrue(r.message().contains("Email API key or sender email is not set"), r.message());
    }

    @Test
    void emailServiceWithKeyButNoSenderIsNotConfigured() {
        EmailService email = new EmailService("resend", FAKE_KEY, "  ", "Pettis");
        assertFalse(email.isConfigured());
        SendResult r = email.send("owner@example.com", "Owner", "Subject", "<p>Hi</p>");
        assertFalse(r.success());
        assertFalse(r.message().contains(FAKE_KEY));
    }

    @Test
    void unknownProviderIsNotConfiguredWithClearMessage() {
        EmailService email = new EmailService("mailgun", FAKE_KEY, "vet@example.com", "Pettis");
        assertFalse(email.isConfigured());
        String problem = email.configurationProblem();
        assertNotNull(problem);
        assertTrue(problem.contains("not supported") && problem.contains("brevo, resend or sendgrid"), problem);
    }

    @Test
    void keyAndSenderAreTrimmed() throws IOException {
        try (FakeProvider fake = FakeProvider.start(201, "{\"messageId\":\"<1@relay>\"}")) {
            EmailService email = new EmailService(" Brevo ", "  " + FAKE_KEY + "\t", "  vet@example.com ", " Pettis ");
            assertTrue(email.isConfigured());
            assertEquals("brevo", email.provider());
            assertEquals("vet@example.com", email.senderEmail());
            email.setBaseUrlOverrideForTests(fake.baseUrl());
            assertTrue(email.send("owner@example.com", "Owner", "S", "<p>x</p>").success());
            assertEquals(FAKE_KEY, fake.last.header("api-key"));
        }
    }

    @Test
    void notConfiguredMakesNoHttpCall() throws IOException {
        try (FakeProvider fake = FakeProvider.start(201, "{}")) {
            EmailService email = new EmailService("brevo", "", "vet@example.com", "Pettis");
            email.setBaseUrlOverrideForTests(fake.baseUrl());
            assertFalse(email.send("owner@example.com", "Owner", "S", "<p>x</p>").success());
            assertEquals(0, fake.calls.get());
        }
    }

    // ---------- EmailService against a fake provider ----------

    @Test
    void brevoRequestHasApiKeyHeaderAndCorrectJson() throws IOException {
        try (FakeProvider fake = FakeProvider.start(201, "{\"messageId\":\"<1@relay>\"}")) {
            EmailService email = configured("brevo", fake);
            SendResult r = email.send("owner@example.com", "Owner Name", "Reminder", "<p>Hi</p>");

            assertTrue(r.success(), r.message());
            assertEquals(1, fake.calls.get());
            Captured req = fake.last;
            assertEquals("POST", req.method);
            assertEquals("/v3/smtp/email", req.path);
            assertEquals(FAKE_KEY, req.header("api-key"));
            assertNull(req.header("Authorization"));
            assertTrue(req.header("Content-Type").startsWith("application/json"));

            JsonNode body = JSON.readTree(req.body);
            assertEquals("vet@example.com", body.path("sender").path("email").asText());
            assertEquals("Pettis Clinic", body.path("sender").path("name").asText());
            assertEquals("owner@example.com", body.path("to").path(0).path("email").asText());
            assertEquals("Owner Name", body.path("to").path(0).path("name").asText());
            assertEquals("Reminder", body.path("subject").asText());
            assertEquals("<p>Hi</p>", body.path("htmlContent").asText());
        }
    }

    @Test
    void resendRequestUsesBearerAndFromWithName() throws IOException {
        try (FakeProvider fake = FakeProvider.start(200, "{\"id\":\"abc\"}")) {
            assertTrue(configured("resend", fake).send("owner@example.com", "Owner", "S", "<p>x</p>").success());
            assertEquals("/emails", fake.last.path);
            assertEquals("Bearer " + FAKE_KEY, fake.last.header("Authorization"));
            JsonNode body = JSON.readTree(fake.last.body);
            assertEquals("Pettis Clinic <vet@example.com>", body.path("from").asText());
            assertEquals("owner@example.com", body.path("to").path(0).asText());
            assertEquals("<p>x</p>", body.path("html").asText());
        }
    }

    @Test
    void sendgridRequestUsesBearerAndPersonalizations() throws IOException {
        try (FakeProvider fake = FakeProvider.start(202, "")) {
            assertTrue(configured("sendgrid", fake).send("owner@example.com", "Owner", "S", "<p>x</p>").success());
            assertEquals("/v3/mail/send", fake.last.path);
            assertEquals("Bearer " + FAKE_KEY, fake.last.header("Authorization"));
            JsonNode body = JSON.readTree(fake.last.body);
            assertEquals("owner@example.com",
                    body.path("personalizations").path(0).path("to").path(0).path("email").asText());
            assertEquals("vet@example.com", body.path("from").path("email").asText());
            assertEquals("text/html", body.path("content").path(0).path("type").asText());
        }
    }

    @Test
    void status401IsApiKeyRejectedAndNeverContainsKey() throws IOException {
        // A provider that (unusually) echoes the key back must still not leak it
        String body = "{\"code\":\"unauthorized\",\"message\":\"Key not found: " + FAKE_KEY + "\"}";
        try (FakeProvider fake = FakeProvider.start(401, body)) {
            SendResult r = configured("brevo", fake).send("owner@example.com", "Owner", "S", "<p>x</p>");
            assertFalse(r.success());
            assertTrue(r.message().contains("API key rejected"), r.message());
            assertFalse(r.message().contains(FAKE_KEY), r.message());
        }
    }

    @Test
    void status400SenderErrorSaysSenderNotVerified() throws IOException {
        String body = "{\"code\":\"invalid_parameter\",\"message\":\"Sender is not valid, please check sender email\"}";
        try (FakeProvider fake = FakeProvider.start(400, body)) {
            SendResult r = configured("brevo", fake).send("owner@example.com", "Owner", "S", "<p>x</p>");
            assertFalse(r.success());
            assertTrue(r.message().contains("Sender email is not verified in Brevo"), r.message());
            assertFalse(r.message().contains(FAKE_KEY));
        }
    }

    @Test
    void sendgrid403SenderIdentityIsSenderNotVerifiedNotKeyRejected() throws IOException {
        String body = "{\"errors\":[{\"message\":\"The from address does not match a verified Sender Identity.\","
                + "\"field\":\"from\",\"help\":null}]}";
        try (FakeProvider fake = FakeProvider.start(403, body)) {
            SendResult r = configured("sendgrid", fake).send("owner@example.com", "Owner", "S", "<p>x</p>");
            assertTrue(r.message().contains("Sender email is not verified in SendGrid"), r.message());
        }
    }

    @Test
    void brevoUnrecognisedIpIsExplained() throws IOException {
        String body = "{\"code\":\"unauthorized\",\"message\":\"We have detected you are using an unrecognised "
                + "IP address 203.0.113.7. If you performed this action make sure to add the new IP address.\"}";
        try (FakeProvider fake = FakeProvider.start(401, body)) {
            SendResult r = configured("brevo", fake).send("owner@example.com", "Owner", "S", "<p>x</p>");
            assertEquals("Brevo blocked this IP; add it under Security > Authorised IPs or disable IP blocking.",
                    r.message());
        }
    }

    @Test
    void unreachableProviderSaysCouldNotReach() throws IOException {
        String deadUrl;
        try (FakeProvider fake = FakeProvider.start(201, "{}")) {
            deadUrl = fake.baseUrl();
        } // server stopped: the port now refuses connections
        EmailService email = new EmailService("brevo", FAKE_KEY, "vet@example.com", "Pettis");
        email.setBaseUrlOverrideForTests(deadUrl);
        SendResult r = email.send("owner@example.com", "Owner", "S", "<p>x</p>");
        assertFalse(r.success());
        assertTrue(r.message().startsWith("Could not reach Brevo"), r.message());
    }

    // ---------- reminder marking ----------

    @Test
    void failedReminderIsNotMarkedAsSentAndCarriesReason() throws IOException {
        try (FakeProvider fake = FakeProvider.start(401, "{\"code\":\"unauthorized\",\"message\":\"Key not found\"}")) {
            Fixture f = new Fixture(configured("brevo", fake));
            ReminderResult r = f.reminders.sendReminder(f.vaccination);
            assertFalse(r.sent());
            assertTrue(r.message().contains("API key rejected"), r.message());
            assertNull(f.vaccination.getLastReminderFor());
            assertEquals(0, f.saves.size());
        }
    }

    @Test
    void successfulReminderIsMarkedAsSent() throws IOException {
        try (FakeProvider fake = FakeProvider.start(201, "{\"messageId\":\"<1@relay>\"}")) {
            Fixture f = new Fixture(configured("brevo", fake));
            ReminderResult r = f.reminders.sendReminder(f.vaccination);
            assertTrue(r.sent(), r.message());
            assertEquals(f.vaccination.getNextDueOn(), f.vaccination.getLastReminderFor());
            assertEquals(1, f.saves.size());
        }
    }

    @Test
    void testReminderButtonNeverMarksAsSent() throws IOException {
        try (FakeProvider fake = FakeProvider.start(201, "{\"messageId\":\"<1@relay>\"}")) {
            Fixture f = new Fixture(configured("brevo", fake));
            ReminderResult r = f.reminders.sendTest(f.owner, 1L);
            assertTrue(r.sent(), r.message());
            assertNull(f.vaccination.getLastReminderFor());
            assertEquals(0, f.saves.size());
        }
    }

    @Test
    void testReminderWhenNotConfiguredReturnsConfigMessage() {
        Fixture f = new Fixture(new EmailService("brevo", "", "", "Pettis"));
        ReminderResult r = f.reminders.sendTest(f.owner, 1L);
        assertFalse(r.sent());
        assertTrue(r.message().contains("Email API key or sender email is not set"), r.message());
    }

    // ---------- helpers ----------

    private static EmailService configured(String provider, FakeProvider fake) {
        EmailService email = new EmailService(provider, FAKE_KEY, "vet@example.com", "Pettis Clinic");
        email.setBaseUrlOverrideForTests(fake.baseUrl());
        return email;
    }

    /** One owner, one pet, one vaccination due in 3 days, and a repository that records saves. */
    private static final class Fixture {
        final User owner = new User();
        final Vaccination vaccination = new Vaccination();
        final List<Vaccination> saves = new ArrayList<>();
        final VaccinationReminderService reminders;

        Fixture(EmailService email) {
            owner.setEmail("owner@example.com");
            owner.setFullName("Owner Name");
            Pet pet = new Pet();
            pet.setName("Snow");
            pet.setOwner(owner);
            vaccination.setId(1L);
            vaccination.setPet(pet);
            vaccination.setVaccineName("Rabies");
            vaccination.setVaccinatedOn(LocalDate.now().minusYears(1));
            vaccination.setNextDueOn(LocalDate.now().plusDays(3));
            vaccination.setReminderEnabled(true);

            VaccinationRepository repo = (VaccinationRepository) Proxy.newProxyInstance(
                    VaccinationRepository.class.getClassLoader(), new Class<?>[] {VaccinationRepository.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "findByIdAndOwner" -> Optional.of(vaccination);
                        case "save" -> {
                            saves.add((Vaccination) args[0]);
                            yield args[0];
                        }
                        case "toString" -> "FakeVaccinationRepository";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
            AppProperties props = new AppProperties("http://localhost:3000", "http://localhost:8080",
                    "Asia/Dhaka", null, null, null, null, null);
            reminders = new VaccinationReminderService(repo, new VaccinationService(repo, null, props), email, props);
        }
    }

    private record Captured(String method, String path, com.sun.net.httpserver.Headers headers, String body) {
        String header(String name) {
            return headers.getFirst(name);
        }
    }

    /** Fake email provider on 127.0.0.1 with a random port; answers every request with a fixed status and body. */
    private static final class FakeProvider implements AutoCloseable {
        final HttpServer server;
        final AtomicInteger calls = new AtomicInteger();
        volatile Captured last;

        private FakeProvider(HttpServer server) {
            this.server = server;
        }

        static FakeProvider start(int status, String responseBody) throws IOException {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            FakeProvider fake = new FakeProvider(server);
            server.createContext("/", exchange -> {
                fake.calls.incrementAndGet();
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                fake.last = new Captured(exchange.getRequestMethod(), exchange.getRequestURI().getPath(),
                        exchange.getRequestHeaders(), body);
                byte[] out = responseBody.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, out.length == 0 ? -1 : out.length);
                if (out.length > 0) exchange.getResponseBody().write(out);
                exchange.close();
            });
            server.start();
            return fake;
        }

        String baseUrl() {
            return "http://127.0.0.1:" + server.getAddress().getPort();
        }

        @Override
        public void close() {
            server.stop(0);
        }
    }
}
