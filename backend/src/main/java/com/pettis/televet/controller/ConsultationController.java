// Ask a vet, chat and rate the consultation.
// Feature: Tele-Vet.
// FLOW: pages in features/televet -> /api/consultations/** -> this controller -> ConsultationService -> repositories
//       -> tables consultations, consultation_messages, consultation_ratings.
package com.pettis.televet.controller;

import com.pettis.auth.model.User;
import com.pettis.petid.dto.PetDtos.PhotoResponse;
import com.pettis.televet.dto.ConsultationDtos.*;
import com.pettis.televet.service.ConsultationService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * Tele-Vet consultations. Owner actions (request, cancel, rate) and vet actions (accept, decline, complete, meeting
 * link, pet file) share this controller; the service checks the account type and that the caller is the
 * consultation's owner or vet (404 for anyone else).
 */
@RestController
@RequestMapping("/api/consultations")
public class ConsultationController {

    private final ConsultationService consultations;

    public ConsultationController(ConsultationService consultations) {
        this.consultations = consultations;
    }

    // The owner sends the "Ask this vet" form of VetDetailPage.js
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ConsultationView create(@AuthenticationPrincipal User user, @RequestBody CreateConsultationRequest req) {
        return consultations.create(user, req);
    }

    /** An owner sees their requests, a vet the ones addressed to them. Newest activity first. */
    @GetMapping
    public ConsultationPage list(@AuthenticationPrincipal User user,
                                 @RequestParam(required = false) String status,
                                 @RequestParam(required = false) Integer page,
                                 @RequestParam(required = false) Integer size) {
        return consultations.list(user, status, page, size);
    }

    @GetMapping("/{id}")
    public ConsultationView get(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return consultations.get(user, id);
    }

    @PatchMapping("/{id}/cancel")
    public ConsultationView cancel(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return consultations.cancel(user, id);
    }

    @PostMapping("/{id}/rating")
    @ResponseStatus(HttpStatus.CREATED)
    public ConsultationView rate(@AuthenticationPrincipal User user, @PathVariable Long id,
                                 @RequestBody RatingRequest req) {
        return consultations.rate(user, id, req);
    }

    // Accept, decline, complete and meeting-link are the buttons of the vet (VetActionsPanel.js)
    @PatchMapping("/{id}/accept")
    public ConsultationView accept(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return consultations.accept(user, id);
    }

    @PatchMapping("/{id}/decline")
    public ConsultationView decline(@AuthenticationPrincipal User user, @PathVariable Long id,
                                    @RequestBody(required = false) DeclineRequest req) {
        return consultations.decline(user, id, req);
    }

    @PatchMapping("/{id}/complete")
    public ConsultationView complete(@AuthenticationPrincipal User user, @PathVariable Long id,
                                     @RequestBody CompleteRequest req) {
        return consultations.complete(user, id, req);
    }

    @PatchMapping("/{id}/meeting-link")
    public ConsultationView meetingLink(@AuthenticationPrincipal User user, @PathVariable Long id,
                                        @RequestBody MeetingLinkRequest req) {
        return consultations.setMeetingLink(user, id, req);
    }

    /** Read-only pet health file, for the assigned vet while ACCEPTED or COMPLETED. */
    @GetMapping("/{id}/pet")
    public PetFile petFile(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return consultations.petFile(user, id);
    }

    /** Messages after afterId (all when omitted), oldest first. Poll this. */
    @GetMapping("/{id}/messages")
    public List<MessageView> messages(@AuthenticationPrincipal User user, @PathVariable Long id,
                                      @RequestParam(required = false) Long afterId) {
        return consultations.messages(user, id, afterId);
    }

    // Patient communication: saves one chat message (ConsultationChat.js)
    @PostMapping("/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageView send(@AuthenticationPrincipal User user, @PathVariable Long id,
                            @RequestBody SendMessageRequest req) {
        return consultations.send(user, id, req);
    }

    // Uploads a chat photo and returns its address. The browser then sends that address as a message.
    @PostMapping(value = "/{id}/photo", consumes = "multipart/form-data")
    public PhotoResponse photo(@AuthenticationPrincipal User user, @PathVariable Long id,
                               @RequestParam(value = "file", required = false) MultipartFile file) {
        return consultations.uploadPhoto(user, id, file);
    }

    // The chat was opened: the "new" badge goes away
    @PatchMapping("/{id}/read")
    public ReadResult read(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return consultations.markRead(user, id);
    }

    // MODIFY: a new action copies accept: one method here and one in ConsultationService.
    //   @PatchMapping("/{id}/reopen")
    //   public ConsultationView reopen(@AuthenticationPrincipal User user, @PathVariable Long id) {
    //       return consultations.reopen(user, id);
    //   }
}
