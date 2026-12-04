package com.pettis.controller;

import com.pettis.dto.AlertDtos.*;
import com.pettis.dto.PetDtos.PublicPetResponse;
import com.pettis.service.PetService;
import com.pettis.service.QrCodeService;
import com.pettis.service.ScanService;
import jakarta.validation.Valid;
import java.util.concurrent.TimeUnit;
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

    @PostMapping("/{tagCode}/location")
    public void location(@PathVariable String tagCode, @Valid @RequestBody LocationRequest req) {
        scans.attachLocation(tagCode, req);
    }

    @GetMapping(value = "/{tagCode}/qr", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> qr(@PathVariable String tagCode,
                                     @RequestParam(defaultValue = "false") boolean download,
                                     @RequestParam(defaultValue = "360") int size) {
        String code = tagCode.trim().toUpperCase();
        scans.publicInfo(code); // 404 if the tag does not exist
        int px = Math.max(120, Math.min(size, 1024));
        ResponseEntity.BodyBuilder res = ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(1, TimeUnit.HOURS).cachePublic())
                .contentType(MediaType.IMAGE_PNG);
        if (download) {
            res.header(HttpHeaders.CONTENT_DISPOSITION,
                    ContentDisposition.attachment().filename("pettis-" + code + "-qr.png").build().toString());
        }
        return res.body(qr.generatePng(pets.publicUrl(code), px));
    }
}
