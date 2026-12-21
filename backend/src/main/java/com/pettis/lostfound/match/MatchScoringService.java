// The score between two pets, with the reasons.
// Feature: Lost and Found, Pet Face Match.
package com.pettis.lostfound.match;

import com.pettis.lostfound.match.PetTraits.Color;
import com.pettis.lostfound.match.PetTraits.EarType;
import com.pettis.lostfound.match.PetTraits.Pattern;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** Pure arithmetic: no database, no clock, no AI. The same two pets always get the same score. */
@Service
public class MatchScoringService {

    /** Anything lower is not shown. */
    public static final int CUTOFF = 25;

    // Weights, together 100
    static final int W_COLORS = 35;
    static final int W_PATTERN = 15;
    static final int W_SIZE = 10;
    static final int W_COAT = 10;
    static final int W_EARS = 5;
    static final int W_BREED = 10;
    static final int W_MARKS = 5;
    static final int W_DISTANCE = 10;

    static final double LOW_CONFIDENCE = 0.4;
    static final double LOW_CONFIDENCE_FACTOR = 0.8;

    /** Words that say nothing about the breed or the marks. */
    private static final Set<String> NOISE = Set.of("mix", "mixed", "breed", "unknown", "not", "sure", "local", "deshi",
            "a", "an", "the", "and", "with", "on", "in", "of", "no", "none", "its", "his", "her", "has", "one");

    public record MatchScore(int score, MatchLabel label, List<String> reasons) {
        public boolean isMatch() {
            return score >= CUTOFF;
        }
    }

    // ===== IMPORTANT: scoring, how much a found pet looks like a lost one =====
    /** Empty when the species differ. distanceKm is null when one side has no position. */
    public Optional<MatchScore> score(PetTraits found, PetTraits lost, Double distanceKm) {
        if (found.species() != lost.species()) {
            return Optional.empty();
        }
        double points = 0;
        List<String> reasons = new ArrayList<>();

        Set<Color> sharedColors = shared(found.colors(), lost.colors());
        if (!sharedColors.isEmpty()) {
            Set<Color> allColors = new HashSet<>(found.colors());
            allColors.addAll(lost.colors());
            points += (double) W_COLORS * sharedColors.size() / allColors.size();
            reasons.add((sharedColors.size() == allColors.size() ? "Same colours: " : "Shared colours: ")
                    + sharedColors.stream().map(MatchScoringService::lower).collect(Collectors.joining(", ")));
        }
        if (found.pattern() == lost.pattern() && found.pattern() != Pattern.OTHER) {
            points += W_PATTERN;
            reasons.add("Same pattern: " + lower(found.pattern()));
        }
        if (found.size() != null && found.size() == lost.size()) {
            points += W_SIZE;
            reasons.add("Same size: " + lower(found.size()));
        }
        if (found.coat() != null && found.coat() == lost.coat()) {
            points += W_COAT;
            reasons.add("Same coat length: " + lower(found.coat()));
        }
        if (found.earType() == lost.earType() && found.earType() != EarType.UNKNOWN) {
            points += W_EARS;
            reasons.add("Same ears: " + lower(found.earType()));
        }

        Set<String> breedA = usefulWords(found.breedGuess());
        Set<String> breedB = usefulWords(lost.breedGuess());
        Set<String> sharedBreed = shared(breedA, breedB);
        if (!sharedBreed.isEmpty()) {
            points += (double) W_BREED * sharedBreed.size() / Math.min(breedA.size(), breedB.size());
            reasons.add("Similar breed: " + String.join(" ", sharedBreed));
        }
        Set<String> sharedMarks = shared(usefulWords(found.marks()), usefulWords(lost.marks()));
        if (!sharedMarks.isEmpty()) {
            points += W_MARKS * Math.min(1, sharedMarks.size() / 2.0); // two shared words give full points
            reasons.add("Shared marks: " + sharedMarks.stream().limit(5).collect(Collectors.joining(", ")));
        }
        if (distanceKm != null && distanceKm <= 10) {
            boolean close = distanceKm <= 2;
            points += close ? W_DISTANCE : W_DISTANCE / 2.0;
            reasons.add("Found within " + (close ? 2 : 10) + " km of where it was last seen");
        }

        if (found.confidence() < LOW_CONFIDENCE || lost.confidence() < LOW_CONFIDENCE) {
            points *= LOW_CONFIDENCE_FACTOR;
        }
        int score = (int) Math.round(Math.max(0, Math.min(100, points)));
        return Optional.of(new MatchScore(score, MatchLabel.of(score), List.copyOf(reasons)));
    }

    private static Set<String> usefulWords(String text) {
        Set<String> out = LostPostText.words(text);
        out.removeAll(NOISE);
        return out;
    }

    private static <T> Set<T> shared(Collection<T> a, Collection<T> b) {
        Set<T> out = new LinkedHashSet<>(a);
        out.retainAll(b);
        return out;
    }

    private static String lower(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }
}
