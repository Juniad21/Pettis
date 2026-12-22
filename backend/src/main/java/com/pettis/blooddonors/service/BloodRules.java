// Which blood types match and who can donate.
// Feature: Blood Donors.
package com.pettis.blooddonors.service;

import com.pettis.blooddonors.model.BloodSpecies;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Blood donor eligibility guide and compatibility rules (pure, easy to unit test). These are guidelines only: final
 * screening and cross-matching are always done by a veterinarian, and the UI says so. The frontend mirrors these
 * rules in lib/rescueFormat.js for the live preview.
 */
public final class BloodRules {
    private BloodRules() {}

    public static final int MIN_AGE_YEARS = 1;
    public static final int MAX_AGE_YEARS = 8;
    public static final double DOG_MIN_WEIGHT_KG = 25;
    public static final double CAT_MIN_WEIGHT_KG = 4;
    public static final int DOG_COOLDOWN_DAYS = 56;
    public static final int CAT_COOLDOWN_DAYS = 84;

    public static final String DOG_POSITIVE = "DEA_1_1_POSITIVE";
    public static final String DOG_NEGATIVE = "DEA_1_1_NEGATIVE";
    public static final String UNKNOWN = "UNKNOWN";
    public static final String ANY = "ANY";
    public static final List<String> DOG_TYPES = List.of(DOG_POSITIVE, DOG_NEGATIVE, UNKNOWN);
    public static final List<String> CAT_TYPES = List.of("A", "B", "AB", UNKNOWN);

    public record Eligibility(boolean eligible, List<String> reasons, LocalDate nextEligibleDate) {}

    public record Compatibility(boolean compatible, boolean needsCrossMatch) {}

    /** "Dog", "puppy", "cat", "kitten" (case ignored) to DOG or CAT; null for any other species. */
    public static BloodSpecies speciesOf(String text) {
        String t = text == null ? "" : text.toLowerCase(Locale.ROOT);
        if (t.contains("dog") || t.contains("puppy")) {
            return BloodSpecies.DOG;
        }
        if (t.contains("cat") || t.contains("kitten")) {
            return BloodSpecies.CAT;
        }
        return null;
    }

    public static List<String> donorTypes(BloodSpecies species) {
        return species == BloodSpecies.CAT ? CAT_TYPES : DOG_TYPES;
    }

    public static int cooldownDays(BloodSpecies species) {
        return species == BloodSpecies.CAT ? CAT_COOLDOWN_DAYS : DOG_COOLDOWN_DAYS;
    }

    public static double minWeightKg(BloodSpecies species) {
        return species == BloodSpecies.CAT ? CAT_MIN_WEIGHT_KG : DOG_MIN_WEIGHT_KG;
    }

    /** The upper-cased type when it is valid for a donor of the species, else null. */
    public static String normalizeDonorType(BloodSpecies species, String type) {
        if (species == null || type == null) {
            return null;
        }
        String t = type.trim().toUpperCase(Locale.ROOT);
        return donorTypes(species).contains(t) ? t : null;
    }

    /** Like normalizeDonorType, plus "ANY". */
    public static String normalizeNeededType(BloodSpecies species, String type) {
        if (species == null || type == null) {
            return null;
        }
        String t = type.trim().toUpperCase(Locale.ROOT);
        return ANY.equals(t) ? ANY : normalizeDonorType(species, t);
    }

    /** True while the donation cooldown has not ended on the given day. */
    public static boolean inCooldown(BloodSpecies species, LocalDate lastDonation, LocalDate today) {
        return lastDonation != null && today.isBefore(lastDonation.plusDays(cooldownDays(species)));
    }

    // ===== IMPORTANT: scoring, decides if a pet may give blood =====
    public static Eligibility eligibility(BloodSpecies species, Double weightKg, Integer ageYears,
                                          boolean vaccinationUpToDate, boolean healthyNoMedication,
                                          LocalDate lastDonation, LocalDate today) {
        List<String> reasons = new ArrayList<>();
        String animal = species == BloodSpecies.CAT ? "Cats" : "Dogs";
        if (ageYears == null || ageYears < MIN_AGE_YEARS || ageYears > MAX_AGE_YEARS) {
            reasons.add(animal + " must be between " + MIN_AGE_YEARS + " and " + MAX_AGE_YEARS + " years old to donate.");
        }
        double min = minWeightKg(species);
        if (weightKg == null || weightKg < min) {
            reasons.add(animal + " must weigh at least " + (int) min + " kg to donate.");
        }
        if (!vaccinationUpToDate) {
            reasons.add("Vaccinations must be up to date.");
        }
        if (!healthyNoMedication) {
            reasons.add("The pet must be healthy and not taking any medication.");
        }
        LocalDate next = null;
        if (inCooldown(species, lastDonation, today)) {
            next = lastDonation.plusDays(cooldownDays(species));
            reasons.add(animal + " must wait " + cooldownDays(species) + " days between donations (next possible on "
                    + next + ").");
        }
        return new Eligibility(reasons.isEmpty(), List.copyOf(reasons), next);
    }

    // ===== IMPORTANT: scoring, decides which blood types match =====
    /**
     * Donor types a recipient can receive. DOG: DEA 1.1 negative only receives negative; positive receives positive
     * or negative. CAT: B only B, A only A, AB receives AB or A. UNKNOWN or ANY receive every type of the species
     * (and need a vet cross-match).
     */
    public static List<String> compatibleDonorTypes(BloodSpecies species, String needed) {
        String n = needed == null ? ANY : needed.trim().toUpperCase(Locale.ROOT);
        if (species == BloodSpecies.DOG) {
            return switch (n) {
                case DOG_NEGATIVE -> List.of(DOG_NEGATIVE);
                case DOG_POSITIVE -> List.of(DOG_POSITIVE, DOG_NEGATIVE);
                default -> DOG_TYPES;
            };
        }
        return switch (n) {
            case "B" -> List.of("B");
            case "A" -> List.of("A");
            case "AB" -> List.of("AB", "A");
            default -> CAT_TYPES;
        };
    }

    public static boolean needsCrossMatch(String needed) {
        String n = needed == null ? ANY : needed.trim().toUpperCase(Locale.ROOT);
        return ANY.equals(n) || UNKNOWN.equals(n);
    }

    public static Compatibility compatibility(BloodSpecies recipient, String needed, BloodSpecies donor,
                                              String donorType) {
        if (recipient == null || donor == null || recipient != donor || donorType == null) {
            return new Compatibility(false, false);
        }
        boolean ok = compatibleDonorTypes(recipient, needed).contains(donorType.trim().toUpperCase(Locale.ROOT));
        return new Compatibility(ok, ok && needsCrossMatch(needed));
    }
}
