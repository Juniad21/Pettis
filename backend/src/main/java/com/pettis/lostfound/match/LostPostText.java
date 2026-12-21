// Reads traits and an approximate area out of the text of a report.
// Feature: Lost and Found, Pet Face Match.
package com.pettis.lostfound.match;

import com.pettis.lostfound.match.PetTraits.Coat;
import com.pettis.lostfound.match.PetTraits.Color;
import com.pettis.lostfound.match.PetTraits.EarType;
import com.pettis.lostfound.match.PetTraits.Pattern;
import com.pettis.lostfound.match.PetTraits.Size;
import com.pettis.lostfound.match.PetTraits.Species;
import com.pettis.lostfound.model.PetReport;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Plain keyword lookups, used when the AI cannot look at a photo. Nothing here calls anything. */
final class LostPostText {
    private LostPostText() {}

    /** Between "sure" and "a guess", so a match on text alone is not punished like a bad photo. */
    static final double TEXT_CONFIDENCE = 0.5;

    private static final Map<String, Species> SPECIES = Map.ofEntries(
            Map.entry("dog", Species.DOG), Map.entry("puppy", Species.DOG),
            Map.entry("cat", Species.CAT), Map.entry("kitten", Species.CAT),
            Map.entry("rabbit", Species.RABBIT), Map.entry("bunny", Species.RABBIT),
            Map.entry("bird", Species.BIRD), Map.entry("parrot", Species.BIRD), Map.entry("parakeet", Species.BIRD),
            Map.entry("budgie", Species.BIRD), Map.entry("pigeon", Species.BIRD));

    private static final Map<String, Color> COLORS = Map.ofEntries(
            Map.entry("black", Color.BLACK), Map.entry("white", Color.WHITE), Map.entry("brown", Color.BROWN),
            Map.entry("chocolate", Color.BROWN), Map.entry("tan", Color.TAN), Map.entry("fawn", Color.TAN),
            Map.entry("beige", Color.TAN), Map.entry("cream", Color.CREAM), Map.entry("gold", Color.GOLD),
            Map.entry("golden", Color.GOLD), Map.entry("blonde", Color.GOLD), Map.entry("orange", Color.ORANGE),
            Map.entry("ginger", Color.ORANGE), Map.entry("grey", Color.GREY), Map.entry("gray", Color.GREY),
            Map.entry("blue", Color.BLUE), Map.entry("red", Color.RED), Map.entry("silver", Color.SILVER),
            Map.entry("mixed", Color.MIXED), Map.entry("calico", Color.MIXED), Map.entry("tricolor", Color.MIXED),
            Map.entry("tricolour", Color.MIXED), Map.entry("green", Color.MIXED), Map.entry("yellow", Color.MIXED));

    private static final Map<String, Pattern> PATTERNS = Map.ofEntries(
            Map.entry("tabby", Pattern.TABBY), Map.entry("spotted", Pattern.SPOTTED),
            Map.entry("spots", Pattern.SPOTTED), Map.entry("patch", Pattern.PATCHED),
            Map.entry("patches", Pattern.PATCHED), Map.entry("patched", Pattern.PATCHED),
            Map.entry("brindle", Pattern.BRINDLE), Map.entry("tuxedo", Pattern.TUXEDO),
            Map.entry("striped", Pattern.STRIPED), Map.entry("stripes", Pattern.STRIPED));

    /** "House 12", "Road no. 5", "Flat B3": the parts of an address that point at one door or street. */
    private static final java.util.regex.Pattern EXACT = java.util.regex.Pattern.compile(
            "(?i)\\b(house|flat|apt|apartment|holding|plot|floor|level|building|road|rd|street|lane|block)\\b\\.?"
                    + "\\s*(no\\b\\.?|number\\b|#)?\\s*[:#-]?\\s*[a-z]?\\d[\\w/-]*");

    static Species species(String text) {
        return words(text).stream().map(SPECIES::get).filter(Objects::nonNull).findFirst().orElse(Species.OTHER);
    }

    static PetTraits traits(PetReport post) {
        String text = (post.getColor() + " " + orEmpty(post.getDescription()) + " "
                + orEmpty(post.getDistinguishingMarks())).toLowerCase(Locale.ROOT);
        Set<String> words = words(text);
        // Colours only from the colour field: "red collar" in the description says nothing about the pet
        List<Color> colors = words(post.getColor()).stream().map(COLORS::get).filter(Objects::nonNull).toList();
        Pattern pattern = words.stream().map(PATTERNS::get).filter(Objects::nonNull).findFirst().orElse(Pattern.OTHER);
        Size size = post.getSizeLabel() == null ? null : Size.valueOf(post.getSizeLabel().name());
        Coat coat = null;
        if (words.contains("fluffy") || text.matches("(?s).*\\blong[- ]?(hair|coat|fur).*")) {
            coat = Coat.LONG;
        } else if (text.matches("(?s).*\\bshort[- ]?(hair|coat|fur).*")) {
            coat = Coat.SHORT;
        }
        EarType ears = EarType.UNKNOWN;
        if (words.contains("floppy")) {
            ears = EarType.FLOPPY;
        } else if (text.matches("(?s).*\\b(upright|pointed|pointy) ears.*")) {
            ears = EarType.UPRIGHT;
        }
        return new PetTraits(species(post.getSpecies()), post.getBreed(), colors, pattern, size, coat, ears,
                words.contains("collar"), post.getDistinguishingMarks(), TEXT_CONFIDENCE);
    }

    /** "House 4, Uttara Sector 4, Road 12, Dhaka" becomes "Uttara Sector 4, Dhaka". */
    static String approxArea(String location) {
        List<String> parts = new ArrayList<>();
        for (String part : EXACT.matcher(orEmpty(location)).replaceAll(" ").split(",")) {
            String p = part.trim().replaceAll("^\\d[\\w/-]*\\s*", "").replaceAll("\\s+", " ");
            if (!p.isBlank()) {
                parts.add(p);
            }
        }
        if (parts.isEmpty()) {
            return "Not given";
        }
        String first = parts.get(0);
        String last = parts.get(parts.size() - 1);
        return PetTraits.clean(first.equals(last) ? first : first + ", " + last, 100);
    }

    /** Lower-case words, in order, without repeats. */
    static Set<String> words(String text) {
        Set<String> out = new LinkedHashSet<>();
        Arrays.stream(orEmpty(text).toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")).filter(w -> !w.isBlank())
                .forEach(out::add);
        return out;
    }

    private static String orEmpty(String s) {
        return s == null ? "" : s;
    }
}
