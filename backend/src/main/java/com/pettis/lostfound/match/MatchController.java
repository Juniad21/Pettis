// Photo search for a found pet, and the owner's answers.
// Feature: Lost and Found, Pet Face Match.
// FLOW: PhotoMatchPage.js (finder), MyPhotoMatchesPage.js (owner) -> this controller -> PetMatchService
//       -> tables pet_trait_profiles, pet_match_candidates.
package com.pettis.lostfound.match;

import com.pettis.auth.model.User;
import com.pettis.common.exception.CareFieldException;
import com.pettis.lostfound.match.PetMatchDtos.*;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** Login required (SecurityConfig: anyRequest().authenticated()). */
@RestController
@RequestMapping("/api/lost-found/match")
public class MatchController {

    private final PetMatchService matches;

    public MatchController(PetMatchService matches) {
        this.matches = matches;
    }

    /** Multipart. colors (up to 3) and pattern are only used when the AI could not read the photo. */
    @PostMapping(consumes = "multipart/form-data")
    public MatchResponse match(@AuthenticationPrincipal User user,
                               @RequestParam(required = false) MultipartFile photo,
                               @RequestParam(required = false) String speciesHint,
                               @RequestParam(required = false) String latitude,
                               @RequestParam(required = false) String longitude,
                               @RequestParam(required = false) String area,
                               @RequestParam(required = false) List<String> colors,
                               @RequestParam(required = false) String pattern) {
        return matches.match(user, new MatchForm(photo, speciesHint, latitude, longitude, area, colors, pattern));
    }

    @PostMapping("/{lostPostId}/notify")
    @ResponseStatus(HttpStatus.CREATED)
    public NotifyResponse notifyOwner(@AuthenticationPrincipal User user, @PathVariable Long lostPostId,
                                      @Valid @RequestBody NotifyRequest req) {
        return matches.notifyOwner(user, lostPostId, req);
    }

    /** ?lostPostId= (optional) keeps only one of the caller's own reports; someone else's is a 404. */
    @GetMapping("/mine")
    public CandidatePage mine(@AuthenticationPrincipal User user, @RequestParam(required = false) String lostPostId,
                              @RequestParam(required = false) String page,
                              @RequestParam(required = false) String size) {
        Integer post = whole(lostPostId, "lostPostId");
        return matches.mine(user, post == null ? null : post.longValue(), whole(page, "page"), whole(size, "size"));
    }

    // The owner's answer: confirm opens a chat with the finder, dismiss only closes the match
    @PatchMapping("/candidates/{id}/confirm")
    public CandidateAnswer confirm(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return matches.confirm(user, id);
    }

    @PatchMapping("/candidates/{id}/dismiss")
    public CandidateAnswer dismiss(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return matches.dismiss(user, id);
    }

    @GetMapping("/for-post/{lostPostId}")
    public MatchResponse forPost(@AuthenticationPrincipal User user, @PathVariable Long lostPostId) {
        return matches.forPost(user, lostPostId);
    }

    private static Integer whole(String value, String name) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Integer.valueOf(value.trim());
        } catch (NumberFormatException e) {
            throw new CareFieldException(name, name + " must be a whole number");
        }
    }
}
