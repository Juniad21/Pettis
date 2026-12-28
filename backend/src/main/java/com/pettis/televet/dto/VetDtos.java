// Shapes for vets.
// Feature: Tele-Vet.
package com.pettis.televet.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Vet directory and vet profile (Module 3, Tele-Vet). Never carries a vet's email or phone. */
public final class VetDtos {
    // MODIFY: a new profile field goes at the end of VetProfileRequest (save), VetProfileView (own form) and
    //   VetPublicProfile (what owners see), for example:  , String clinicAddress
    //   Then fill it in VetProfileService: update, toOwnView and publicProfile.
    private VetDtos() {}

    /** One card in the directory. userId is the vet's user id (used to request a consultation). */
    public record VetCard(Long userId, String fullName, String clinicName, String specialization,
                          Integer experienceYears, BigDecimal consultationFee, String languages, boolean available,
                          boolean verified, double averageRating, int ratingCount) {}

    public record VetPage(List<VetCard> items, int page, int size, long totalElements, int totalPages) {}

    public record ReviewView(int stars, String review, String reviewerName, Instant createdAt) {}

    public record VetPublicProfile(Long userId, String fullName, String clinicName, String specialization,
                                   Integer experienceYears, String bio, BigDecimal consultationFee, String languages,
                                   String licenseNumber, boolean available, boolean verified, double averageRating,
                                   int ratingCount, List<ReviewView> recentReviews) {}

    /** The caller's own profile (GET/PUT /api/vet/profile). */
    public record VetProfileView(Long userId, String fullName, String licenseNumber, String clinicName,
                                 String specialization, Integer experienceYears, String bio,
                                 BigDecimal consultationFee, String languages, boolean available, boolean verified,
                                 double averageRating, int ratingCount, long openRequests, long activeConsultations) {}

    /** Body of PUT /api/vet/profile. Checked field by field in VetProfileService. */
    public record VetProfileRequest(String licenseNumber, String clinicName, String specialization,
                                    Integer experienceYears, String bio, BigDecimal consultationFee,
                                    String languages, Boolean available) {}
}
