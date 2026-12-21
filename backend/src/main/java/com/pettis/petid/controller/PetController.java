// Create, edit and delete pet profiles and their photo and QR tag.
// Feature: Smart Pet ID and scan alerts.
package com.pettis.petid.controller;

import com.pettis.auth.model.User;
import com.pettis.common.external.PhotoStorageService;
import com.pettis.petid.dto.PetDtos.*;
import com.pettis.petid.service.PetService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/pets")
public class PetController {

    private final PetService pets;
    private final PhotoStorageService photos;

    public PetController(PetService pets, PhotoStorageService photos) {
        this.pets = pets;
        this.photos = photos;
    }

    @GetMapping
    public List<PetResponse> list(@AuthenticationPrincipal User user) {
        return pets.list(user);
    }

    @GetMapping("/{id}")
    public PetResponse get(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return pets.get(user, id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PetResponse create(@AuthenticationPrincipal User user, @Valid @RequestBody PetRequest req) {
        return pets.create(user, req);
    }

    @PutMapping("/{id}")
    public PetResponse update(@AuthenticationPrincipal User user, @PathVariable Long id,
                              @Valid @RequestBody PetRequest req) {
        return pets.update(user, id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal User user, @PathVariable Long id) {
        pets.delete(user, id);
    }

    /** Uploads a photo to Cloudinary (or local fallback) and returns the optimised URL. */
    @PostMapping(value = "/photo", consumes = "multipart/form-data")
    public PhotoResponse uploadPhoto(@RequestParam("file") MultipartFile file) {
        return new PhotoResponse(photos.store(file));
    }
}
