// The texts of the first demo data set.
// Feature: Demo data.
package com.pettis.demo;

import com.pettis.education.model.ResourceCategory;
import com.pettis.healthrecords.model.RecordType;
import com.pettis.healthrecords.model.Severity;
import com.pettis.lostfound.model.PetReportSize;
import com.pettis.lostfound.model.PetReportType;
import com.pettis.sos.model.SosAssistanceType;
import com.pettis.sos.model.SosStatus;
import com.pettis.sos.model.SosUrgency;
import java.util.List;

/**
 * The fictional, friendly demo content used by {@link DemoDataSeeder}. Pets, posts and messages are made up; they
 * say nothing about the real people whose accounts they are attached to. No URLs, no photos, no phone numbers or
 * emails: fields that would need an outside link stay empty.
 */
final class DemoContent {

    private DemoContent() {}

    /** Shown wherever a form needs a phone number: clearly not a real number. */
    static final String DEMO_PHONE = "Demo - not shared";

    // ---------- Pets: one set per account, in file order (cycled) ----------

    record PetSeed(String name, String species, String breed, int age, String careNotes) {}

    static final List<List<PetSeed>> PET_SETS = List.of(
            List.of(new PetSeed("Bruno", "Dog", "Deshi mix", 4, "Loves evening walks. Scared of thunder."),
                    new PetSeed("Mishti", "Cat", "Deshi", 2, "Indoor cat. Allergic to chicken - fish-based food only.")),
            List.of(new PetSeed("Luna", "Cat", "Persian mix", 3, "Needs daily brushing. Very shy with guests."),
                    new PetSeed("Pakhi", "Bird", "Budgerigar", 1, "Whistles in the morning. Fresh greens daily.")),
            List.of(new PetSeed("Tiger", "Dog", "German Shepherd", 5, "Friendly but strong on the leash."),
                    new PetSeed("Snowball", "Rabbit", "Holland Lop", 2, "Unlimited hay. Keep away from wires."),
                    new PetSeed("Nemo", "Other", "Goldfish", 1, "Weekly 25% water change.")),
            List.of(new PetSeed("Kalo", "Dog", "Deshi", 6, "Rescued as a puppy. Gentle with children."),
                    new PetSeed("Mimi", "Cat", "Siamese mix", 4, "Talks a lot at dinner time.")),
            List.of(new PetSeed("Rocky", "Dog", "Labrador Retriever", 3, "Food-motivated. Watch his weight."),
                    new PetSeed("Coco", "Bird", "Cockatiel", 2, "Out-of-cage time every afternoon."),
                    new PetSeed("Tuli", "Cat", "Deshi", 1, "Playful kitten, still learning the scratching post.")),
            List.of(new PetSeed("Biscuit", "Dog", "Beagle", 2, "Follows his nose everywhere. Secure the gate."),
                    new PetSeed("Chhana", "Other", "Guinea pig", 1, "Needs vitamin C greens every day.")));

    /** Dhaka areas for scans, lost & found and SOS (approximate centres, public map knowledge). */
    record Area(String name, double lat, double lng) {}

    static final List<Area> AREAS = List.of(
            new Area("Dhanmondi", 23.7465, 90.3760),
            new Area("Gulshan", 23.7925, 90.4078),
            new Area("Mirpur", 23.8223, 90.3654),
            new Area("Uttara", 23.8759, 90.3795),
            new Area("Mohammadpur", 23.7662, 90.3589),
            new Area("Banani", 23.7937, 90.4066),
            new Area("Bashundhara", 23.8193, 90.4526));

    // ---------- Vaccinations: offsets in days from today ----------

    /** dueIn null = no next dose. reminder = a candidate for the (capped) email reminder. */
    record VaccineSeed(String name, int givenDaysAgo, Integer dueInDays, boolean reminderCandidate, String notes) {}

    static List<VaccineSeed> vaccinesFor(String species) {
        return switch (species) {
            case "Dog" -> List.of(
                    new VaccineSeed("Rabies", 300, 65, false, "Yearly booster."),
                    new VaccineSeed("DHPP", 358, 7, true, "Booster due next week."),
                    new VaccineSeed("Leptospirosis", 400, -35, false, "Overdue: book a vet visit."),
                    new VaccineSeed("Deworming", 20, 70, false, "Every three months."));
            case "Cat" -> List.of(
                    new VaccineSeed("Rabies", 200, 165, false, null),
                    new VaccineSeed("FVRCP", 355, 10, true, "Booster due soon."),
                    new VaccineSeed("Feline leukemia (FeLV)", 420, -20, false, "Overdue."));
            case "Rabbit" -> List.of(
                    new VaccineSeed("RHDV2", 330, 35, false, null),
                    new VaccineSeed("Myxomatosis", 380, -15, false, "Overdue."),
                    new VaccineSeed("Health check and deworming", 60, 30, false, null));
            case "Bird" -> List.of(
                    new VaccineSeed("Avian health check", 150, 30, false, "No routine vaccine; yearly check."),
                    new VaccineSeed("Deworming", 100, -10, false, "Overdue."),
                    new VaccineSeed("Beak and nail check", 40, null, false, null));
            default -> List.of(
                    new VaccineSeed("General health check", 90, 90, false, null),
                    new VaccineSeed("Parasite treatment", 200, -5, false, "Overdue."),
                    new VaccineSeed("Habitat inspection", 30, null, false, null));
        };
    }

    // ---------- Health records ----------

    record HealthSeed(RecordType type, String title, int daysAgo, String details, Severity severity, String diagnosis,
                      String treatment, String medication, Integer followUpInDays) {}

    static List<HealthSeed> healthFor(String species, boolean allergyPet) {
        List<HealthSeed> base = List.of(
                new HealthSeed(RecordType.VET_VISIT, "Annual check-up", 45,
                        "Routine visit. Weight stable, coat healthy, teeth need a clean soon.", null,
                        "Healthy", "Dental clean recommended", null, 12),
                new HealthSeed(RecordType.MEDICAL_HISTORY, "Ear infection (resolved)", 160,
                        "Scratching one ear for a few days. Cleared up after drops.", Severity.MILD,
                        "Mild ear infection", "Ear drops for 7 days", "Ear drops", null),
                new HealthSeed(RecordType.TREATMENT, "Skin rash follow-up", 8,
                        "Small rash on the belly after monsoon humidity. Keep the area dry.", Severity.MILD,
                        "Contact dermatitis", "Medicated wash twice a week", "Medicated shampoo", 5));
        if (!allergyPet) {
            return base;
        }
        return List.of(base.get(0), base.get(1), new HealthSeed(RecordType.ALLERGY, "Chicken protein allergy", 120,
                "Itchy skin and vomiting after chicken-based food. Symptoms stop on a fish-based diet.",
                Severity.MODERATE, "Food allergy (chicken protein)", "Avoid chicken; fish-based food only", null,
                null));
    }

    // ---------- Education (written for the demo, text only, no links) ----------

    record ResourceSeed(String title, String summary, ResourceCategory category, String species, String content) {}

    static final List<ResourceSeed> RESOURCES = List.of(
            new ResourceSeed("Keeping pets cool in Dhaka summers",
                    "Simple steps to protect dogs and cats from heat stress during hot, humid months.",
                    ResourceCategory.SAFETY, "All",
                    "Heat and humidity are hard on pets. Walk dogs early in the morning or after sunset, when the "
                            + "road is cool to the touch of your hand. Keep fresh water in two places at home and "
                            + "refill it often. Give pets a shaded, airy room and never leave them in a parked car. "
                            + "Signs of heat stress are heavy panting, drooling, weakness and bright red gums: move "
                            + "the pet somewhere cool, offer small sips of water and call a vet."),
            new ResourceSeed("Monsoon care checklist",
                    "Keep paws, ears and bedding dry and watch for ticks during the rainy season.",
                    ResourceCategory.GROOMING, "Dog",
                    "After every walk in the rain, dry your dog's paws and between the toes with a towel. Check "
                            + "ears for a bad smell or redness, which can mean an infection. Wash and dry bedding "
                            + "every week so it does not stay damp. Ticks and fleas increase in the monsoon: check "
                            + "the neck, ears and belly, and ask your vet about prevention."),
            new ResourceSeed("Introducing a new cat to your home",
                    "A calm, step-by-step plan for the first two weeks with a new cat.",
                    ResourceCategory.BEHAVIOUR, "Cat",
                    "Start with one quiet room that has food, water, a litter tray and a hiding place. Let the cat "
                            + "explore that room first. After a few days, swap bedding between rooms so other pets "
                            + "learn the new smell. Short, supervised meetings come next. Go at the cat's pace and "
                            + "reward calm behaviour with treats."),
            new ResourceSeed("Safe and unsafe foods for rabbits",
                    "Hay first, leafy greens second, treats rarely.",
                    ResourceCategory.FEEDING, "Rabbit",
                    "Most of a rabbit's diet should be good hay, available all day. Add a handful of washed leafy "
                            + "greens such as coriander, lettuce (not iceberg) or mint. Carrots and fruit are "
                            + "treats only. Never give chocolate, onion, garlic, avocado or bread. Fresh water every "
                            + "day."),
            new ResourceSeed("What to put in a pet first-aid kit",
                    "A short list of items every pet home should keep ready.",
                    ResourceCategory.FIRST_AID, "All",
                    "Keep gauze, a soft bandage roll, blunt scissors, saline for rinsing wounds, a digital "
                            + "thermometer, disposable gloves, a clean towel and a muzzle or soft cloth. Write your "
                            + "vet's number and the nearest emergency clinic on a card inside the kit. First aid "
                            + "only buys time: always follow up with a vet."));

    // ---------- AI assistant conversations (question, answer) ----------

    record ChatTurn(String question, String answer) {}

    static final List<List<ChatTurn>> ASSISTANT_CHATS = List.of(
            List.of(new ChatTurn("How often should I bathe my dog in the rainy season?",
                            "For most dogs, a bath every 3 to 4 weeks is enough, even in the monsoon. In between, "
                                    + "dry the paws and belly after walks. Bathing too often can dry the skin. If "
                                    + "you notice itching or a smell, ask your vet."),
                    new ChatTurn("He also scratches his ear a lot.",
                            "Frequent ear scratching can mean an ear infection or mites, which are common in humid "
                                    + "weather. Please do not put anything deep into the ear. A vet can check and "
                                    + "give the right drops.")),
            List.of(new ChatTurn("What is a good daily routine for a new kitten?",
                            "Kittens do well with 3 to 4 small meals a day, a clean litter tray, short play "
                                    + "sessions and plenty of sleep. Keep wires and small objects away and plan the "
                                    + "first vaccinations with your vet.")),
            List.of(new ChatTurn("Which greens are safe for my budgie?",
                            "Budgies enjoy washed spinach in small amounts, coriander, lettuce and broccoli. "
                                    + "Avoid avocado, chocolate, salty snacks and anything with caffeine. Remove "
                                    + "fresh food after a few hours.")),
            List.of(new ChatTurn("My rabbit stopped eating this morning. Should I worry?",
                            "Yes, a rabbit that stops eating needs a vet the same day: their gut can slow down "
                                    + "quickly. Offer hay and water, keep them warm and calm, and contact a vet "
                                    + "who treats rabbits."),
                    new ChatTurn("Thanks, I will call the vet now.",
                            "Good plan. Note when they last ate and pooped; the vet will ask.")));

    // ---------- Lost & Found ----------

    /** ownerPet: the index of the reporter's own pet for MISSING reports (else -1). */
    record ReportSeed(int reporter, PetReportType type, int ownerPet, String petName, String species, String breed,
                      String color, PetReportSize size, String description, String marks, int areaIndex,
                      String place, int daysAgo, boolean resolved) {}

    static final List<ReportSeed> REPORTS = List.of(
            new ReportSeed(0, PetReportType.MISSING, 0, null, null, null, "Brown with a white chest",
                    PetReportSize.MEDIUM, "Slipped his collar during an evening walk near the lake.",
                    "White patch on the chest, red collar", 0, "Dhanmondi Lake, Road 8", 2, false),
            new ReportSeed(3, PetReportType.FOUND, -1, null, "Dog", "Deshi mix", "Brown with a white chest",
                    PetReportSize.MEDIUM, "Friendly brown dog waiting near a tea stall. Safe with us for now.",
                    "Red collar, no tag", 0, "Near Dhanmondi Road 7", 1, false),
            new ReportSeed(1, PetReportType.MISSING, 0, null, null, null, "White, long hair",
                    PetReportSize.SMALL, "Indoor cat, may have slipped out of an open window.",
                    "Blue eyes, fluffy tail", 1, "Gulshan 2, Road 45", 4, false),
            new ReportSeed(4, PetReportType.FOUND, -1, null, "Cat", "Persian mix", "White, long hair",
                    PetReportSize.SMALL, "Shy white cat hiding under a parked car, now inside our building.",
                    "Blue eyes", 1, "Gulshan 2 circle", 3, false),
            new ReportSeed(5, PetReportType.FOUND, -1, null, "Bird", "Budgerigar", "Green and yellow",
                    PetReportSize.SMALL, "A tame budgie landed on our balcony.", "Ring on the left leg", 2,
                    "Mirpur 10", 6, false),
            new ReportSeed(2, PetReportType.MISSING, 1, null, null, null, "White with grey ears",
                    PetReportSize.SMALL, "Escaped from the garden. Back home now, thank you all!",
                    "Floppy ears", 3, "Uttara Sector 7", 10, true));

    record SightingSeed(int report, String finder, String message, int areaIndex, String place) {}

    static final List<SightingSeed> SIGHTINGS = List.of(
            new SightingSeed(0, "Demo neighbour", "Saw a brown dog with a red collar near the lake gate.", 0,
                    "Dhanmondi Lake gate"),
            new SightingSeed(0, "Demo shopkeeper", "A dog like this was sleeping outside my shop this morning.", 0,
                    "Dhanmondi Road 7"),
            new SightingSeed(2, "Demo guard", "A white fluffy cat crossed the road towards the park.", 1,
                    "Gulshan 2 park"));

    // ---------- SOS ----------

    record SosSeed(int owner, int pet, SosAssistanceType type, SosUrgency urgency, String description,
                   int areaIndex, String address, String landmark, SosStatus status, int helper, String offer,
                   String thanks) {}

    static final List<SosSeed> SOS = List.of(
            new SosSeed(0, 0, SosAssistanceType.INJURY_FIRST_AID, SosUrgency.HIGH,
                    "Cut on the paw from broken glass during a walk. Bleeding has slowed. Need help to reach a vet.",
                    0, "Road 8, Dhanmondi, Dhaka", "Near the lake", SosStatus.ACKNOWLEDGED, 3,
                    "I have a car and can drive you to a vet in 15 minutes.", null),
            new SosSeed(3, 0, SosAssistanceType.POISONING, SosUrgency.CRITICAL,
                    "Ate something from the street and is drooling. Looking for the nearest open emergency vet.",
                    4, "Mohammadpur, Dhaka", "Bus stand", SosStatus.OPEN, 4,
                    "There is an emergency clinic nearby, I can guide you there.", null),
            new SosSeed(4, 1, SosAssistanceType.RESCUE_OR_TRANSPORT, SosUrgency.MEDIUM,
                    "Bird flew out and is stuck on a high ledge. Need a ladder and an extra pair of hands.",
                    5, "Banani, Dhaka", "Behind the supermarket", SosStatus.OPEN, 5,
                    "I have a long ladder, coming over.", null),
            new SosSeed(5, 0, SosAssistanceType.EMERGENCY_VET, SosUrgency.HIGH,
                    "Vomiting since last night and very tired. Needed a ride to an emergency vet.",
                    3, "Uttara, Dhaka", "Sector 7 park", SosStatus.RESOLVED, 0,
                    "I can drive you right now.", "Thank you so much for the quick help, he is fine now!"));

    // ---------- Pet posts ----------

    record PostSeed(int author, int pet, String caption, String tags, int[] likers, String[][] comments) {}

    static final List<PostSeed> POSTS = List.of(
            new PostSeed(0, 0, "Morning walk done before the heat kicked in. Bruno approves!", "walks,summer",
                    new int[] {3, 4, 5}, new String[][] {{"3", "Smart timing, the roads get so hot by 10."},
                            {"4", "Kalo says hi!"}}),
            new PostSeed(3, 0, "Kalo turned six today. Six years since we found him as a tiny rescue puppy.",
                    "rescue,birthday", new int[] {0, 4, 5, 1}, new String[][] {{"0", "Happy birthday Kalo!"},
                            {"5", "Best story. Adopt, don't shop."}}),
            new PostSeed(4, 1, "Coco learned to whistle the first notes of a song. Practice pays off.",
                    "birds,training", new int[] {0, 3}, new String[][] {{"3", "Video next time please!"}}),
            new PostSeed(1, 0, "Brushing day for Luna. She tolerated it for almost five whole minutes.",
                    "grooming,cats", new int[] {0, 4}, new String[][] {{"4", "Five minutes is a win."}}),
            new PostSeed(5, 0, "Biscuit found a new favourite spot: right in front of the fan.", "summer,dogs",
                    new int[] {0, 3, 4}, new String[][] {}),
            new PostSeed(2, 1, "Snowball's hay fort is now bigger than Snowball.", "rabbits,funny",
                    new int[] {3, 5}, new String[][] {{"5", "Hay forts are serious business."}}),
            new PostSeed(0, 1, "Switched Mishti to a fish-based food and the itching has stopped. Small win!",
                    "health,cats", new int[] {3, 4, 5}, new String[][] {{"4", "So glad it helped."},
                            {"3", "Good to know, thanks for sharing."}}),
            new PostSeed(4, 2, "Tuli versus the scratching post: round three. The post is winning.",
                    "kittens,funny", new int[] {0, 5}, new String[][] {}),
            new PostSeed(3, 1, "Mimi has decided dinner is at 7:00 sharp. She reminds us at 6:45.",
                    "cats,funny", new int[] {0, 4}, new String[][] {{"0", "Cats and clocks!"}}));

    // ---------- Communities ----------

    record ThreadSeed(String title, String body, String[] replies) {}

    /** Two discussion threads per starter community (the pinned welcome thread is the third). */
    static List<ThreadSeed> threadsFor(String community) {
        return switch (community) {
            case "Dog Lovers Bangladesh" -> List.of(
                    new ThreadSeed("Best time for walks in summer?", "When do you walk your dogs when it is this hot?",
                            new String[] {"Before 7 am for us.", "After sunset, and we carry water.",
                                    "Check the pavement with your hand first!"}),
                    new ThreadSeed("Deshi dogs are the best", "Share why you love your deshi dog.",
                            new String[] {"Smart, healthy and loyal.", "Mine guards the whole street."}));
            case "Cat Corner" -> List.of(
                    new ThreadSeed("Litter that controls smell in humid weather?", "What works for you?",
                            new String[] {"Clumping bentonite, scooped twice a day.", "More trays helps too."}),
                    new ThreadSeed("Indoor enrichment ideas", "Rainy days are boring for my cat.",
                            new String[] {"Cardboard boxes never fail.", "Hide treats around the room."}));
            case "Birds and Parrots" -> List.of(
                    new ThreadSeed("Safe perches for budgies", "Natural wood or plastic?",
                            new String[] {"Natural wood of different widths is better for their feet."}),
                    new ThreadSeed("Teaching a cockatiel to step up", "Any tips?",
                            new String[] {"Millet as a reward, very short sessions.", "Patience, it took us a month."}));
            case "Rabbits and Small Pets" -> List.of(
                    new ThreadSeed("Where do you buy good hay?", "Hay quality varies a lot here.",
                            new String[] {"Ask other owners in your area, quality changes by season."}),
                    new ThreadSeed("Guinea pig vitamin C", "How do you make sure they get enough?",
                            new String[] {"Fresh bell pepper and coriander daily.", "Ask the vet before supplements."}));
            case "Aquarium Hobbyists" -> List.of(
                    new ThreadSeed("Cycling a new tank", "How long did yours take?",
                            new String[] {"About four weeks with a test kit.", "Do not rush it, the fish will thank you."}),
                    new ThreadSeed("Power cuts and filters", "What do you do during load shedding?",
                            new String[] {"A battery air pump is a lifesaver."}));
            case "Pet Health and Nutrition" -> List.of(
                    new ThreadSeed("Tick prevention in the monsoon", "What has worked for your dogs?",
                            new String[] {"Regular checks after every walk.", "Ask your vet which product suits."}),
                    new ThreadSeed("Healthy treats", "Low-calorie treat ideas?",
                            new String[] {"Small pieces of boiled pumpkin.", "Cucumber slices for my dog."}));
            case "Training Tips" -> List.of(
                    new ThreadSeed("Loose-leash walking", "My dog pulls like a train.",
                            new String[] {"Stop when he pulls, move when the leash is loose.", "Lots of treats!"}),
                    new ThreadSeed("Teaching a reliable recall", "Any tips for distracting places?",
                            new String[] {"Start indoors, then the garden, then the park."}));
            default -> List.of(
                    new ThreadSeed("First week with a rescue", "What helped your rescue settle in?",
                            new String[] {"A quiet corner just for them.", "Keep the routine very simple."}),
                    new ThreadSeed("Happy endings", "Share a rescue story that made you smile.",
                            new String[] {"Our street dog now sleeps on the sofa.", "Adopted a senior cat, best decision."}));
        };
    }

    /** Chat lines for a room: (sender index, text); a text starting with "sticker:" is a sticker key. */
    record ChatLine(int sender, String text) {}

    static List<ChatLine> chatFor(String community) {
        String topic = switch (community) {
            case "Dog Lovers Bangladesh" -> "dogs";
            case "Cat Corner" -> "cats";
            case "Birds and Parrots" -> "birds";
            case "Rabbits and Small Pets" -> "small pets";
            case "Aquarium Hobbyists" -> "fish";
            case "Pet Health and Nutrition" -> "pet health";
            case "Training Tips" -> "training";
            default -> "rescues";
        };
        return List.of(
                new ChatLine(0, "Hi everyone! Happy to have a chat room for " + topic + "."),
                new ChatLine(3, "Hello! Great idea."),
                new ChatLine(4, "sticker:happy-paws/wag"),
                new ChatLine(5, "Good evening all."),
                new ChatLine(0, "What is everyone doing this weekend?"),
                new ChatLine(3, "Vet visit on Saturday, just a check-up."),
                new ChatLine(4, "Hope it goes well!"),
                new ChatLine(5, "sticker:pet-care-tips/vet"),
                new ChatLine(1, "Hello from a new member."),
                new ChatLine(0, "Welcome! Tell us about your pets."),
                new ChatLine(1, "sticker:cat-moods/purr"),
                new ChatLine(3, "Any tips about " + topic + " in this heat?"),
                new ChatLine(4, "Fresh water in two places, and keep them in the shade."),
                new ChatLine(5, "Same here, and short walks only at midday."),
                new ChatLine(0, "Thanks, very useful."),
                new ChatLine(3, "sticker:little-friends/bunny-hop"),
                new ChatLine(4, "Shared a new thread about this, have a look."),
                new ChatLine(5, "Will do!"),
                new ChatLine(0, "Good night everyone."),
                new ChatLine(3, "sticker:happy-paws/nap"));
    }

    /** Direct conversations: (a, b, lines as sender-is-a flag + text). The last lines stay unread. */
    record DmSeed(int a, int b, String[][] lines, int unreadTail) {}

    static final List<DmSeed> DMS = List.of(
            new DmSeed(0, 3, new String[][] {{"a", "Hi! Is Kalo's vet in Mohammadpur any good?"},
                    {"b", "Yes, very patient with nervous dogs."}, {"a", "Great, thanks."},
                    {"b", "Let me know how Bruno's visit goes."}, {"b", "Also, are you coming to the park meetup?"}},
                    2),
            new DmSeed(0, 4, new String[][] {{"b", "Coco learned a new whistle!"}, {"a", "Ha, amazing."},
                    {"b", "sticker:little-friends/bird-song"}}, 1),
            new DmSeed(3, 5, new String[][] {{"a", "Thanks for the training tips in the group."},
                    {"b", "Anytime! Recall takes patience."}, {"a", "sticker:happy-paws/high-paw"}}, 0),
            new DmSeed(4, 0, new String[][] {{"a", "Did the fish food arrive?"}, {"b", "Yes, all good."},
                    {"a", "sticker:little-friends/fish-bubbles"}}, 0));

    /** Reactions on room chat messages: (line index, reactor index, emoji). */
    static final int[][] ROOM_REACTION_LINES = {{1, 0}, {6, 3}, {12, 0}, {12, 5}, {14, 4}};
    static final List<String> ROOM_REACTION_EMOJI = List.of("\uD83D\uDC4D", "\u2764\uFE0F", "\uD83D\uDC3E", "\uD83D\uDE02", "\uD83D\uDC4D");
}
