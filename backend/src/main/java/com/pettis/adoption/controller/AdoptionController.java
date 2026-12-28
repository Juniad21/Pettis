// Adoption listings and requests.
// Feature: Pet Adoption.
// FLOW: pages in features/adoption -> /api/adoption/** -> this controller -> AdoptionService -> repositories
//       -> tables adoption_listings, adoption_requests.
package com.pettis.adoption.controller;

import com.pettis.adoption.dto.AdoptionDtos.*;
import com.pettis.adoption.service.AdoptionService;
import com.pettis.auth.model.User;
import com.pettis.petid.dto.PetDtos.PhotoResponse;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** Pet Adoption listings and requests. Owner and vet accounts can both post and request. */
@RestController
@RequestMapping("/api/adoption")
public class AdoptionController {

    private final AdoptionService adoption;

    public AdoptionController(AdoptionService adoption) {
        this.adoption = adoption;
    }

    /**
     * Newest first. status defaults to AVAILABLE (PENDING or ADOPTED on request). The pet-size filter is petSize,
     * because size is the page size.
     */
    @GetMapping("/listings")
    public ListingPage browse(@RequestParam(required = false) String species,
                              @RequestParam(required = false) String gender,
                              @RequestParam(required = false) String petSize,
                              @RequestParam(required = false) String city,
                              @RequestParam(required = false) String q,
                              @RequestParam(required = false) Integer maxAgeMonths,
                              @RequestParam(required = false) String status,
                              @RequestParam(required = false) Integer page,
                              @RequestParam(required = false) Integer size) {
        return adoption.browse(species, gender, petSize, city, q, maxAgeMonths, status, page, size);
    }

    // One listing for AdoptionDetailPage.js
    @GetMapping("/listings/{id}")
    public ListingView get(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return adoption.get(user, id);
    }

    // AdoptionForm.js sends this. No @Valid here: AdoptionService.applyFields does the checks.
    @PostMapping("/listings")
    @ResponseStatus(HttpStatus.CREATED)
    public ListingView create(@AuthenticationPrincipal User user, @RequestBody ListingRequest req) {
        return adoption.create(user, req);
    }

    @PutMapping("/listings/{id}")
    public ListingView update(@AuthenticationPrincipal User user, @PathVariable Long id,
                              @RequestBody ListingRequest req) {
        return adoption.update(user, id, req);
    }

    // PATCH changes one thing only: here the status
    @PatchMapping("/listings/{id}/withdraw")
    public ListingView withdraw(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return adoption.withdraw(user, id);
    }

    @DeleteMapping("/listings/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal User user, @PathVariable Long id) {
        adoption.delete(user, id);
    }

    // Uploads one picture and returns its address
    @PostMapping(value = "/photo", consumes = "multipart/form-data")
    public PhotoResponse photo(@AuthenticationPrincipal User user,
                               @RequestParam(value = "file", required = false) MultipartFile file) {
        return adoption.uploadPhoto(user, file);
    }

    // MyAdoptionPage.js: my listings and the requests I sent
    @GetMapping("/mine")
    public MineResponse mine(@AuthenticationPrincipal User user) {
        return adoption.mine(user);
    }

    // "Send request" of someone who wants to adopt
    @PostMapping("/listings/{id}/requests")
    @ResponseStatus(HttpStatus.CREATED)
    public RequestView sendRequest(@AuthenticationPrincipal User user, @PathVariable Long id,
                                   @RequestBody SendRequest req) {
        return adoption.sendRequest(user, id, req);
    }

    @GetMapping("/listings/{id}/requests")
    public List<RequestView> requests(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return adoption.listRequests(user, id);
    }

    // Accept and Decline are for the poster, Cancel is for the person who asked
    @PatchMapping("/requests/{id}/accept")
    public RequestView accept(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return adoption.accept(user, id);
    }

    @PatchMapping("/requests/{id}/decline")
    public RequestView decline(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return adoption.decline(user, id);
    }

    @PatchMapping("/requests/{id}/cancel")
    public RequestView cancel(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return adoption.cancel(user, id);
    }

    // MODIFY: a new endpoint copies one of the methods above, for example how many requests a listing has:
    //   @GetMapping("/listings/{id}/request-count")
    //   public long requestCount(@AuthenticationPrincipal User user, @PathVariable Long id) {
    //       return adoption.requestCount(user, id);   // write this method in AdoptionService
    //   }
}
