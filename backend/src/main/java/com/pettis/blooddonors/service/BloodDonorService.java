// Donor profiles and donor search.
// Feature: Blood Donors.
package com.pettis.blooddonors.service;

import com.pettis.auth.model.User;
import com.pettis.blooddonors.dto.BloodDtos.*;
import com.pettis.blooddonors.model.BloodDonorProfile;
import com.pettis.blooddonors.model.BloodSpecies;
import com.pettis.blooddonors.repository.BloodDonorProfileRepository;
import com.pettis.common.config.AppProperties;
import com.pettis.common.exception.ApiException;
import com.pettis.common.storage.UploadUrls;
import com.pettis.petid.model.Pet;
import com.pettis.petid.repository.PetRepository;
import com.pettis.rescue.exception.RescueFieldException;
import com.pettis.rescue.service.RescueSupport;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pet blood-donor profiles and donor search (Module 3, Pronoy). An owner registers their own dogs and cats (one
 * profile per pet, at most {@value #MAX_PER_OWNER}); other owners' profiles are a 404. Search returns compatible,
 * available donors only, without any owner contact details and with coordinates rounded to 2 decimals.
 */
@Service
public class BloodDonorService {

    public static final int MAX_PER_OWNER = 5;
    static final int SEARCH_CANDIDATES = 500;
    static final String NOT_FOUND = "Donor profile not found";

    private final BloodDonorProfileRepository donors;
    private final PetRepository pets;
    private final AppProperties props;

    public BloodDonorService(BloodDonorProfileRepository donors, PetRepository pets, AppProperties props) {
        this.donors = donors;
        this.pets = pets;
        this.props = props;
    }

    LocalDate today() {
        return LocalDate.now(ZoneId.of(props.timezone()));
    }

    // ---------- my donors ----------

    @Transactional
    public DonorView create(User user, DonorRequest req) {
        if (req == null) {
            throw ApiException.badRequest("Request body is required");
        }
        Map<String, String> problems = new LinkedHashMap<>();
        Pet pet = null;
        BloodSpecies species = null;
        if (req.petId() == null) {
            problems.put("petId", "Choose one of your pets");
        } else {
            pet = pets.findByIdAndOwner(req.petId(), user).orElse(null);
            if (pet == null) {
                problems.put("petId", "Choose one of your pets");
            } else {
                species = BloodRules.speciesOf(pet.getSpecies());
                if (species == null) {
                    problems.put("petId", "Only dogs and cats can register as blood donors");
                }
            }
        }
        String type = checkFields(species, req, problems);
        if (!problems.isEmpty()) {
            throw new RescueFieldException(problems);
        }
        if (donors.existsByPet(pet)) {
            throw new RescueFieldException(HttpStatus.CONFLICT,
                    Map.of("petId", pet.getName() + " is already registered as a blood donor"));
        }
        if (donors.countByOwner(user) >= MAX_PER_OWNER) {
            throw new ApiException(HttpStatus.CONFLICT, "You can register at most " + MAX_PER_OWNER + " donor pets");
        }
        BloodDonorProfile d = new BloodDonorProfile();
        d.setPet(pet);
        d.setOwner(user);
        d.setSpecies(species);
        apply(d, type, req);
        try {
            d = donors.saveAndFlush(d);
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT, pet.getName() + " is already registered as a blood donor");
        }
        return toView(d, today());
    }

    @Transactional(readOnly = true)
    public List<DonorView> mine(User user) {
        LocalDate today = today();
        return donors.findMine(user).stream().map(d -> toView(d, today)).toList();
    }

    @Transactional
    public DonorView update(User user, Long id, DonorRequest req) {
        if (req == null) {
            throw ApiException.badRequest("Request body is required");
        }
        BloodDonorProfile d = load(user, id);
        Map<String, String> problems = new LinkedHashMap<>();
        String type = checkFields(d.getSpecies(), req, problems);
        if (!problems.isEmpty()) {
            throw new RescueFieldException(problems);
        }
        apply(d, type, req);
        return toView(donors.saveAndFlush(d), today());
    }

    @Transactional
    public DonorView setAvailability(User user, Long id, AvailabilityRequest req) {
        if (req == null || req.available() == null) {
            throw new RescueFieldException("available", "Say whether the donor is available");
        }
        BloodDonorProfile d = load(user, id);
        d.setAvailable(req.available());
        return toView(donors.saveAndFlush(d), today());
    }

    /** Records a donation. The donor is not available again until the cooldown ends (computed on read). */
    @Transactional
    public DonorView markDonated(User user, Long id, DonatedRequest req) {
        LocalDate today = today();
        LocalDate date = req == null || req.date() == null ? today : req.date();
        if (date.isAfter(today)) {
            throw new RescueFieldException("date", "The donation date cannot be in the future");
        }
        BloodDonorProfile d = load(user, id);
        if (d.getLastDonationDate() == null || date.isAfter(d.getLastDonationDate())) {
            d.setLastDonationDate(date);
        }
        return toView(donors.saveAndFlush(d), today);
    }

    @Transactional
    public void delete(User user, Long id) {
        donors.delete(load(user, id));
    }

    // ---------- search ----------

    @Transactional(readOnly = true)
    public DonorPage search(User user, String speciesParam, String bloodType, String city, Double lat, Double lng,
                            Double maxDistanceKm, Boolean eligibleOnly, Integer page, Integer size) {
        Map<String, String> problems = new LinkedHashMap<>();
        BloodSpecies species = RescueSupport.parseEnum(BloodSpecies.class, speciesParam);
        if (species == null) {
            problems.put("species", "Choose dog or cat");
        }
        String needed = BloodRules.ANY;
        if (species != null && bloodType != null && !bloodType.isBlank()) {
            needed = BloodRules.normalizeNeededType(species, bloodType);
            if (needed == null) {
                problems.put("bloodType", "This blood type does not exist for " + species.name().toLowerCase());
            }
        }
        RescueSupport.checkCoordinates(lat, lng, "lat", "lng", problems);
        if (maxDistanceKm != null) {
            if (maxDistanceKm < 1 || maxDistanceKm > 500) {
                problems.put("maxDistanceKm", "Distance must be between 1 and 500 km");
            } else if (lat == null || lng == null) {
                problems.put("maxDistanceKm", "Use your location to filter by distance");
            }
        }
        if (city != null && city.trim().length() > 80) {
            problems.put("city", "City must be at most 80 characters");
        }
        PageRequest pr = RescueSupport.page(page, size, problems);
        if (!problems.isEmpty()) {
            throw new RescueFieldException(problems);
        }
        List<String> types = BloodRules.compatibleDonorTypes(species, needed);
        PageRequest candidatesPage = PageRequest.of(0, SEARCH_CANDIDATES);
        List<BloodDonorProfile> found = city == null || city.isBlank()
                ? donors.findCandidates(species, types, user.getId(), candidatesPage)
                : donors.findCandidatesInCity(species, types, user.getId(), RescueSupport.like(city), candidatesPage);
        LocalDate today = today();
        boolean crossMatch = BloodRules.needsCrossMatch(needed);
        boolean onlyEligible = Boolean.TRUE.equals(eligibleOnly);
        List<DonorCard> cards = new ArrayList<>();
        for (BloodDonorProfile d : found) {
            if (BloodRules.inCooldown(d.getSpecies(), d.getLastDonationDate(), today)) {
                continue;
            }
            EligibilityView e = eligibilityOf(d, today);
            if (onlyEligible && !e.eligible()) {
                continue;
            }
            Double distance = RescueSupport.distanceKm(lat, lng, d.getLatitude(), d.getLongitude());
            if (maxDistanceKm != null && (distance == null || distance > maxDistanceKm)) {
                continue;
            }
            cards.add(toCard(d, e, distance, crossMatch));
        }
        if (lat != null && lng != null) {
            cards.sort(Comparator.comparing(DonorCard::distanceKm, Comparator.nullsLast(Comparator.naturalOrder())));
        }
        int from = Math.min(cards.size(), pr.getPageNumber() * pr.getPageSize());
        int to = Math.min(cards.size(), from + pr.getPageSize());
        int totalPages = (cards.size() + pr.getPageSize() - 1) / pr.getPageSize();
        return new DonorPage(cards.subList(from, to), pr.getPageNumber(), pr.getPageSize(), cards.size(), totalPages,
                crossMatch);
    }

    // ---------- helpers ----------

    // ===== IMPORTANT: ownership check, returns 404 for other users =====
    private BloodDonorProfile load(User user, Long id) {
        return donors.findByIdAndOwner(id, user).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
    }

    /** Checks every field except the pet and returns the normalized blood type. */
    private String checkFields(BloodSpecies species, DonorRequest req, Map<String, String> problems) {
        String type = null;
        if (req.bloodType() == null || req.bloodType().isBlank()) {
            problems.put("bloodType", "Choose a blood type (or Unknown)");
        } else if (species != null) {
            type = BloodRules.normalizeDonorType(species, req.bloodType());
            if (type == null) {
                problems.put("bloodType", species == BloodSpecies.DOG
                        ? "Dog blood type must be DEA 1.1 positive, DEA 1.1 negative or unknown"
                        : "Cat blood type must be A, B, AB or unknown");
            }
        }
        if (req.weightKg() == null) {
            problems.put("weightKg", "Weight is required");
        } else if (req.weightKg() < 0.5 || req.weightKg() > 150) {
            problems.put("weightKg", "Weight must be between 0.5 and 150 kg");
        }
        if (req.ageYears() == null) {
            problems.put("ageYears", "Age is required");
        } else if (req.ageYears() < 0 || req.ageYears() > 30) {
            problems.put("ageYears", "Age must be between 0 and 30 years");
        }
        if (req.lastDonationDate() != null && req.lastDonationDate().isAfter(today())) {
            problems.put("lastDonationDate", "The last donation date cannot be in the future");
        }
        String city = RescueSupport.trim(req.city());
        if (city == null) {
            problems.put("city", "City is required");
        } else if (city.length() > 80) {
            problems.put("city", "City must be at most 80 characters");
        }
        String area = RescueSupport.trim(req.area());
        if (area != null && area.length() > 80) {
            problems.put("area", "Area must be at most 80 characters");
        }
        RescueSupport.checkCoordinates(req.lat(), req.lng(), "lat", "lng", problems);
        String notes = RescueSupport.trim(req.notes());
        if (notes != null && notes.length() > 300) {
            problems.put("notes", "Notes must be at most 300 characters");
        }
        return type;
    }

    private static void apply(BloodDonorProfile d, String type, DonorRequest req) {
        d.setBloodType(type);
        d.setWeightKg(Math.round(req.weightKg() * 10.0) / 10.0);
        d.setAgeYears(req.ageYears());
        d.setVaccinationUpToDate(Boolean.TRUE.equals(req.vaccinationUpToDate()));
        d.setHealthyNoMedication(Boolean.TRUE.equals(req.healthyNoMedication()));
        d.setLastDonationDate(req.lastDonationDate());
        d.setCity(req.city().trim());
        d.setArea(RescueSupport.trim(req.area()));
        d.setLatitude(req.lat());
        d.setLongitude(req.lng());
        d.setNotes(RescueSupport.trim(req.notes()));
    }

    public static EligibilityView eligibilityOf(BloodDonorProfile d, LocalDate today) {
        BloodRules.Eligibility e = BloodRules.eligibility(d.getSpecies(), d.getWeightKg(), d.getAgeYears(),
                d.isVaccinationUpToDate(), d.isHealthyNoMedication(), d.getLastDonationDate(), today);
        return new EligibilityView(e.eligible(), e.reasons(), e.nextEligibleDate());
    }

    public static boolean availableNow(BloodDonorProfile d, LocalDate today) {
        return d.isAvailable() && !BloodRules.inCooldown(d.getSpecies(), d.getLastDonationDate(), today);
    }

    public static DonorView toView(BloodDonorProfile d, LocalDate today) {
        Pet p = d.getPet();
        return new DonorView(d.getId(), p.getId(), p.getName(), UploadUrls.current(p.getPhotoUrl()), d.getSpecies(),
                d.getBloodType(), d.getWeightKg(), d.getAgeYears(), d.isVaccinationUpToDate(),
                d.isHealthyNoMedication(), d.getLastDonationDate(), d.getCity(), d.getArea(), d.getLatitude(),
                d.getLongitude(), d.isAvailable(), availableNow(d, today), d.getNotes(), eligibilityOf(d, today),
                d.getCreatedAt());
    }

    private static DonorCard toCard(BloodDonorProfile d, EligibilityView e, Double distance, boolean crossMatch) {
        Pet p = d.getPet();
        return new DonorCard(d.getId(), p.getName(), UploadUrls.current(p.getPhotoUrl()), d.getSpecies(),
                d.getBloodType(), d.getWeightKg(), d.getAgeYears(), d.getCity(), d.getArea(),
                RescueSupport.round2(d.getLatitude()), RescueSupport.round2(d.getLongitude()), distance, e,
                crossMatch || BloodRules.UNKNOWN.equals(d.getBloodType()), RescueSupport.firstName(d.getOwner()));
    }
}
