// Create, edit and delete pet profiles and their photo and QR tag.
// Feature: Smart Pet ID and scan alerts.
// FLOW: PetForm.js, DashboardPage.js -> /api/pets -> this controller -> PetService -> PetRepository -> table pets.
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

    // GET /api/pets: the pets of the logged-in user. @AuthenticationPrincipal is the user found from the JWT.
    @GetMapping
    public List<PetResponse> list(@AuthenticationPrincipal User user) {
        return pets.list(user);
    }

    // GET /api/pets/5: one pet, used to fill the edit form. @PathVariable takes the 5 from the address.
    @GetMapping("/{id}")
    public PetResponse get(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return pets.get(user, id);
    }

    // POST /api/pets: @RequestBody turns the JSON into a PetRequest, @Valid runs the checks written in PetDtos.
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PetResponse create(@AuthenticationPrincipal User user, @Valid @RequestBody PetRequest req) {
        return pets.create(user, req);
    }

    // PUT /api/pets/5: saves the edit form.
    @PutMapping("/{id}")
    public PetResponse update(@AuthenticationPrincipal User user, @PathVariable Long id,
                              @Valid @RequestBody PetRequest req) {
        return pets.update(user, id, req);
    }

    // DELETE /api/pets/5: answers 204 (no body). The scans of the pet are removed with it.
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

    // MODIFY: a new endpoint copies one of the methods above. It needs a login by itself; only /api/public/** is open.
    //   @GetMapping("/by-species")
    //   public List<PetResponse> bySpecies(@AuthenticationPrincipal User user, @RequestParam String species) {
    //       return pets.listBySpecies(user, species);   // write this method in PetService
    //   }
}
