// Built-in tips used when the AI is off or fails.
// Feature: AI Pet Assistant.
package com.pettis.assistant.service;

import com.pettis.petid.model.Pet;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/**
 * Built-in pet-care tips used when Gemini is off or fails (Stage 5), so the assistant always answers.
 * Tips are generic and safe: no medicine doses. Emergencies always come first with "contact a vet immediately".
 */
@Service
public class OfflineTipsService {

    public static final String EMERGENCY_LINE =
            "**This sounds like an emergency: contact a vet immediately.**";

    private static final List<String> EMERGENCY_WORDS = List.of(
            "poison", "toxic", "choking", "choke", "seizure", "convulsion", "fitting", "bleeding", "blood loss",
            "collapse", "collapsed", "unconscious", "not breathing", "cannot breathe", "can't breathe",
            "cant breathe", "can not breathe", "hit by a car", "heatstroke", "heat stroke");

    /** keywords: Pattern that matches any of the topic's words (see {@link #keywords}). */
    private record Topic(String title, Pattern keywords, List<String> tips) {}

    /**
     * Whole-word keywords, so "car" does not match "care" and "hot" does not match "shot".
     * A trailing * means "word starting with" (vaccin* matches vaccine, vaccination). A plural s is allowed.
     */
    private static Pattern keywords(String... words) {
        StringBuilder sb = new StringBuilder();
        for (String w : words) {
            if (!sb.isEmpty()) {
                sb.append('|');
            }
            sb.append(w.endsWith("*")
                    ? "\\b" + Pattern.quote(w.substring(0, w.length() - 1))
                    : "\\b" + Pattern.quote(w) + "s?\\b");
        }
        return Pattern.compile(sb.toString());
    }

    private static final List<Topic> TOPICS = List.of(
            new Topic("Feeding", keywords("food", "feed*", "eat", "eating", "diet*", "meal*", "hungry", "treat*", "weight", "appetite"), List.of(
                    "Use a complete, good-quality food made for your pet's species and life stage.",
                    "Keep regular meal times and measure portions; adjust if your pet gains or loses weight.",
                    "Always keep fresh, clean water available.",
                    "Keep treats small (around 10% of daily food) and avoid chocolate, grapes, onions, garlic and xylitol.",
                    "Change foods slowly over about a week to avoid an upset stomach.")),
            new Topic("Vaccinations", keywords("vaccin*", "shot*", "rabies", "booster*", "jab*"), List.of(
                    "Follow the vaccination schedule your vet recommends for your pet's age and lifestyle.",
                    "Keep every certificate and note the next due date (the Vaccinations page can email you a reminder).",
                    "Mild tiredness for a day after a shot is common; call your vet for swelling, vomiting or breathing trouble.")),
            new Topic("Grooming", keywords("groom*", "bath*", "brush*", "shampoo*", "nail*", "fur", "coat", "shed*", "hair*"), List.of(
                    "Brush regularly to remove loose fur and spot skin problems early.",
                    "Bathe only when needed, with a pet shampoo (human shampoo can dry the skin).",
                    "Trim nails carefully, avoiding the pink quick; ask a groomer or vet to show you.",
                    "Check ears and eyes weekly for redness, smell or discharge.")),
            new Topic("Exercise", keywords("exercis*", "walk*", "play*", "active", "activity", "energy", "run*", "bored"), List.of(
                    "Give daily exercise that suits your pet's age, breed and health.",
                    "Mix walks with play and puzzle toys for mental exercise.",
                    "Avoid hard exercise right after meals and in the hottest part of the day.",
                    "Build up activity slowly if your pet is young, old or overweight.")),
            new Topic("Dental care", keywords("dental", "teeth", "tooth*", "breath", "gum*"), List.of(
                    "Brush teeth with a pet toothpaste (never human toothpaste), ideally a few times a week.",
                    "Dental chews and toys can help but do not replace brushing.",
                    "Bad breath, red gums or trouble chewing are reasons for a vet dental check.")),
            new Topic("Fleas and ticks", keywords("flea*", "tick*", "itch*", "scratch*", "parasite*", "worm*", "lice"), List.of(
                    "Use a flea, tick and worm prevention product your vet recommends for your pet's species and weight.",
                    "Never use dog products on cats; some are toxic to them.",
                    "Check the coat after outdoor walks and remove ticks carefully with a tick tool.",
                    "Wash bedding regularly and vacuum to break the flea life cycle.")),
            new Topic("Training", keywords("train*", "behav*", "bite*", "biting", "bark*", "litter*", "potty", "toilet*", "obey*", "command*", "aggress*"), List.of(
                    "Reward good behaviour right away with treats, praise or play.",
                    "Keep sessions short (5 to 10 minutes) and consistent; everyone at home should use the same words.",
                    "Never hit or shout; punishment causes fear and makes problems worse.",
                    "Sudden behaviour changes can mean pain, so ask a vet if it is new.")),
            new Topic("Travel", keywords("travel*", "trip*", "car", "flight*", "carrier*", "journey*"), List.of(
                    "Use a secure carrier or a pet seat belt in the car.",
                    "Bring food, water, a bowl, waste bags and the vaccination records.",
                    "Make sure your pet wears its Pettis Smart Pet ID tag in case it gets lost.",
                    "Never leave a pet alone in a parked car, even for a few minutes.")),
            new Topic("Hot weather", keywords("hot", "heat", "summer", "temperature*", "sun", "sunny", "warm*"), List.of(
                    "Give plenty of fresh water and shade at all times.",
                    "Walk early in the morning or in the evening; hot pavement can burn paws.",
                    "Watch for heavy panting, drooling, weakness or vomiting: move to a cool place and call a vet.",
                    "Short-nosed breeds and older pets overheat faster.")),
            new Topic("Senior pets", keywords("senior*", "old", "older", "elderly", "aging", "ageing", "arthritis", "joint*"), List.of(
                    "Book vet check-ups more often (about every 6 months) for older pets.",
                    "Use soft bedding and gentle, regular exercise to keep joints moving.",
                    "Watch for changes in appetite, thirst, weight, sleep or toilet habits and tell your vet.",
                    "A food made for senior pets can help; ask your vet before changing diets.")));

    private static final List<String> GENERAL_TIPS = List.of(
            "Feed a balanced diet and keep fresh water available.",
            "Give daily exercise and play that suit your pet's age and breed.",
            "Keep vaccinations and parasite prevention up to date.",
            "Book a yearly vet check-up (twice a year for older pets).",
            "Make sure your pet wears its Pettis Smart Pet ID tag.");

    /** A safe, generic answer chosen by keywords. selectedPet may be null. Never returns blank. */
    public String answer(String question, Pet selectedPet) {
        String q = question == null ? "" : question.toLowerCase(Locale.ROOT);
        String name = selectedPet == null || selectedPet.getName() == null || selectedPet.getName().isBlank()
                ? null : selectedPet.getName().trim();
        String forPet = name == null ? "" : " for " + name;

        StringBuilder sb = new StringBuilder();
        if (isEmergency(q)) {
            sb.append(EMERGENCY_LINE).append("\n\n");
            sb.append("- Call your vet or the nearest emergency animal clinic now")
                    .append(name == null ? "" : " and tell them about " + name).append(".\n");
            sb.append("- Keep your pet calm, warm and still; do not give food, water or human medicine.\n");
            sb.append("- Do not try to make your pet vomit unless a vet tells you to.\n");
            sb.append("- If you can, bring the packet or a photo of whatever your pet swallowed.");
            return sb.toString();
        }

        List<Topic> matched = new ArrayList<>();
        for (Topic t : TOPICS) {
            if (t.keywords().matcher(q).find()) {
                matched.add(t);
                if (matched.size() == 2) {
                    break;
                }
            }
        }

        if (matched.isEmpty()) {
            sb.append("**General pet-care tips").append(forPet).append(":**\n");
            GENERAL_TIPS.forEach(tip -> sb.append("- ").append(tip).append('\n'));
        } else {
            for (Topic t : matched) {
                sb.append("**").append(t.title()).append(" tips").append(forPet).append(":**\n");
                t.tips().forEach(tip -> sb.append("- ").append(tip).append('\n'));
                sb.append('\n');
            }
        }
        sb.append("\nFor anything specific to your pet's health, please ask your vet.");
        return sb.toString().trim();
    }

    public static boolean isEmergency(String lowerCaseQuestion) {
        return EMERGENCY_WORDS.stream().anyMatch(lowerCaseQuestion::contains);
    }
}
