// Lost and found for a finder who scanned a tag, with no login.
// Feature: Lost and Found.
// FLOW: QR page of a missing pet -> useFinder.js -> this controller -> LostFoundScanLinkService -> table pet_sightings
//       -> the owner gets a notification.
package com.pettis.lostfound.controller;

import com.pettis.lostfound.dto.PetSightingDtos.SightingAccepted;
import com.pettis.lostfound.dto.PetSightingDtos.SightingRequest;
import com.pettis.lostfound.dto.PetSightingDtos.TagMissingStatus;
import com.pettis.lostfound.service.LostFoundScanLinkService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * No login required (SecurityConfig already permits /api/public/**). Used by the banner on the public QR page:
 * "is this pet missing?" and "I found this pet". Nothing here records a scan; ScanService still does that.
 */
@RestController
@RequestMapping("/api/public/lost-found")
public class LostFoundPublicController {

    private final LostFoundScanLinkService link;

    public LostFoundPublicController(LostFoundScanLinkService link) {
        this.link = link;
    }

    /** Not cached, so the banner disappears as soon as the owner marks the pet as found. */
    @GetMapping("/by-tag/{tagCode}")
    public ResponseEntity<TagMissingStatus> status(@PathVariable String tagCode) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(link.missingStatusByTag(tagCode));
    }

    /** 201 {ok:true} when saved. A filled honeypot gets 202 {ok:true} and nothing happens. */
    @PostMapping("/by-tag/{tagCode}/sighting")
    public ResponseEntity<SightingAccepted> sighting(@PathVariable String tagCode,
                                                     @RequestBody(required = false) SightingRequest req,
                                                     HttpServletRequest http) {
        String ip = LostFoundScanLinkService.resolveClientIp(http.getHeader("X-Forwarded-For"), http.getRemoteAddr());
        boolean saved = link.submitSighting(tagCode, req, ip);
        return ResponseEntity.status(saved ? HttpStatus.CREATED : HttpStatus.ACCEPTED).body(new SightingAccepted(true));
    }
}
