// The vet directory and vet profiles.
// Feature: Tele-Vet.
// FLOW: VetController -> a method here -> VetProfileRepository -> toCard, publicProfile or toOwnView -> JSON.
// A vet profile row is first made in AuthService, when a vet registers.
package com.pettis.televet.service;

import com.pettis.auth.model.User;
import com.pettis.common.exception.ApiException;
import com.pettis.common.exception.CareFieldException;
import com.pettis.televet.dto.VetDtos.*;
import com.pettis.televet.model.ConsultationStatus;
import com.pettis.televet.model.VetProfile;
import com.pettis.televet.repository.ConsultationRatingRepository;
import com.pettis.televet.repository.ConsultationRepository;
import com.pettis.televet.repository.VetProfileRepository;
import jakarta.persistence.criteria.Join;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Vet directory, public vet profiles and the vet's own profile (Module 3, Tele-Vet). The directory never returns an
 * email or phone. Role checks happen here, not in SecurityConfig.
 */
@Service
public class VetProfileService {

    public static final String VETS_ONLY = "Vet accounts only";
    public static final String VET_NOT_FOUND = "Vet not found";
    public static final int DEFAULT_SIZE = 12;
    public static final int MAX_SIZE = 50;
    public static final BigDecimal MAX_FEE = new BigDecimal("1000000");

    private final VetProfileRepository profiles;
    private final ConsultationRatingRepository ratings;
    private final ConsultationRepository consultations;

    public VetProfileService(VetProfileRepository profiles, ConsultationRatingRepository ratings,
                             ConsultationRepository consultations) {
        this.profiles = profiles;
        this.ratings = ratings;
        this.consultations = consultations;
    }

    // ---------- directory ----------

    @Transactional(readOnly = true)
    public VetPage directory(String q, String specialization, Boolean availableOnly, Integer page, Integer size) {
        Map<String, String> problems = new LinkedHashMap<>();
        int p = page == null ? 0 : page;
        int n = size == null ? DEFAULT_SIZE : size;
        if (p < 0) {
            problems.put("page", "Page must be 0 or more");
        }
        if (n < 1 || n > MAX_SIZE) {
            problems.put("size", "Size must be between 1 and " + MAX_SIZE);
        }
        String query = q == null ? "" : q.trim();
        if (query.length() > 100) {
            problems.put("q", "Search must be at most 100 characters");
        }
        String spec = specialization == null ? "" : specialization.trim();
        if (spec.length() > 80) {
            problems.put("specialization", "Specialization must be at most 80 characters");
        }
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }

        Specification<VetProfile> where = sortedByRating();
        if (!query.isEmpty()) {
            String like = "%" + escapeLike(query.toLowerCase()) + "%";
            where = where.and((root, cq, cb) -> {
                Join<VetProfile, User> u = root.join("user");
                return cb.or(cb.like(cb.lower(u.<String>get("fullName")), like, '\\'),
                        cb.like(cb.lower(root.<String>get("clinicName")), like, '\\'),
                        cb.like(cb.lower(root.<String>get("specialization")), like, '\\'));
            });
        }
        if (!spec.isEmpty()) {
            String like = "%" + escapeLike(spec.toLowerCase()) + "%";
            where = where.and((root, cq, cb) -> cb.like(cb.lower(root.<String>get("specialization")), like, '\\'));
        }
        // MODIFY: a new filter is one more "if" with where.and(...). Add the @RequestParam in VetController and the parameter above.
        if (Boolean.TRUE.equals(availableOnly)) {
            where = where.and((root, cq, cb) -> cb.isTrue(root.<Boolean>get("available")));
        }
        Page<VetProfile> found = profiles.findAll(where, PageRequest.of(p, n));
        return new VetPage(found.getContent().stream().map(VetProfileService::toCard).toList(), p, n,
                found.getTotalElements(), found.getTotalPages());
    }

    /**
     * Rating, then number of ratings, then experience (null as 0). Set inside the specification because the
     * expressions need coalesce; Spring Data drops it again for the count query.
     */
    // MODIFY: the order of the vets is the orderBy below
    private static Specification<VetProfile> sortedByRating() {
        return (root, cq, cb) -> {
            Class<?> type = cq.getResultType();
            if (type != Long.class && type != long.class) {
                cq.orderBy(cb.desc(root.get("averageRating")), cb.desc(root.get("ratingCount")),
                        cb.desc(cb.coalesce(root.<Integer>get("experienceYears"), 0)), cb.asc(root.get("id")));
            }
            return cb.conjunction();
        };
    }

    @Transactional(readOnly = true)
    public VetPublicProfile publicProfile(Long vetUserId) {
        VetProfile v = profiles.findByUserIdWithUser(vetUserId).orElseThrow(() -> ApiException.notFound(VET_NOT_FOUND));
        List<ReviewView> reviews = ratings.findRecentForVet(vetUserId, PageRequest.of(0, 5)).stream()
                .map(r -> new ReviewView(r.getStars(), r.getReview(), firstName(r.getOwner().getFullName()),
                        r.getCreatedAt()))
                .toList();
        User u = v.getUser();
        return new VetPublicProfile(u.getId(), u.getFullName(), v.getClinicName(), v.getSpecialization(),
                v.getExperienceYears(), v.getBio(), v.getConsultationFee(), v.getLanguages(), v.getLicenseNumber(),
                v.isAvailable(), v.isVerified(), round1(v.getAverageRating()), v.getRatingCount(), reviews);
    }

    // ---------- own profile ----------

    @Transactional(readOnly = true)
    public VetProfileView myProfile(User user) {
        return toOwnView(user, requireProfile(user));
    }

    @Transactional
    public VetProfileView update(User user, VetProfileRequest req) {
        VetProfile v = requireProfile(user);
        if (req == null) {
            throw ApiException.badRequest("Request body is required");
        }
        Map<String, String> problems = new LinkedHashMap<>();
        String license = trim(req.licenseNumber());
        if (license == null) {
            problems.put("licenseNumber", "License number is required");
        } else if (license.length() > 60) {
            problems.put("licenseNumber", "License number must be at most 60 characters");
        }
        String clinic = trim(req.clinicName());
        if (clinic == null) {
            problems.put("clinicName", "Clinic name is required");
        } else if (clinic.length() > 120) {
            problems.put("clinicName", "Clinic name must be at most 120 characters");
        }
        String specialization = trim(req.specialization());
        if (specialization != null && specialization.length() > 80) {
            problems.put("specialization", "Specialization must be at most 80 characters");
        }
        if (req.experienceYears() != null && (req.experienceYears() < 0 || req.experienceYears() > 60)) {
            problems.put("experienceYears", "Experience must be between 0 and 60 years");
        }
        String bio = trim(req.bio());
        if (bio != null && bio.length() > 1000) {
            problems.put("bio", "Bio must be at most 1000 characters");
        }
        BigDecimal fee = req.consultationFee();
        if (fee != null && (fee.signum() < 0 || fee.compareTo(MAX_FEE) > 0 || fee.scale() > 2)) {
            problems.put("consultationFee", "Fee must be between 0 and 1,000,000 with at most 2 decimals");
        }
        String languages = trim(req.languages());
        if (languages != null && languages.length() > 120) {
            problems.put("languages", "Languages must be at most 120 characters");
        }
        // MODIFY: a new check goes above this line, with the input name of VetProfilePage.js as the key
        if (!problems.isEmpty()) {
            throw new CareFieldException(problems);
        }
        if (!license.equals(v.getLicenseNumber())) {
            v.setVerified(false); // a new license number has to be verified again
        }
        // Copy to the entity and save. MODIFY: add  v.setClinicAddress(trim(req.clinicAddress()));
        v.setLicenseNumber(license);
        v.setClinicName(clinic);
        v.setSpecialization(specialization);
        v.setExperienceYears(req.experienceYears());
        v.setBio(bio);
        v.setConsultationFee(fee);
        v.setLanguages(languages);
        if (req.available() != null) {
            v.setAvailable(req.available());
        }
        return toOwnView(user, profiles.saveAndFlush(v));
    }

    // ---------- helpers ----------

    // ===== IMPORTANT: role check, only vet accounts =====
    public static void requireVet(User user) {
        if (!user.isVet()) {
            throw new ApiException(HttpStatus.FORBIDDEN, VETS_ONLY);
        }
    }

    private VetProfile requireProfile(User user) {
        requireVet(user);
        return profiles.findByUser(user).orElseThrow(() -> ApiException.notFound("Vet profile not found"));
    }

    private VetProfileView toOwnView(User user, VetProfile v) {
        return new VetProfileView(user.getId(), user.getFullName(), v.getLicenseNumber(), v.getClinicName(),
                v.getSpecialization(), v.getExperienceYears(), v.getBio(), v.getConsultationFee(), v.getLanguages(),
                v.isAvailable(), v.isVerified(), round1(v.getAverageRating()), v.getRatingCount(),
                consultations.countByVetAndStatus(user, ConsultationStatus.REQUESTED),
                consultations.countByVetAndStatus(user, ConsultationStatus.ACCEPTED));
    }

    public static VetCard toCard(VetProfile v) {
        User u = v.getUser();
        return new VetCard(u.getId(), u.getFullName(), v.getClinicName(), v.getSpecialization(),
                v.getExperienceYears(), v.getConsultationFee(), v.getLanguages(), v.isAvailable(), v.isVerified(),
                round1(v.getAverageRating()), v.getRatingCount());
    }

    public static double round1(double d) {
        return Math.round(d * 10) / 10.0;
    }

    public static String firstName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "Pet owner";
        }
        return fullName.trim().split("\\s+")[0];
    }

    public static String trim(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    public static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
