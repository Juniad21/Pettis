// The page a finder sees after scanning a tag, with no login.
// Feature: Smart Pet ID and scan alerts.
// FLOW: a phone scans the QR -> /pet/{tagCode} (PublicPetPage.js) -> this controller -> ScanService -> pets, scan_alerts.
package com.pettis.petid.controller;

import com.pettis.petid.dto.AlertDtos.*;
import com.pettis.petid.dto.PetDtos.PublicPetResponse;
import com.pettis.petid.service.PetService;
import com.pettis.petid.service.QrCodeService;
import com.pettis.petid.service.ScanService;
import jakarta.validation.Valid;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** No login required: these endpoints power the page a finder sees after scanning the QR code. */
@RestController
@RequestMapping("/api/public/pets")
public class PublicPetController {

    private final ScanService scans;
    private final PetService pets;
    private final QrCodeService qr;

    public PublicPetController(ScanService scans, PetService pets, QrCodeService qr) {
        this.scans = scans;
        this.pets = pets;
        this.qr = qr;
    }

    /** Read-only. Does NOT trigger an alert (so link previews and owner previews stay silent). */
    @GetMapping("/{tagCode}")
    public PublicPetResponse info(@PathVariable String tagCode) {
        return scans.publicInfo(tagCode);
    }

    /** Called by the public page when it opens: records the scan and alerts the owner. */
    @PostMapping("/{tagCode}/scan")
    public ScanResult scan(@PathVariable String tagCode,
                           @RequestHeader(value = "User-Agent", required = false) String userAgent) {
        return scans.recordScan(tagCode, userAgent);
    }

    // The finder shared a place (useFinder.js): it is added to the latest scan.
    @PostMapping("/{tagCode}/location")
    public void location(@PathVariable String tagCode, @Valid @RequestBody LocationRequest req) {
        scans.attachLocation(tagCode, req);
    }

    // The QR as a PNG picture. The website itself draws the QR in the browser (lib/qrCode.js) with the same address inside.
    @GetMapping(value = "/{tagCode}/qr", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> qr(@PathVariable String tagCode,
                                     @RequestParam(defaultValue = "false") boolean download,
                                     @RequestParam(defaultValue = "512") int size) {
        String code = tagCode.trim().toUpperCase();
        PublicPetResponse pet = scans.publicInfo(code); // 404 if the tag does not exist
        int px = Math.max(120, Math.min(size, 1024));
        // Not cached: an old picture would keep pointing at an old address after the public address changes
        ResponseEntity.BodyBuilder res = ResponseEntity.ok()
                .cacheControl(CacheControl.noCache())
                .contentType(MediaType.IMAGE_PNG);
        if (download) {
            res.header(HttpHeaders.CONTENT_DISPOSITION,
                    ContentDisposition.attachment().filename("pettis-" + code + "-qr.png").build().toString());
            return res.body(qr.generateTagPng(pets.publicUrl(code), pet.name(), code));
        }
        return res.body(qr.generatePng(pets.publicUrl(code), px));
    }
}
