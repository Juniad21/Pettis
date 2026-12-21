// What a pet looks like, in a few fixed words.
// Feature: Lost and Found, Pet Face Match.
package com.pettis.lostfound.match;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * The visible traits of one pet. size and coat are null when nobody knows them; pattern OTHER and earType UNKNOWN
 * mean the same. The constructor cleans its input, so a PetTraits is always safe to store.
 */
public record PetTraits(Species species, String breedGuess, List<Color> colors, Pattern pattern, Size size, Coat coat,
                        EarType earType, boolean hasCollar, String marks, double confidence) {

    public enum Species { DOG, CAT, RABBIT, BIRD, OTHER }

    /** MIXED also stands for a colour that is not in this list. */
    public enum Color { BLACK, WHITE, BROWN, TAN, CREAM, GOLD, ORANGE, GREY, BLUE, RED, SILVER, MIXED }

    public enum Pattern { SOLID, TABBY, SPOTTED, PATCHED, BRINDLE, TUXEDO, STRIPED, OTHER }

    public enum Size { SMALL, MEDIUM, LARGE }

    public enum Coat { SHORT, MEDIUM, LONG }

    public enum EarType { UPRIGHT, FLOPPY, UNKNOWN }

    public static final int MAX_COLORS = 3;
    public static final int MAX_BREED = 60;
    public static final int MAX_MARKS = 150;

    public PetTraits {
        species = species == null ? Species.OTHER : species;
        breedGuess = clean(breedGuess, MAX_BREED);
        colors = colors == null ? List.of()
                : colors.stream().filter(Objects::nonNull).distinct().limit(MAX_COLORS).toList();
        pattern = pattern == null ? Pattern.OTHER : pattern;
        earType = earType == null ? EarType.UNKNOWN : earType;
        marks = clean(marks, MAX_MARKS);
        confidence = Double.isFinite(confidence) ? Math.max(0, Math.min(1, confidence)) : 0;
    }

    public PetTraits withSpecies(Species other) {
        return new PetTraits(other, breedGuess, colors, pattern, size, coat, earType, hasCollar, marks, confidence);
    }

    /** The enum value with this name in any letter case, or the fallback for anything unknown. */
    public static <E extends Enum<E>> E parse(Class<E> type, String text, E fallback) {
        if (text == null) {
            return fallback;
        }
        String name = text.trim().toUpperCase(Locale.ROOT);
        for (E value : type.getEnumConstants()) {
            if (value.name().equals(name)) {
                return value;
            }
        }
        return fallback;
    }

    /** One line, no extra spaces, at most max characters; null when nothing is left. */
    static String clean(String text, int max) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String line = text.trim().replaceAll("\\s+", " ");
        return line.length() <= max ? line : line.substring(0, max).trim();
    }
}
