// Make, list and delete AI pet pictures.
// Feature: AI Pet Images.
package com.pettis.aistudio.controller;

import com.pettis.aistudio.dto.AiStudioDtos.*;
import com.pettis.aistudio.service.AiStudioService;
import com.pettis.auth.model.User;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** AI Pet Studio (Module 3, Moune): creative pet pictures made with Gemini. Every picture is the caller's own. */
@RestController
@RequestMapping("/api/ai-studio")
public class AiStudioController {

    private final AiStudioService studio;

    public AiStudioController(AiStudioService studio) {
        this.studio = studio;
    }

    @GetMapping("/styles")
    public List<StyleView> styles() {
        return studio.styles();
    }

    @GetMapping("/quota")
    public QuotaView quota(@AuthenticationPrincipal User user) {
        return studio.quota(user);
    }

    /** Multipart: photo (optional), petId (optional), style (required), prompt (optional, required for CUSTOM). */
    @PostMapping(value = "/images", consumes = "multipart/form-data")
    @ResponseStatus(HttpStatus.CREATED)
    public AiImageView generate(@AuthenticationPrincipal User user,
                                @RequestParam(value = "photo", required = false) MultipartFile photo,
                                @RequestParam(value = "petId", required = false) Long petId,
                                @RequestParam(value = "style", required = false) String style,
                                @RequestParam(value = "prompt", required = false) String prompt) {
        return studio.generate(user, photo, petId, style, prompt);
    }

    @GetMapping("/images")
    public AiImagePage gallery(@AuthenticationPrincipal User user,
                               @RequestParam(required = false) Integer page,
                               @RequestParam(required = false) Integer size) {
        return studio.gallery(user, page, size);
    }

    @GetMapping("/images/{id}")
    public AiImageView get(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return studio.get(user, id);
    }

    @DeleteMapping("/images/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal User user, @PathVariable Long id) {
        studio.delete(user, id);
    }
}
