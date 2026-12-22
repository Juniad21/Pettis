// Guides, translations, videos and bookmarks.
// Feature: Education Hub.
package com.pettis.education.service;

import com.pettis.auth.model.User;
import com.pettis.common.exception.ApiException;
import com.pettis.education.dto.EducationDtos.*;
import com.pettis.education.external.TranslationService;
import com.pettis.education.external.YoutubeService;
import com.pettis.education.model.EducationBookmark;
import com.pettis.education.model.EducationResource;
import com.pettis.education.model.EducationTranslation;
import com.pettis.education.model.ResourceCategory;
import com.pettis.education.model.TranslationSource;
import com.pettis.education.repository.EducationBookmarkRepository;
import com.pettis.education.repository.EducationResourceRepository;
import com.pettis.education.repository.EducationTranslationRepository;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Education Hub (Stage 4): multilingual pet-care guides, related videos and per-user bookmarks.
 * Translation order for a guide: original language, then a stored translation, then the Google Translation API
 * (stored afterwards so it is paid for only once), then the original with a note. Google failures never
 * reach the caller as errors. The guide catalogue is small (a few dozen rows), so filtering happens in memory.
 */
@Service
public class EducationService {

    private static final Logger log = LoggerFactory.getLogger(EducationService.class);

    public static final String DEFAULT_LANG = "en";
    public static final int MAX_QUERY_LENGTH = 100;
    public static final int MAX_SPECIES_LENGTH = 30;
    public static final String ALL_SPECIES = "All";

    /** Supported languages, in display order. */
    public static final List<LanguageOption> LANGUAGES = List.of(
            new LanguageOption("en", "English", "English"),
            new LanguageOption("bn", "Bangla", "বাংলা"),
            new LanguageOption("hi", "Hindi", "हिन्दी"));

    private static final Set<String> LANG_CODES =
            LANGUAGES.stream().map(LanguageOption::code).collect(Collectors.toUnmodifiableSet());

    /** Stored lengths of the translated fields (match the entity columns). */
    static final int MAX_TITLE = 160;
    static final int MAX_SUMMARY = 400;
    static final int MAX_CONTENT = 20000;

    private final EducationResourceRepository resources;
    private final EducationTranslationRepository translations;
    private final EducationBookmarkRepository bookmarks;
    private final TranslationService translator;
    private final YoutubeService youtube;

    public EducationService(EducationResourceRepository resources, EducationTranslationRepository translations,
                            EducationBookmarkRepository bookmarks, TranslationService translator,
                            YoutubeService youtube) {
        this.resources = resources;
        this.translations = translations;
        this.bookmarks = bookmarks;
        this.translator = translator;
        this.youtube = youtube;
    }

    // ---------- Reference data ----------

    public StatusResponse status() {
        return new StatusResponse(youtube.isConfigured(), translator.isConfigured());
    }

    public List<LanguageOption> languages() {
        return LANGUAGES;
    }

    public List<CategoryOption> categories() {
        return Arrays.stream(ResourceCategory.values()).map(c -> new CategoryOption(c, c.label())).toList();
    }

    // ---------- Guides ----------

    /** Cards matching every given filter, with title and summary in the requested language when available. */
    public List<ResourceSummary> list(User user, String category, String species, String lang, String q) {
        String language = normalizeLang(lang);
        ResourceCategory cat = parseCategory(category);
        String speciesFilter = normalizeSpecies(species);
        String search = normalizeQuery(q);

        Map<Long, EducationTranslation> localized = language.equals(DEFAULT_LANG) ? Map.of()
                : translations.findByLang(language).stream()
                        .collect(Collectors.toMap(EducationTranslation::getResourceId, Function.identity(), (a, b) -> a));
        Set<Long> saved = bookmarkedIds(user);

        return resources.findAllByOrderByIdAsc().stream()
                .filter(r -> cat == null || r.getCategory() == cat)
                .filter(r -> matchesSpecies(r.getSpecies(), speciesFilter))
                .filter(r -> search == null || matchesSearch(r, localized.get(r.getId()), search))
                .map(r -> toSummary(r, localized.get(r.getId()), language, saved.contains(r.getId())))
                .toList();
    }

    /** One guide in the requested language. Never fails because of the Translation API. */
    public ResourceDetail get(User user, Long id, String lang) {
        String language = normalizeLang(lang);
        EducationResource r = findResource(id);
        boolean saved = user != null && bookmarks.findByUserAndResourceId(user, r.getId()).isPresent();
        String original = r.getLanguage() == null ? DEFAULT_LANG : r.getLanguage();

        if (language.equals(original)) {
            return detail(r, r.getTitle(), r.getSummary(), r.getContent(), language, language, "ORIGINAL", true, null, saved);
        }

        Optional<EducationTranslation> stored = translations.findByResourceIdAndLang(r.getId(), language);
        if (stored.isPresent()) {
            return fromTranslation(r, stored.get(), language, saved);
        }

        String note;
        if (translator.isConfigured()) {
            try {
                List<String> out = translator.translate(List.of(r.getTitle(), r.getSummary(), r.getContent()),
                        original, language);
                EducationTranslation t = new EducationTranslation();
                t.setResourceId(r.getId());
                t.setLang(language);
                t.setTitle(fallbackIfBlank(TranslationService.clip(out.get(0), MAX_TITLE), r.getTitle()));
                t.setSummary(fallbackIfBlank(TranslationService.clip(out.get(1), MAX_SUMMARY), r.getSummary()));
                t.setContent(fallbackIfBlank(TranslationService.clip(out.get(2), MAX_CONTENT), r.getContent()));
                t.setSource(TranslationSource.API);
                return fromTranslation(r, storeTranslation(t), language, saved);
            } catch (TranslationService.TranslationException e) {
                log.warn("Guide {} not translated to {}: {}", r.getId(), language, e.getMessage());
                note = "Automatic translation is unavailable right now (" + e.getMessage() + "). Showing "
                        + languageName(original) + ".";
            } catch (RuntimeException e) {
                log.warn("Guide {} not translated to {}: {}", r.getId(), language, e.getClass().getSimpleName());
                note = "Automatic translation is unavailable right now. Showing " + languageName(original) + ".";
            }
        } else {
            note = "This guide is not available in " + languageName(language) + " yet. Showing "
                    + languageName(original) + ".";
        }
        return detail(r, r.getTitle(), r.getSummary(), r.getContent(), language, original, "FALLBACK", false, note, saved);
    }

    // ---------- Videos ----------

    /** Related videos for a guide (resourceId) or a free search (q, max 100 characters). Never fails on YouTube errors. */
    public VideosResponse videos(Long resourceId, String q, String lang) {
        String language = normalizeLang(lang);
        String query;
        if (resourceId != null) {
            query = videoQueryFor(findResource(resourceId));
        } else {
            query = normalizeQuery(q);
            if (query == null) {
                throw ApiException.badRequest("Give a resourceId or a search text (q)");
            }
        }
        YoutubeService.SearchResult result = youtube.search(query, language);
        return new VideosResponse(query, result.configured(), result.available(), result.videos(),
                youtubeSearchUrl(query), result.message());
    }

    // ---------- Bookmarks (always scoped to the given user) ----------

    public List<ResourceSummary> bookmarks(User user, String lang) {
        String language = normalizeLang(lang);
        Map<Long, EducationResource> byId = resources.findAllByOrderByIdAsc().stream()
                .collect(Collectors.toMap(EducationResource::getId, Function.identity()));
        Map<Long, EducationTranslation> localized = language.equals(DEFAULT_LANG) ? Map.of()
                : translations.findByLang(language).stream()
                        .collect(Collectors.toMap(EducationTranslation::getResourceId, Function.identity(), (a, b) -> a));
        return bookmarks.findByUserOrderByCreatedAtDesc(user).stream()
                .map(b -> byId.get(b.getResourceId()))
                .filter(r -> r != null) // a guide removed after it was saved
                .map(r -> toSummary(r, localized.get(r.getId()), language, true))
                .toList();
    }

    /** Idempotent: saving a guide twice keeps one bookmark. Unknown guide: 404. */
    public BookmarkResponse addBookmark(User user, Long resourceId) {
        EducationResource r = findResource(resourceId);
        if (bookmarks.findByUserAndResourceId(user, r.getId()).isEmpty()) {
            EducationBookmark b = new EducationBookmark();
            b.setUser(user);
            b.setResourceId(r.getId());
            try {
                bookmarks.save(b);
            } catch (DataIntegrityViolationException e) {
                // a double click saved it a moment ago: the unique constraint keeps one row, which is what we want
            }
        }
        return new BookmarkResponse(r.getId(), true);
    }

    /** Idempotent: removing a bookmark that is not there is fine. Unknown guide: 404. */
    public BookmarkResponse removeBookmark(User user, Long resourceId) {
        EducationResource r = findResource(resourceId);
        bookmarks.findByUserAndResourceId(user, r.getId()).ifPresent(bookmarks::delete);
        return new BookmarkResponse(r.getId(), false);
    }

    // ---------- Internals ----------

    private EducationResource findResource(Long id) {
        if (id == null) {
            throw ApiException.notFound("Guide not found");
        }
        return resources.findById(id).orElseThrow(() -> ApiException.notFound("Guide not found"));
    }

    /** Stores an API translation; if another request stored one first, returns that one instead. */
    private EducationTranslation storeTranslation(EducationTranslation t) {
        try {
            return translations.save(t);
        } catch (DataIntegrityViolationException e) {
            return translations.findByResourceIdAndLang(t.getResourceId(), t.getLang()).orElse(t);
        } catch (RuntimeException e) {
            // Not stored (database hiccup): still show the translation this time
            log.warn("Could not store translation for guide {}: {}", t.getResourceId(), e.getClass().getSimpleName());
            return t;
        }
    }

    private Set<Long> bookmarkedIds(User user) {
        if (user == null) {
            return Set.of();
        }
        return bookmarks.findByUserOrderByCreatedAtDesc(user).stream()
                .map(EducationBookmark::getResourceId).collect(Collectors.toSet());
    }

    private ResourceSummary toSummary(EducationResource r, EducationTranslation t, String lang, boolean saved) {
        String original = r.getLanguage() == null ? DEFAULT_LANG : r.getLanguage();
        if (t != null) {
            return new ResourceSummary(r.getId(), t.getTitle(), t.getSummary(), r.getCategory(), r.getSpecies(),
                    lang, true, saved);
        }
        return new ResourceSummary(r.getId(), r.getTitle(), r.getSummary(), r.getCategory(), r.getSpecies(),
                original, lang.equals(original), saved);
    }

    private ResourceDetail fromTranslation(EducationResource r, EducationTranslation t, String lang, boolean saved) {
        return detail(r, t.getTitle(), t.getSummary(), t.getContent(), lang, lang, t.getSource().name(), true, null, saved);
    }

    private ResourceDetail detail(EducationResource r, String title, String summary, String content, String requested,
                                  String shown, String source, boolean translated, String note, boolean saved) {
        String original = r.getLanguage() == null ? DEFAULT_LANG : r.getLanguage();
        return new ResourceDetail(r.getId(), title, summary, content, r.getCategory(), r.getSpecies(), original,
                requested, shown, source, translated, note, videoQueryFor(r), saved, r.getCreatedAt());
    }

    // ---------- Pure helpers (unit tested) ----------

    /** Blank means English. Anything other than en, bn, hi is a 400. */
    public static String normalizeLang(String lang) {
        if (lang == null || lang.isBlank()) {
            return DEFAULT_LANG;
        }
        String code = lang.trim().toLowerCase(Locale.ROOT);
        if (!LANG_CODES.contains(code)) {
            throw ApiException.badRequest("Unsupported language '" + clipForMessage(lang.trim())
                    + "'. Use one of: en (English), bn (Bangla), hi (Hindi)");
        }
        return code;
    }

    /** Blank or "ALL" means no category filter. Unknown names are a 400. */
    public static ResourceCategory parseCategory(String category) {
        if (category == null || category.isBlank() || category.trim().equalsIgnoreCase("all")) {
            return null;
        }
        try {
            return ResourceCategory.valueOf(category.trim().toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_'));
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("Unknown category '" + clipForMessage(category.trim()) + "'");
        }
    }

    /** Blank or "All" means no species filter. */
    public static String normalizeSpecies(String species) {
        if (species == null || species.isBlank() || species.trim().equalsIgnoreCase(ALL_SPECIES)) {
            return null;
        }
        String s = species.trim();
        if (s.length() > MAX_SPECIES_LENGTH) {
            throw ApiException.badRequest("Species must be at most " + MAX_SPECIES_LENGTH + " characters");
        }
        return s;
    }

    /** Trimmed search text, or null when blank. Longer than 100 characters is a 400. */
    public static String normalizeQuery(String q) {
        if (q == null || q.isBlank()) {
            return null;
        }
        String s = q.trim().replaceAll("\\s+", " ");
        if (s.length() > MAX_QUERY_LENGTH) {
            throw ApiException.badRequest("Search text must be at most " + MAX_QUERY_LENGTH + " characters");
        }
        return s;
    }

    /** Guides for "All" species match every species filter. */
    public static boolean matchesSpecies(String resourceSpecies, String filter) {
        return filter == null || ALL_SPECIES.equalsIgnoreCase(resourceSpecies) || filter.equalsIgnoreCase(resourceSpecies);
    }

    /**
     * Case-insensitive match on the title and summary in the requested language (when a translation exists)
     * and on the original ones, so English words still find a guide while browsing in Bangla.
     */
    public static boolean matchesSearch(EducationResource r, EducationTranslation t, String search) {
        String needle = search.toLowerCase(Locale.ROOT);
        if (t != null && (contains(t.getTitle(), needle) || contains(t.getSummary(), needle))) {
            return true;
        }
        return contains(r.getTitle(), needle) || contains(r.getSummary(), needle);
    }

    /** The guide's videoQuery, or its title plus species. At most 100 characters. */
    public static String videoQueryFor(EducationResource r) {
        String q = r.getVideoQuery();
        if (q == null || q.isBlank()) {
            q = r.getTitle() + (ALL_SPECIES.equalsIgnoreCase(r.getSpecies()) ? " pet care" : " " + r.getSpecies());
        }
        q = q.trim();
        return q.length() > MAX_QUERY_LENGTH ? q.substring(0, MAX_QUERY_LENGTH) : q;
    }

    public static String youtubeSearchUrl(String query) {
        return "https://www.youtube.com/results?search_query=" + URLEncoder.encode(query, StandardCharsets.UTF_8);
    }

    public static String languageName(String code) {
        return LANGUAGES.stream().filter(l -> l.code().equals(code)).map(LanguageOption::name).findFirst()
                .orElse(code);
    }

    private static boolean contains(String text, String needle) {
        return text != null && text.toLowerCase(Locale.ROOT).contains(needle);
    }

    private static String fallbackIfBlank(String s, String fallback) {
        return s == null || s.isBlank() ? fallback : s;
    }

    private static String clipForMessage(String s) {
        return s.length() > 20 ? s.substring(0, 20) + "..." : s;
    }
}
