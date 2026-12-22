// Shapes for guides, videos and bookmarks.
// Feature: Education Hub.
package com.pettis.education.dto;

import com.pettis.education.model.ResourceCategory;
import java.time.Instant;
import java.util.List;

/**
 * Education Hub (Stage 4) responses. The hub has no request bodies: query parameters (lang, category,
 * species, q) are checked in EducationService and rejected with 400 and a clear message.
 */
public final class EducationDtos {
    private EducationDtos() {}

    /** Never includes an API key. */
    public record StatusResponse(boolean youtubeConfigured, boolean translateConfigured) {}

    /** code: en, bn or hi. nativeName is how the language writes its own name. */
    public record LanguageOption(String code, String name, String nativeName) {}

    public record CategoryOption(ResourceCategory value, String label) {}

    /**
     * A guide card. lang is the language title and summary are actually shown in;
     * translated is false when the requested language was not available and English is shown.
     */
    public record ResourceSummary(
            Long id, String title, String summary, ResourceCategory category, String species,
            String lang, boolean translated, boolean bookmarked) {}

    /**
     * A full guide. source is ORIGINAL, MANUAL, API (translated by Google) or FALLBACK (the requested
     * language is not available and the original is shown; note says why).
     */
    public record ResourceDetail(
            Long id, String title, String summary, String content, ResourceCategory category, String species,
            String originalLanguage, String requestedLang, String lang, String source, boolean translated,
            String note, String videoQuery, boolean bookmarked, Instant createdAt) {}

    public record VideoItem(String videoId, String title, String channelTitle, String thumbnailUrl, String watchUrl) {}

    /**
     * configured: a YouTube key is set. available: the search succeeded (it may still have no videos).
     * searchUrl always works: it opens the same search on youtube.com. message is short and never has the key.
     */
    public record VideosResponse(
            String query, boolean configured, boolean available, List<VideoItem> videos, String searchUrl,
            String message) {}

    public record BookmarkResponse(Long resourceId, boolean bookmarked) {}
}
