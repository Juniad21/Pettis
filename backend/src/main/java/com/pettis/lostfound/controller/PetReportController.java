// Lost and found reports, photos and matches.
// Feature: Lost and Found.
// FLOW: LostFoundPage.js, PetReportForm.js, ReportDetailPage.js -> /api/lost-found/** -> this controller
//       -> PetReportService -> PetReportRepository -> table pet_reports.
package com.pettis.lostfound.controller;

import com.pettis.auth.model.User;
import com.pettis.common.exception.ApiException;
import com.pettis.lostfound.dto.PetReportDtos.*;
import com.pettis.lostfound.external.LostFoundWeatherService;
import com.pettis.lostfound.model.PetReport;
import com.pettis.lostfound.service.LostFoundScanLinkService;
import com.pettis.lostfound.service.PetReportPhotoService;
import com.pettis.lostfound.service.PetReportService;
import com.pettis.lostfound.service.PetReportService.SearchFilters;
import com.pettis.petid.dto.PetDtos.PhotoResponse;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** Module 2: Lost &amp; Found Pets. Every endpoint needs a logged-in user (SecurityConfig: anyRequest().authenticated()). */
@RestController
@RequestMapping("/api/lost-found")
public class PetReportController {

    private final PetReportService reports;
    private final LostFoundWeatherService weather;
    private final PetReportPhotoService photos;
    private final LostFoundScanLinkService link;

    public PetReportController(PetReportService reports, LostFoundWeatherService weather,
                               PetReportPhotoService photos, LostFoundScanLinkService link) {
        this.reports = reports;
        this.weather = weather;
        this.photos = photos;
        this.link = link;
    }

    /** Search open reports. Filters are optional; near-me needs nearLat and nearLng together. */
    @GetMapping("/reports")
    public PetReportPage search(@AuthenticationPrincipal User user,
                                @RequestParam(required = false) String type,
                                @RequestParam(required = false) String species,
                                @RequestParam(required = false) String status,
                                @RequestParam(required = false) String q,
                                @RequestParam(required = false) String eventDateFrom,
                                @RequestParam(required = false) String nearLat,
                                @RequestParam(required = false) String nearLng,
                                @RequestParam(required = false) String radiusKm,
                                @RequestParam(required = false) String sort,
                                @RequestParam(required = false) String page,
                                @RequestParam(required = false) String size) {
        return reports.search(user, new SearchFilters(type, species, status, q, date(eventDateFrom),
                decimal(nearLat, "nearLat"), decimal(nearLng, "nearLng"), decimal(radiusKm, "radiusKm"), sort,
                whole(page, "page"), whole(size, "size")));
    }

    @GetMapping("/reports/mine")
    public List<PetReportSummary> mine(@AuthenticationPrincipal User user) {
        return reports.mine(user);
    }

    // One report for ReportDetailPage.js and the edit form
    @GetMapping("/reports/{id}")
    public PetReportResponse get(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return reports.get(user, id);
    }

    // "Publish my report". @Valid runs the checks written in PetReportDtos.
    @PostMapping("/reports")
    @ResponseStatus(HttpStatus.CREATED)
    public PetReportResponse create(@AuthenticationPrincipal User user, @Valid @RequestBody PetReportRequest req) {
        return reports.create(user, req);
    }

    @PutMapping("/reports/{id}")
    public PetReportResponse update(@AuthenticationPrincipal User user, @PathVariable Long id,
                                    @Valid @RequestBody PetReportRequest req) {
        return reports.update(user, id, req);
    }

    // Only the person who made the report: the service answers 404 for anyone else
    @DeleteMapping("/reports/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal User user, @PathVariable Long id) {
        reports.delete(user, id);
    }

    /**
     * {"resolved": true, "reason"?: FOUND_VIA_QR_SCAN|FOUND_OTHER_WAY|NO_LONGER_MISSING, "note"?: "..."} marks the
     * pet as reunited (a MISSING report gets a default reason); false reopens the report and clears both.
     */
    @PatchMapping("/reports/{id}/resolved")
    public PetReportResponse resolve(@AuthenticationPrincipal User user, @PathVariable Long id,
                                     @Valid @RequestBody ResolveRequest req) {
        return link.resolve(user, id, req);
    }

    // Reports of the opposite type that look like this one, each with a score
    @GetMapping("/reports/{id}/matches")
    public List<MatchResult> matches(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return reports.findMatches(user, id);
    }

    /** ?ids=1,2 or ?ids=1,2,3 */
    @GetMapping("/compare")
    public CompareResponse compare(@AuthenticationPrincipal User user, @RequestParam(required = false) String ids) {
        List<Long> parsed = new ArrayList<>();
        if (ids != null) {
            for (String part : ids.split(",")) {
                if (!part.isBlank()) {
                    parsed.add(whole(part.trim(), "ids").longValue());
                }
            }
        }
        return reports.compare(user, parsed);
    }

    /** Search conditions at the report's location. Always 200 for an existing report; available=false on failure. */
    @GetMapping("/reports/{id}/weather")
    public WeatherAdvice reportWeather(@PathVariable Long id) {
        PetReport r = reports.findAny(id);
        return weather.forReport(r.getLatitude(), r.getLongitude(), r.getLocationText());
    }

    /** Search conditions for the form ("Check search conditions"). */
    @GetMapping("/weather")
    public WeatherAdvice weather(@RequestParam(required = false) String lat, @RequestParam(required = false) String lng) {
        Double la = decimal(lat, "lat");
        Double lo = decimal(lng, "lng");
        if (la == null || lo == null) {
            throw ApiException.badRequest("Give both lat and lng");
        }
        if (Math.abs(la) > 90 || Math.abs(lo) > 180) {
            throw ApiException.badRequest("Latitude must be between -90 and 90 and longitude between -180 and 180");
        }
        return weather.forCoordinates(la, lo);
    }

    /** Uploads a report photo with the shared photo rules (JPG, PNG, WEBP; max 8 MB). */
    @PostMapping(value = "/photo", consumes = "multipart/form-data")
    public PhotoResponse uploadPhoto(@RequestParam("file") MultipartFile file) {
        return new PhotoResponse(photos.upload(file));
    }

    // MODIFY: a new endpoint goes here, for example only the user's open reports:
    //   @GetMapping("/reports/mine/open")
    //   public List<PetReportSummary> myOpen(@AuthenticationPrincipal User user) {
    //       return reports.myOpen(user);   // write this method in PetReportService
    //   }
    // Query parameters are parsed here so a bad value is a clear 400, not a generic error.

    private static Double decimal(String value, String name) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            double d = Double.parseDouble(value.trim());
            if (!Double.isFinite(d)) {
                throw new NumberFormatException();
            }
            return d;
        } catch (NumberFormatException e) {
            throw ApiException.badRequest(name + " must be a number");
        }
    }

    private static Integer whole(String value, String name) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Integer.valueOf(value.trim());
        } catch (NumberFormatException e) {
            throw ApiException.badRequest(name + " must be a whole number");
        }
    }

    private static LocalDate date(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw ApiException.badRequest("eventDateFrom must be a date like 2026-03-15");
        }
    }
}
