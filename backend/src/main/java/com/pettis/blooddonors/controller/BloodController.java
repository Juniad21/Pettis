// Donor profiles, donor search and blood requests.
// Feature: Blood Donors.
package com.pettis.blooddonors.controller;

import com.pettis.auth.model.User;
import com.pettis.blooddonors.dto.BloodDtos.*;
import com.pettis.blooddonors.service.BloodDonorService;
import com.pettis.blooddonors.service.BloodRequestService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Pet blood-donor registry: donor profiles, donor search, blood requests, the board and responses (Module 3). */
@RestController
@RequestMapping("/api/blood")
public class BloodController {

    private final BloodDonorService donors;
    private final BloodRequestService requests;

    public BloodController(BloodDonorService donors, BloodRequestService requests) {
        this.donors = donors;
        this.requests = requests;
    }

    // ---------- donors ----------

    @PostMapping("/donors")
    @ResponseStatus(HttpStatus.CREATED)
    public DonorView createDonor(@AuthenticationPrincipal User user, @RequestBody DonorRequest req) {
        return donors.create(user, req);
    }

    @GetMapping("/donors/mine")
    public List<DonorView> myDonors(@AuthenticationPrincipal User user) {
        return donors.mine(user);
    }

    /** species is required; results are compatible, available donors only. */
    @GetMapping("/donors/search")
    public DonorPage search(@AuthenticationPrincipal User user,
                            @RequestParam(required = false) String species,
                            @RequestParam(required = false) String bloodType,
                            @RequestParam(required = false) String city,
                            @RequestParam(required = false) Double lat,
                            @RequestParam(required = false) Double lng,
                            @RequestParam(required = false) Double maxDistanceKm,
                            @RequestParam(required = false) Boolean eligibleOnly,
                            @RequestParam(required = false) Integer page,
                            @RequestParam(required = false) Integer size) {
        return donors.search(user, species, bloodType, city, lat, lng, maxDistanceKm, eligibleOnly, page, size);
    }

    @PutMapping("/donors/{id}")
    public DonorView updateDonor(@AuthenticationPrincipal User user, @PathVariable Long id,
                                 @RequestBody DonorRequest req) {
        return donors.update(user, id, req);
    }

    @PatchMapping("/donors/{id}/availability")
    public DonorView availability(@AuthenticationPrincipal User user, @PathVariable Long id,
                                  @RequestBody AvailabilityRequest req) {
        return donors.setAvailability(user, id, req);
    }

    @PatchMapping("/donors/{id}/donated")
    public DonorView donated(@AuthenticationPrincipal User user, @PathVariable Long id,
                             @RequestBody(required = false) DonatedRequest req) {
        return donors.markDonated(user, id, req);
    }

    @DeleteMapping("/donors/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteDonor(@AuthenticationPrincipal User user, @PathVariable Long id) {
        donors.delete(user, id);
    }

    @PostMapping("/donors/{id}/invite")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseView invite(@AuthenticationPrincipal User user, @PathVariable Long id,
                               @RequestBody InviteRequest req) {
        return requests.invite(user, id, req);
    }

    // ---------- requests ----------

    @PostMapping("/requests")
    @ResponseStatus(HttpStatus.CREATED)
    public RequestView createRequest(@AuthenticationPrincipal User user, @RequestBody BloodRequestForm req) {
        return requests.create(user, req);
    }

    @GetMapping("/requests/mine")
    public RequestPage myRequests(@AuthenticationPrincipal User user,
                                  @RequestParam(required = false) Integer page,
                                  @RequestParam(required = false) Integer size) {
        return requests.mine(user, page, size);
    }

    @GetMapping("/requests/{id}")
    public RequestView getRequest(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return requests.get(user, id);
    }

    @PatchMapping("/requests/{id}/fulfil")
    public RequestView fulfil(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return requests.fulfil(user, id);
    }

    @PatchMapping("/requests/{id}/cancel")
    public RequestView cancel(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return requests.cancel(user, id);
    }

    @PostMapping("/requests/{id}/respond")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseView respond(@AuthenticationPrincipal User user, @PathVariable Long id,
                                @RequestBody RespondRequest req) {
        return requests.respond(user, id, req);
    }

    // ---------- board and responses ----------

    @GetMapping("/board")
    public RequestPage board(@AuthenticationPrincipal User user,
                             @RequestParam(required = false) String species,
                             @RequestParam(required = false) String city,
                             @RequestParam(required = false) String urgency,
                             @RequestParam(required = false) Integer page,
                             @RequestParam(required = false) Integer size) {
        return requests.board(user, species, city, urgency, page, size);
    }

    /** My donor pets' responses and invitations, each with its request. */
    @GetMapping("/responses/mine")
    public List<MyResponseView> myResponses(@AuthenticationPrincipal User user) {
        return requests.myResponses(user);
    }

    @PatchMapping("/responses/{id}/withdraw")
    public ResponseView withdraw(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return requests.withdraw(user, id);
    }

    @PatchMapping("/responses/{id}/accept")
    public ResponseView accept(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return requests.accept(user, id);
    }

    @PatchMapping("/responses/{id}/decline")
    public ResponseView decline(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return requests.decline(user, id);
    }
}
