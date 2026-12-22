package com.pettis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pettis.auth.model.User;
import com.pettis.common.exception.ApiException;
import com.pettis.education.dto.EducationDtos.ResourceDetail;
import com.pettis.education.dto.EducationDtos.ResourceSummary;
import com.pettis.education.dto.EducationDtos.VideoItem;
import com.pettis.education.dto.EducationDtos.VideosResponse;
import com.pettis.education.external.TranslateProperties;
import com.pettis.education.external.TranslationService;
import com.pettis.education.external.TranslationService.TranslationException;
import com.pettis.education.external.YoutubeProperties;
import com.pettis.education.external.YoutubeService;
import com.pettis.education.model.EducationBookmark;
import com.pettis.education.model.EducationResource;
import com.pettis.education.model.EducationTranslation;
import com.pettis.education.model.ResourceCategory;
import com.pettis.education.model.TranslationSource;
import com.pettis.education.repository.EducationBookmarkRepository;
import com.pettis.education.repository.EducationResourceRepository;
import com.pettis.education.repository.EducationTranslationRepository;
import com.pettis.education.service.EducationSeedData;
import com.pettis.education.service.EducationService;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

/**
 * Stage 4 (Education Hub) unit tests - plain JUnit, no Spring context, no database. Repositories are in-memory
 * fakes; YouTube and Translation tests talk only to a fake server on a random local port. Nothing reaches Google.
 */
class EducationUnitTests {

    /** Obviously fake key; tests check it never shows up in a URL or a message. */
    private static final String FAKE_KEY = "AIza-FAKE-education-key-0000";
    private static final ObjectMapper JSON = new ObjectMapper();

    // ---------- YouTube response parsing ----------

    @Test
    void parseVideosReadsANormalResponse() throws Exception {
        JsonNode json = JSON.readTree("""
                {"kind":"youtube#searchListResponse","items":[
                  {"id":{"kind":"youtube#video","videoId":"abcDEF12345"},
                   "snippet":{"title":"Brushing your dog&#39;s teeth &amp; gums","channelTitle":"Vet Tips",
                     "thumbnails":{"default":{"url":"https://i.ytimg.com/vi/abcDEF12345/default.jpg"},
                                   "medium":{"url":"https://i.ytimg.com/vi/abcDEF12345/mqdefault.jpg"}}}},
                  {"id":{"kind":"youtube#channel","channelId":"UC123"},"snippet":{"title":"A channel"}},
                  {"id":{"videoId":"bad id<script>"},"snippet":{"title":"Broken"}},
                  {"id":{"videoId":"XYZ_-987654"},"snippet":{"title":"Cat care","channelTitle":"Pets",
                     "thumbnails":{"high":{"url":"http://insecure.example/x.jpg"}}}}
                ]}""");
        List<VideoItem> videos = YoutubeService.parseVideos(json);

        assertEquals(2, videos.size()); // channel item and invalid id are skipped
        VideoItem first = videos.get(0);
        assertEquals("abcDEF12345", first.videoId());
        assertEquals("Brushing your dog's teeth & gums", first.title());
        assertEquals("Vet Tips", first.channelTitle());
        assertEquals("https://i.ytimg.com/vi/abcDEF12345/mqdefault.jpg", first.thumbnailUrl());
        assertEquals("https://www.youtube.com/watch?v=abcDEF12345", first.watchUrl());
        // a non-https thumbnail is replaced by YouTube's own https thumbnail
        assertEquals("https://i.ytimg.com/vi/XYZ_-987654/mqdefault.jpg", videos.get(1).thumbnailUrl());
    }

    @Test
    void parseVideosIsEmptyForEmptyOrMalformedResponses() throws Exception {
        assertTrue(YoutubeService.parseVideos(null).isEmpty());
        assertTrue(YoutubeService.parseVideos(JSON.readTree("{}")).isEmpty());
        assertTrue(YoutubeService.parseVideos(JSON.readTree("{\"items\":[]}")).isEmpty());
        assertTrue(YoutubeService.parseVideos(JSON.readTree("{\"items\":\"x\"}")).isEmpty());
        assertTrue(YoutubeService.parseVideos(JSON.readTree("[1,2]")).isEmpty());
    }

    // ---------- Translation response parsing ----------

    @Test
    void parseTranslationsReadsEveryTranslatedTextInOrder() throws Exception {
        JsonNode json = JSON.readTree("""
                {"data":{"translations":[
                  {"translatedText":"अपने कुत्ते को खिलाना","detectedSourceLanguage":"en"},
                  {"translatedText":"सारांश"},
                  {"translatedText":"सामग्री"}]}}""");
        assertEquals(List.of("अपने कुत्ते को खिलाना", "सारांश", "सामग्री"), TranslationService.parseTranslations(json, 3));
    }

    @Test
    void parseTranslationsRejectsMalformedOrShortResponses() throws Exception {
        assertThrows(TranslationException.class, () -> TranslationService.parseTranslations(null, 1));
        assertThrows(TranslationException.class, () -> TranslationService.parseTranslations(JSON.readTree("{}"), 1));
        assertThrows(TranslationException.class, () -> TranslationService.parseTranslations(
                JSON.readTree("{\"data\":{\"translations\":[{\"translatedText\":\"a\"}]}}"), 3));
        assertThrows(TranslationException.class, () -> TranslationService.parseTranslations(
                JSON.readTree("{\"data\":{\"translations\":[{\"other\":1}]}}"), 1));
        assertEquals("abc", TranslationService.clip("abcdef", 3));
    }

    // ---------- YouTube HTTP + cache (fake server) ----------

    @Test
    void youtubeCachesResultsForOneHourAndKeepsTheKeyOutOfTheUrl() throws IOException {
        AtomicInteger hits = new AtomicInteger();
        AtomicReference<String> seenKey = new AtomicReference<>();
        AtomicReference<String> seenQuery = new AtomicReference<>();
        HttpServer server = fakeServer("/youtube/v3/search", 200, """
                {"items":[{"id":{"videoId":"abcDEF12345"},"snippet":{"title":"Puppy training","channelTitle":"Ch"}}]}""",
                hits, seenKey, seenQuery, new AtomicReference<>());
        try {
            AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-01-01T10:00:00Z"));
            YoutubeService yt = new YoutubeService(youtubeProps(server), now::get);

            YoutubeService.SearchResult first = yt.search("puppy training", "bn");
            assertTrue(first.available());
            assertEquals(1, first.videos().size());
            assertEquals(1, hits.get());
            assertEquals(FAKE_KEY, seenKey.get()); // key sent in the header...
            assertFalse(seenQuery.get().contains(FAKE_KEY)); // ...and never in the URL
            assertTrue(seenQuery.get().contains("safeSearch=strict"));
            assertTrue(seenQuery.get().contains("relevanceLanguage=bn"));
            assertTrue(seenQuery.get().contains("maxResults=6"));

            now.set(now.get().plus(Duration.ofMinutes(59)));
            YoutubeService.SearchResult cached = yt.search("  Puppy Training ", "bn");
            assertEquals(first.videos(), cached.videos());
            assertEquals(1, hits.get()); // served from the cache

            yt.search("puppy training", "en"); // another language is another cache entry
            assertEquals(2, hits.get());

            now.set(now.get().plus(Duration.ofMinutes(2))); // past the hour
            yt.search("puppy training", "bn");
            assertEquals(3, hits.get());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void youtubeNeverThrowsWithoutAKeyOrOnQuotaErrors() throws IOException {
        YoutubeService noKey = new YoutubeService(new YoutubeProperties());
        YoutubeService.SearchResult none = noKey.search("cat grooming", "en");
        assertFalse(none.configured());
        assertFalse(none.available());
        assertTrue(none.videos().isEmpty());

        HttpServer server = fakeServer("/youtube/v3/search", 403,
                "{\"error\":{\"message\":\"quotaExceeded for key " + FAKE_KEY + "\"}}",
                new AtomicInteger(), new AtomicReference<>(), new AtomicReference<>(), new AtomicReference<>());
        try {
            YoutubeService.SearchResult failed = new YoutubeService(youtubeProps(server)).search("cat grooming", "en");
            assertTrue(failed.configured());
            assertFalse(failed.available());
            assertTrue(failed.videos().isEmpty());
            assertFalse(failed.message().contains(FAKE_KEY));
        } finally {
            server.stop(0);
        }

        YoutubeProperties unreachable = new YoutubeProperties();
        unreachable.setApiKey(FAKE_KEY);
        unreachable.setBaseUrl("http://127.0.0.1:1"); // nothing listens on port 1
        YoutubeService.SearchResult offline = new YoutubeService(unreachable).search("dog", "en");
        assertFalse(offline.available());
        assertTrue(offline.videos().isEmpty());
    }

    // ---------- Translation HTTP (fake server) ----------

    @Test
    void translationSendsKeyInHeaderAndFailsWithASafeMessage() throws IOException {
        AtomicReference<String> seenKey = new AtomicReference<>();
        AtomicReference<String> seenQuery = new AtomicReference<>();
        AtomicReference<String> seenBody = new AtomicReference<>();
        HttpServer ok = fakeServer("/translate", 200,
                "{\"data\":{\"translations\":[{\"translatedText\":\"नमस्ते\"},{\"translatedText\":\"बिल्ली\"}]}}",
                new AtomicInteger(), seenKey, seenQuery, seenBody);
        try {
            TranslationService t = new TranslationService(translateProps("http://127.0.0.1:" + ok.getAddress().getPort() + "/translate"));
            assertEquals(List.of("नमस्ते", "बिल्ली"), t.translate(List.of("Hello", "Cat"), "en", "hi"));
            assertEquals(FAKE_KEY, seenKey.get());
            assertNull(seenQuery.get());
            JsonNode body = JSON.readTree(seenBody.get());
            assertEquals("hi", body.path("target").asText());
            assertEquals("text", body.path("format").asText());
            assertEquals(2, body.path("q").size());
        } finally {
            ok.stop(0);
        }

        HttpServer broken = fakeServer("/translate", 403, "{\"error\":{\"message\":\"bad key " + FAKE_KEY + "\"}}",
                new AtomicInteger(), new AtomicReference<>(), new AtomicReference<>(), new AtomicReference<>());
        try {
            TranslationService t = new TranslationService(translateProps("http://127.0.0.1:" + broken.getAddress().getPort() + "/translate"));
            TranslationException e = assertThrows(TranslationException.class, () -> t.translate(List.of("Hi"), "en", "hi"));
            assertFalse(e.getMessage().contains(FAKE_KEY));
        } finally {
            broken.stop(0);
        }
    }

    // ---------- EducationService: list filtering ----------

    @Test
    void listFiltersByCategory() {
        Fixture f = new Fixture();
        List<ResourceSummary> feeding = f.service.list(f.alice, "FEEDING", null, "en", null);
        assertEquals(List.of("Feeding your dog"), feeding.stream().map(ResourceSummary::title).toList());
        assertEquals(4, f.service.list(f.alice, null, null, null, null).size());
        assertEquals(4, f.service.list(f.alice, "all", null, "en", null).size());
        assertStatus(HttpStatus.BAD_REQUEST, () -> f.service.list(f.alice, "COOKING", null, "en", null));
    }

    @Test
    void listFiltersBySpeciesAndAllAlwaysMatches() {
        Fixture f = new Fixture();
        List<String> cat = f.service.list(f.alice, null, "cat", "en", null).stream().map(ResourceSummary::title).toList();
        assertEquals(List.of("Grooming your cat", "Heatstroke first aid"), cat); // "All" guide included
        List<String> rabbit = f.service.list(f.alice, null, "Rabbit", "en", null).stream().map(ResourceSummary::title).toList();
        assertEquals(List.of("Heatstroke first aid"), rabbit);
        assertEquals(4, f.service.list(f.alice, null, "All", "en", null).size());
    }

    @Test
    void listSearchesTitleAndSummaryCaseInsensitivelyInTheRequestedLanguage() {
        Fixture f = new Fixture();
        assertEquals(List.of("Heatstroke first aid"),
                f.service.list(f.alice, null, null, "en", "HEATSTROKE").stream().map(ResourceSummary::title).toList());
        assertEquals(List.of("Grooming your cat"), // matches the summary
                f.service.list(f.alice, null, null, "en", "brush").stream().map(ResourceSummary::title).toList());
        // Bangla: the localized title is returned and Bangla words find it
        List<ResourceSummary> bn = f.service.list(f.alice, null, null, "bn", "কুকুরকে");
        assertEquals(1, bn.size());
        assertEquals("কুকুরকে খাওয়ানো", bn.get(0).title());
        assertEquals("bn", bn.get(0).lang());
        assertTrue(bn.get(0).translated());
        // a guide without a Bangla translation stays in English, marked not translated
        ResourceSummary english = f.service.list(f.alice, "GROOMING", null, "bn", null).get(0);
        assertEquals("Grooming your cat", english.title());
        assertFalse(english.translated());
        assertTrue(f.service.list(f.alice, null, null, "en", "nothing-matches-this").isEmpty());
        assertStatus(HttpStatus.BAD_REQUEST, () -> f.service.list(f.alice, null, null, "en", "x".repeat(101)));
    }

    // ---------- EducationService: get() and translations ----------

    @Test
    void getReturnsTheOriginalAndAStoredTranslation() {
        Fixture f = new Fixture();
        ResourceDetail en = f.service.get(f.alice, f.dogFeeding.getId(), "en");
        assertEquals("ORIGINAL", en.source());
        assertEquals("Feeding your dog", en.title());

        ResourceDetail bn = f.service.get(f.alice, f.dogFeeding.getId(), "bn");
        assertEquals("MANUAL", bn.source());
        assertEquals("কুকুরকে খাওয়ানো", bn.title());
        assertEquals("bn", bn.lang());
        assertTrue(bn.translated());
        assertNull(bn.note());
    }

    @Test
    void getFallsBackToEnglishWithoutATranslateKey() {
        Fixture f = new Fixture();
        ResourceDetail hi = f.service.get(f.alice, f.dogFeeding.getId(), "hi");
        assertEquals("FALLBACK", hi.source());
        assertFalse(hi.translated());
        assertEquals("en", hi.lang());
        assertEquals("hi", hi.requestedLang());
        assertEquals("Feeding your dog", hi.title());
        assertNotNull(hi.note());
        assertTrue(hi.note().contains("Hindi"));
        assertEquals(0, f.translateCalls.get());
    }

    @Test
    void getNeverThrowsWhenTheTranslationApiFails() {
        Fixture f = new Fixture(FAKE_KEY, true);
        ResourceDetail hi = f.service.get(f.alice, f.dogFeeding.getId(), "hi");
        assertEquals("FALLBACK", hi.source());
        assertFalse(hi.translated());
        assertEquals("Feeding your dog", hi.title());
        assertTrue(hi.note().contains("unavailable"));
        assertFalse(hi.note().contains(FAKE_KEY));
        assertTrue(f.translations.stream().noneMatch(t -> t.getLang().equals("hi"))); // nothing stored on failure
    }

    @Test
    void apiTranslationIsStoredAndOnlyPaidForOnce() {
        Fixture f = new Fixture(FAKE_KEY, false);
        ResourceDetail first = f.service.get(f.alice, f.dogFeeding.getId(), "hi");
        assertEquals("API", first.source());
        assertEquals("[hi] Feeding your dog", first.title());
        assertEquals(1, f.translateCalls.get());
        assertTrue(f.translations.stream().anyMatch(t -> t.getLang().equals("hi") && t.getSource() == TranslationSource.API));

        ResourceDetail again = f.service.get(f.alice, f.dogFeeding.getId(), "hi");
        assertEquals("API", again.source());
        assertEquals(1, f.translateCalls.get()); // served from education_translations
    }

    @Test
    void getUnknownGuideIs404() {
        Fixture f = new Fixture();
        assertStatus(HttpStatus.NOT_FOUND, () -> f.service.get(f.alice, 999L, "en"));
    }

    // ---------- Bookmarks ----------

    @Test
    void bookmarkAddIsIdempotentAndScopedToTheUser() {
        Fixture f = new Fixture();
        Long id = f.catGrooming.getId();
        assertTrue(f.service.addBookmark(f.alice, id).bookmarked());
        assertTrue(f.service.addBookmark(f.alice, id).bookmarked()); // second click: still one row
        assertEquals(1, f.bookmarks.size());

        assertEquals(List.of(id), f.service.bookmarks(f.alice, "en").stream().map(ResourceSummary::id).toList());
        assertTrue(f.service.bookmarks(f.bob, "en").isEmpty()); // Bob does not see Alice's bookmarks
        assertTrue(f.service.get(f.alice, id, "en").bookmarked());
        assertFalse(f.service.get(f.bob, id, "en").bookmarked());

        assertFalse(f.service.removeBookmark(f.bob, id).bookmarked()); // Bob cannot remove Alice's
        assertEquals(1, f.bookmarks.size());

        assertFalse(f.service.removeBookmark(f.alice, id).bookmarked());
        assertFalse(f.service.removeBookmark(f.alice, id).bookmarked()); // idempotent
        assertTrue(f.bookmarks.isEmpty());
    }

    @Test
    void bookmarksOfUnknownGuidesAre404() {
        Fixture f = new Fixture();
        assertStatus(HttpStatus.NOT_FOUND, () -> f.service.addBookmark(f.alice, 999L));
        assertStatus(HttpStatus.NOT_FOUND, () -> f.service.removeBookmark(f.alice, 999L));
        assertTrue(f.bookmarks.isEmpty());
    }

    // ---------- Validation ----------

    @Test
    void invalidLanguageIsRejected() {
        Fixture f = new Fixture();
        assertEquals("en", EducationService.normalizeLang(null));
        assertEquals("bn", EducationService.normalizeLang(" BN "));
        ApiException e = assertThrows(ApiException.class, () -> EducationService.normalizeLang("fr"));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        assertTrue(e.getMessage().contains("en"));
        assertStatus(HttpStatus.BAD_REQUEST, () -> f.service.list(f.alice, null, null, "xx", null));
        assertStatus(HttpStatus.BAD_REQUEST, () -> f.service.get(f.alice, f.dogFeeding.getId(), "de"));
        assertStatus(HttpStatus.BAD_REQUEST, () -> f.service.bookmarks(f.alice, "../en"));
        assertStatus(HttpStatus.BAD_REQUEST, () -> f.service.videos(null, "dogs", "zz"));
    }

    @Test
    void videosUseTheGuideQueryAndAlwaysOfferAYoutubeSearchLink() {
        Fixture f = new Fixture();
        VideosResponse v = f.service.videos(f.dogFeeding.getId(), null, "bn");
        assertEquals("how much to feed a dog", v.query());
        assertFalse(v.configured());
        assertTrue(v.videos().isEmpty());
        assertEquals("https://www.youtube.com/results?search_query=how+much+to+feed+a+dog", v.searchUrl());

        assertEquals("Grooming your cat Cat", f.service.videos(f.catGrooming.getId(), null, "en").query());
        assertStatus(HttpStatus.BAD_REQUEST, () -> f.service.videos(null, null, "en"));
        assertStatus(HttpStatus.BAD_REQUEST, () -> f.service.videos(null, "q".repeat(101), "en"));
        assertStatus(HttpStatus.NOT_FOUND, () -> f.service.videos(999L, null, "en"));
    }

    // ---------- Seed content ----------

    @Test
    void seedContentFitsTheColumnsAndFollowsTheSafetyRules() {
        Pattern dose = Pattern.compile("\\d+\\s*(mg|ml|mcg|tablet|tablets|capsule)s?\\b", Pattern.CASE_INSENSITIVE);
        assertTrue(EducationSeedData.GUIDES.size() >= 12);
        for (EducationSeedData.Guide g : EducationSeedData.GUIDES) {
            assertTrue(g.title().length() <= 160 && g.bnTitle().length() <= 160, g.title());
            assertTrue(g.summary().length() <= 400 && g.bnSummary().length() <= 400, g.title());
            assertTrue(g.species().length() <= 30, g.title());
            assertTrue(g.videoQuery() == null || g.videoQuery().length() <= 100, g.title());
            assertFalse(g.bnTitle().isBlank() || g.bnSummary().isBlank() || g.bnContent().isBlank(), g.title());
            assertFalse(dose.matcher(g.content()).find(), "medicine dose in " + g.title());
            if (g.category() == ResourceCategory.FIRST_AID) {
                String text = g.content().toLowerCase();
                assertTrue(text.contains("contact your vet") && text.contains("immediately"), g.title());
                assertTrue(g.bnContent().contains("পশুচিকিৎসক"), g.title());
            }
        }
        for (ResourceCategory c : List.of(ResourceCategory.FEEDING, ResourceCategory.GROOMING,
                ResourceCategory.FIRST_AID, ResourceCategory.SAFETY)) {
            assertTrue(EducationSeedData.GUIDES.stream().filter(g -> g.category() == c).count() >= 2, c.name());
        }
        assertTrue(EducationSeedData.GUIDES.stream().filter(g -> g.species().equals("Dog")).count() >= 2);
        assertTrue(EducationSeedData.GUIDES.stream().filter(g -> g.species().equals("Cat")).count() >= 2);
    }

    // ---------- Helpers ----------

    private static void assertStatus(HttpStatus expected, Runnable call) {
        ApiException e = assertThrows(ApiException.class, call::run);
        assertEquals(expected, e.getStatus());
    }

    private static YoutubeProperties youtubeProps(HttpServer server) {
        YoutubeProperties p = new YoutubeProperties();
        p.setApiKey(FAKE_KEY);
        p.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/youtube/v3");
        return p;
    }

    private static TranslateProperties translateProps(String url) {
        TranslateProperties p = new TranslateProperties();
        p.setApiKey(FAKE_KEY);
        p.setBaseUrl(url);
        return p;
    }

    private static HttpServer fakeServer(String path, int status, String responseBody, AtomicInteger hits,
                                         AtomicReference<String> seenKey, AtomicReference<String> seenQuery,
                                         AtomicReference<String> seenBody) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext(path, exchange -> {
            hits.incrementAndGet();
            seenKey.set(exchange.getRequestHeaders().getFirst("X-Goog-Api-Key"));
            seenQuery.set(exchange.getRequestURI().getRawQuery());
            seenBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] out = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
            exchange.sendResponseHeaders(status, out.length);
            exchange.getResponseBody().write(out);
            exchange.close();
        });
        server.start();
        return server;
    }

    @SuppressWarnings("unchecked")
    private static <T> T fake(Class<T> type, java.util.function.BiFunction<String, Object[], Object> handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) ->
                switch (method.getName()) {
                    case "toString" -> "Fake" + type.getSimpleName();
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> handler.apply(method.getName(), args);
                });
    }

    /** In-memory repositories with four guides, a Bangla translation of one, and two users. */
    private static class Fixture {
        final List<EducationResource> resources = new ArrayList<>();
        final List<EducationTranslation> translations = new ArrayList<>();
        final List<EducationBookmark> bookmarks = new ArrayList<>();
        final AtomicInteger translateCalls = new AtomicInteger();
        final User alice = user(1L, "alice@example.com");
        final User bob = user(2L, "bob@example.com");
        final EducationResource dogFeeding;
        final EducationResource catGrooming;
        final EducationService service;

        Fixture() {
            this("", false);
        }

        /** translateKey blank: no key. failTranslations: the fake Translation API always fails. */
        Fixture(String translateKey, boolean failTranslations) {
            dogFeeding = resource(1L, "Feeding your dog", "How often to feed an adult dog.", ResourceCategory.FEEDING,
                    "Dog", "how much to feed a dog");
            catGrooming = resource(2L, "Grooming your cat", "Brush, nails and teeth.", ResourceCategory.GROOMING,
                    "Cat", null);
            resource(3L, "Heatstroke first aid", "Cool your pet and call the vet.", ResourceCategory.FIRST_AID, "All", null);
            resource(4L, "Puppy training", "Toilet training basics.", ResourceCategory.TRAINING, "Dog", null);

            EducationTranslation bn = new EducationTranslation();
            bn.setId(1L);
            bn.setResourceId(1L);
            bn.setLang("bn");
            bn.setTitle("কুকুরকে খাওয়ানো");
            bn.setSummary("প্রাপ্তবয়স্ক কুকুরকে কতবার খাওয়াবেন।");
            bn.setContent("বাংলা লেখা");
            bn.setSource(TranslationSource.MANUAL);
            translations.add(bn);

            EducationResourceRepository resourceRepo = fake(EducationResourceRepository.class, (name, args) ->
                    switch (name) {
                        case "findAllByOrderByIdAsc" -> List.copyOf(resources);
                        case "findById" -> resources.stream().filter(r -> r.getId().equals(args[0])).findFirst();
                        case "count" -> (long) resources.size();
                        default -> throw new UnsupportedOperationException(name);
                    });
            EducationTranslationRepository translationRepo = fake(EducationTranslationRepository.class, (name, args) ->
                    switch (name) {
                        case "findByLang" -> translations.stream().filter(t -> t.getLang().equals(args[0])).toList();
                        case "findByResourceIdAndLang" -> translations.stream()
                                .filter(t -> t.getResourceId().equals(args[0]) && t.getLang().equals(args[1])).findFirst();
                        case "save" -> {
                            EducationTranslation t = (EducationTranslation) args[0];
                            if (translations.stream().anyMatch(x -> x.getResourceId().equals(t.getResourceId())
                                    && x.getLang().equals(t.getLang()))) {
                                throw new DataIntegrityViolationException("uk_education_translation_resource_lang");
                            }
                            t.setId((long) translations.size() + 1);
                            translations.add(t);
                            yield t;
                        }
                        default -> throw new UnsupportedOperationException(name);
                    });
            EducationBookmarkRepository bookmarkRepo = fake(EducationBookmarkRepository.class, (name, args) ->
                    switch (name) {
                        case "findByUserAndResourceId" -> bookmarks.stream()
                                .filter(b -> sameUser(b.getUser(), (User) args[0]) && b.getResourceId().equals(args[1]))
                                .findFirst();
                        case "findByUserOrderByCreatedAtDesc" -> bookmarks.stream()
                                .filter(b -> sameUser(b.getUser(), (User) args[0])).toList();
                        case "save" -> {
                            EducationBookmark b = (EducationBookmark) args[0];
                            if (bookmarks.stream().anyMatch(x -> sameUser(x.getUser(), b.getUser())
                                    && x.getResourceId().equals(b.getResourceId()))) {
                                throw new DataIntegrityViolationException("uk_education_bookmark_user_resource");
                            }
                            b.setId((long) bookmarks.size() + 1);
                            b.setCreatedAt(Instant.now());
                            bookmarks.add(b);
                            yield b;
                        }
                        case "delete" -> {
                            bookmarks.remove(args[0]);
                            yield null;
                        }
                        default -> throw new UnsupportedOperationException(name);
                    });

            TranslateProperties tp = new TranslateProperties();
            tp.setApiKey(translateKey);
            TranslationService translator = new TranslationService(tp) {
                @Override
                public List<String> translate(List<String> texts, String source, String target) {
                    translateCalls.incrementAndGet();
                    if (failTranslations) {
                        throw new TranslationException("Translation quota exceeded");
                    }
                    return texts.stream().map(s -> "[" + target + "] " + s).toList();
                }
            };
            service = new EducationService(resourceRepo, translationRepo, bookmarkRepo, translator,
                    new YoutubeService(new YoutubeProperties()));
        }

        private EducationResource resource(Long id, String title, String summary, ResourceCategory category,
                                           String species, String videoQuery) {
            EducationResource r = new EducationResource();
            r.setId(id);
            r.setTitle(title);
            r.setSummary(summary);
            r.setContent(title + " content");
            r.setCategory(category);
            r.setSpecies(species);
            r.setLanguage("en");
            r.setVideoQuery(videoQuery);
            r.setCreatedAt(Instant.parse("2026-01-01T00:00:00Z"));
            resources.add(r);
            return r;
        }

        private static User user(Long id, String email) {
            User u = new User();
            u.setId(id);
            u.setEmail(email);
            u.setFullName(email);
            return u;
        }

        private static boolean sameUser(User a, User b) {
            return a != null && b != null && Objects.equals(a.getId(), b.getId());
        }
    }
}
