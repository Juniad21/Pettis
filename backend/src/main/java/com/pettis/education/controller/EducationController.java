// Pet care guides, videos, translations and bookmarks.
// Feature: Education Hub.
package com.pettis.education.controller;

import com.pettis.auth.model.User;
import com.pettis.common.exception.GlobalExceptionHandler.ApiError;
import com.pettis.education.dto.EducationDtos.*;
import com.pettis.education.service.EducationService;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Education Hub (Stage 4). Login required on every endpoint; bookmarks belong to the logged-in user. */
@RestController
@RequestMapping("/api/education")
public class EducationController {

    private final EducationService education;

    public EducationController(EducationService education) {
        this.education = education;
    }

    /** Which optional Google APIs are configured. Never includes a key. */
    @GetMapping("/status")
    public StatusResponse status() {
        return education.status();
    }

    @GetMapping("/languages")
    public List<LanguageOption> languages() {
        return education.languages();
    }

    @GetMapping("/categories")
    public List<CategoryOption> categories() {
        return education.categories();
    }

    @GetMapping("/resources")
    public List<ResourceSummary> resources(@AuthenticationPrincipal User user,
                                           @RequestParam(required = false) String category,
                                           @RequestParam(required = false) String species,
                                           @RequestParam(required = false) String lang,
                                           @RequestParam(required = false) String q) {
        return education.list(user, category, species, lang, q);
    }

    @GetMapping("/resources/{id}")
    public ResourceDetail resource(@AuthenticationPrincipal User user, @PathVariable Long id,
                                   @RequestParam(required = false) String lang) {
        return education.get(user, id, lang);
    }

    /** Related YouTube videos. Always 200 for a valid request: videos is empty when YouTube is unavailable. */
    @GetMapping("/videos")
    public VideosResponse videos(@RequestParam(required = false) Long resourceId,
                                 @RequestParam(required = false) String q,
                                 @RequestParam(required = false) String lang) {
        return education.videos(resourceId, q, lang);
    }

    @GetMapping("/bookmarks")
    public List<ResourceSummary> bookmarks(@AuthenticationPrincipal User user,
                                           @RequestParam(required = false) String lang) {
        return education.bookmarks(user, lang);
    }

    @PostMapping("/bookmarks/{resourceId}")
    public BookmarkResponse addBookmark(@AuthenticationPrincipal User user, @PathVariable Long resourceId) {
        return education.addBookmark(user, resourceId);
    }

    @DeleteMapping("/bookmarks/{resourceId}")
    public BookmarkResponse removeBookmark(@AuthenticationPrincipal User user, @PathVariable Long resourceId) {
        return education.removeBookmark(user, resourceId);
    }

    /** /resources/abc or ?resourceId=abc: a clear 400 instead of the generic server error. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> badId(MethodArgumentTypeMismatchException ex) {
        return ResponseEntity.badRequest().body(new ApiError("'" + ex.getName() + "' must be a number", Map.of()));
    }
}
