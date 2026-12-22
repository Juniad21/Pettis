// Adds the starter questions and challenges.
// Feature: Games and Challenges.
package com.pettis.play.service;

import com.pettis.play.model.Challenge;
import com.pettis.play.model.ChallengeKind;
import com.pettis.play.model.TriviaCategory;
import com.pettis.play.model.TriviaDifficulty;
import com.pettis.play.model.TriviaQuestion;
import com.pettis.play.repository.ChallengeRepository;
import com.pettis.play.repository.TriviaQuestionRepository;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Starter trivia questions and challenges for Play & Challenges (Module 3, Moune). Each table is filled only when it is
 * empty and app.catalog.seed is true (the default), so it is idempotent. The questions are widely accepted, general
 * pet-care facts written for Pettis; they avoid medicine doses and anything uncertain. A failure is logged and never
 * stops the app.
 */
@Component
public class PlaySeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(PlaySeeder.class);

    record Q(TriviaCategory category, TriviaDifficulty difficulty, String text, String a, String b, String c,
             String d, int correct, String explanation) {}

    record C(String title, String description, ChallengeKind kind, int target, int points, boolean photo) {}

    private static final TriviaCategory CARE = TriviaCategory.PET_CARE;
    private static final TriviaCategory FOOD = TriviaCategory.NUTRITION;
    private static final TriviaCategory BEHAVIOUR = TriviaCategory.BEHAVIOUR;
    private static final TriviaCategory SAFETY = TriviaCategory.SAFETY;
    private static final TriviaCategory GENERAL = TriviaCategory.GENERAL;
    private static final TriviaDifficulty EASY = TriviaDifficulty.EASY;
    private static final TriviaDifficulty MEDIUM = TriviaDifficulty.MEDIUM;
    private static final TriviaDifficulty HARD = TriviaDifficulty.HARD;

    static final List<Q> QUESTIONS = List.of(
            // ----- pet care -----
            new Q(CARE, EASY, "How often should a healthy adult dog or cat usually see the vet for a check-up?",
                    "Only when it gets sick", "At least once a year", "Once every five years", "Never, if it eats well",
                    1, "A yearly check-up helps the vet spot problems early. Puppies, kittens and older pets often need visits more often."),
            new Q(CARE, EASY, "What should a pet always be able to reach at home?",
                    "Fresh, clean water", "A bowl of milk", "Sugary treats", "A television",
                    0, "Pets need fresh, clean water every day. Change it often and keep the bowl clean."),
            new Q(CARE, EASY, "Why are vaccinations important for pets?",
                    "They make fur shinier", "They protect against serious infectious diseases",
                    "They replace the need for food", "They help pets learn tricks",
                    1, "Vaccines train the immune system to fight dangerous diseases. Your vet will suggest a schedule for your pet."),
            new Q(CARE, EASY, "What is the main benefit of microchipping a pet?",
                    "It tracks the pet by GPS", "It helps a lost pet be returned to its owner",
                    "It keeps fleas away", "It makes the pet calmer",
                    1, "A vet or shelter can scan the chip to find the owner's details. Keep your contact details up to date."),
            new Q(CARE, MEDIUM, "Why should a dog's nails be trimmed regularly?",
                    "Long nails can be painful and change how a dog walks", "Short nails help dogs see better",
                    "Trimming makes dogs grow faster", "Nails stop growing after trimming",
                    0, "Overgrown nails can split, curl into the paw pads and make walking uncomfortable."),
            new Q(CARE, EASY, "How often should a cat's litter box be scooped?",
                    "Once a month", "Only when it smells", "At least once a day", "Never, cats clean it themselves",
                    2, "Cats like a clean toilet. Scooping daily keeps them using the box and helps you notice health changes."),
            new Q(CARE, EASY, "Why is regular brushing good for many pets?",
                    "It removes loose hair and helps prevent mats", "It makes pets grow more fur",
                    "It replaces bathing completely", "It stops pets from shedding forever",
                    0, "Brushing removes loose hair, spreads natural oils and lets you check the skin for lumps or parasites."),
            new Q(CARE, MEDIUM, "What is the best way to protect a dog or cat from fleas and ticks?",
                    "Only bathe it once a year", "Use regular parasite prevention recommended by a vet",
                    "Feed it garlic", "Keep it in the sun all day",
                    1, "Vets recommend regular preventive treatments suited to your pet's species, age and weight."),
            new Q(CARE, MEDIUM, "Which toothpaste should you use to brush a dog's teeth?",
                    "Regular human toothpaste", "Baking soda and salt", "Toothpaste made for pets", "No toothpaste is ever needed",
                    2, "Human toothpaste is not meant to be swallowed and some contain ingredients harmful to dogs. Use pet toothpaste."),
            new Q(CARE, MEDIUM, "Which of these is a common benefit of spaying or neutering a pet?",
                    "It prevents unplanned litters", "It makes pets need less water",
                    "It stops pets from ever getting sick", "It makes fur change colour",
                    0, "Spaying and neutering prevents unplanned litters and can lower the risk of some health problems. Ask your vet about timing."),

            // ----- nutrition -----
            new Q(FOOD, EASY, "Which of these foods is toxic to dogs?",
                    "Chocolate", "Plain cooked carrot", "Plain cooked chicken", "Apple slices without seeds",
                    0, "Chocolate contains theobromine, which dogs cannot process well. Dark and baking chocolate are the most dangerous."),
            new Q(FOOD, MEDIUM, "Why should dogs never be given grapes or raisins?",
                    "They stain the teeth", "They can cause kidney failure", "They make dogs too energetic", "They are too sweet to taste",
                    1, "Even small amounts of grapes or raisins can cause serious kidney damage in some dogs."),
            new Q(FOOD, MEDIUM, "Why are onions and garlic unsafe for dogs and cats?",
                    "They can damage red blood cells", "They make the breath smell", "They are too crunchy", "They are only unsafe when raw",
                    0, "Onions, garlic, leeks and chives, raw or cooked, can damage red blood cells and cause anaemia."),
            new Q(FOOD, HARD, "Xylitol, which can be dangerous to dogs, is most often found in which product?",
                    "Plain rice", "Sugar-free gum and some sugar-free sweets", "Fresh cucumber", "Unsalted pumpkin",
                    1, "Xylitol is a sweetener that can cause a sudden drop in a dog's blood sugar and liver damage."),
            new Q(FOOD, MEDIUM, "Is cow's milk a good everyday drink for adult cats?",
                    "Yes, it is their best drink", "No, many adult cats cannot digest lactose well",
                    "Only if it is chocolate milk", "Yes, it replaces water",
                    1, "Many adult cats are lactose intolerant and milk can upset their stomach. Water is the drink they need."),
            new Q(FOOD, HARD, "Why should a cat not live on dog food?",
                    "Dog food is too small for cats", "It lacks enough of nutrients cats need, such as taurine",
                    "Dog food has too much water", "Cats cannot smell dog food",
                    1, "Cats are obligate carnivores and need nutrients such as taurine in the right amounts. Dog food is not made for that."),
            new Q(FOOD, MEDIUM, "What should make up most of a pet rabbit's diet?",
                    "Carrots", "Good quality hay", "Bread", "Fruit",
                    1, "Hay keeps a rabbit's gut moving and wears down its constantly growing teeth. Carrots and fruit are only small treats."),
            new Q(FOOD, EASY, "What can happen when a pet is regularly given more food than it needs?",
                    "It becomes overweight, which can cause joint and health problems", "It learns new tricks faster",
                    "Nothing at all", "Its fur turns white",
                    0, "Extra weight puts strain on joints and raises the risk of problems such as diabetes. Measure meals and limit treats."),
            new Q(FOOD, MEDIUM, "Why should dogs not be given cooked bones?",
                    "Cooked bones taste bad", "Cooked bones can splinter and injure the mouth or gut",
                    "Cooked bones make teeth too strong", "Dogs are allergic to calcium",
                    1, "Cooking makes bones brittle, so they can break into sharp pieces that cause choking or internal injury."),
            new Q(FOOD, HARD, "Which of these nuts is known to be toxic to dogs?",
                    "Macadamia nuts", "Plain unsalted peanuts in small amounts", "Coconut flesh", "None, all nuts are safe",
                    0, "Macadamia nuts can cause weakness, shaking and fever in dogs. Keep them, and foods containing them, out of reach."),
            new Q(FOOD, EASY, "Which drink should pets never be given?",
                    "Fresh water", "Coffee or alcohol", "Water from a clean fountain", "Cool water on a hot day",
                    1, "Caffeine and alcohol are toxic to pets, even in small amounts."),

            // ----- behaviour -----
            new Q(BEHAVIOUR, MEDIUM, "Does a wagging tail always mean a dog is happy?",
                    "Yes, always", "No, it can show many feelings, so read the whole body",
                    "Only when the dog is lying down", "Dogs only wag when hungry",
                    1, "A wag can mean excitement, uncertainty or even tension. Look at ears, posture and face too."),
            new Q(BEHAVIOUR, MEDIUM, "Cats usually purr when content. What else is true about purring?",
                    "Cats can also purr when stressed or unwell", "Only kittens purr",
                    "Purring means a cat is about to attack", "Cats purr only when they are hungry",
                    0, "Purring is often a sign of contentment, but cats may also purr to soothe themselves when they are anxious or in pain."),
            new Q(BEHAVIOUR, EASY, "What is the most recommended way to train a pet?",
                    "Rewarding good behaviour with treats and praise", "Shouting when it makes a mistake",
                    "Ignoring it completely", "Training only once a year",
                    0, "Positive reinforcement builds trust and teaches pets what to do. Punishment can cause fear."),
            new Q(BEHAVIOUR, EASY, "Why do cats scratch things?",
                    "To keep their claws healthy and mark their space", "Because they are always angry",
                    "To sharpen their teeth", "Only because they are bored of food",
                    0, "Scratching is natural. Give cats a sturdy scratching post so they leave the furniture alone."),
            new Q(BEHAVIOUR, MEDIUM, "When a relaxed cat gives you a slow blink, what does it usually mean?",
                    "It is about to sleep forever", "It feels relaxed and trusts you", "It wants you to leave", "It has something in its eye",
                    1, "A slow blink is a friendly signal. You can slowly blink back."),
            new Q(BEHAVIOUR, EASY, "How long should training sessions for a young puppy usually be?",
                    "Short, a few minutes at a time", "At least three hours", "One full day each week", "Puppies cannot be trained",
                    0, "Puppies have short attention spans. Several short, fun sessions work better than one long one."),
            new Q(BEHAVIOUR, HARD, "When is socialisation most important for puppies?",
                    "In the first few months of life", "Only after they turn five", "Never, dogs socialise themselves", "Only in old age",
                    0, "Gentle, positive experiences with people, places and other animals early in life help puppies grow into confident dogs."),
            new Q(BEHAVIOUR, EASY, "How does daily exercise help most dogs?",
                    "It reduces boredom and unwanted behaviour", "It makes them need no food",
                    "It stops them from sleeping", "It has no effect",
                    0, "Walks and play burn energy and give mental stimulation, which helps prevent chewing and barking from boredom."),
            new Q(BEHAVIOUR, MEDIUM, "Why do many cats knead soft blankets with their paws?",
                    "It is a comforting habit that starts in kittenhood", "They are trying to dig a tunnel",
                    "They are angry at the blanket", "They are cold",
                    0, "Kittens knead while nursing, and many adult cats keep the habit when they feel safe and content."),

            // ----- safety -----
            new Q(SAFETY, EASY, "Is it safe to leave a dog in a parked car on a warm day with the windows slightly open?",
                    "Yes, if the windows are open a little", "No, a car can heat up dangerously fast",
                    "Yes, for up to an hour", "Only if the dog is asleep",
                    1, "The inside of a car can become dangerously hot within minutes, even with the windows cracked."),
            new Q(SAFETY, HARD, "Which flowers are especially dangerous to cats, even in small amounts?",
                    "Lilies", "Sunflowers", "Roses", "Marigolds",
                    0, "Lilies can cause kidney failure in cats. Even pollen or water from the vase can be harmful."),
            new Q(SAFETY, MEDIUM, "Which signs can mean a dog is overheating?",
                    "Heavy panting, drooling and weakness", "Calm sleeping in the shade",
                    "Asking for a walk", "Shiny fur",
                    0, "Overheating is an emergency. Move the dog somewhere cool, offer water and contact a vet."),
            new Q(SAFETY, EASY, "If you think your pet has eaten something poisonous, what should you do first?",
                    "Wait a few days to see", "Contact a vet straight away", "Give it milk", "Make it run around",
                    1, "Call a vet immediately. Do not try home remedies unless a vet tells you to."),
            new Q(SAFETY, MEDIUM, "Is it safe to give a pet human painkillers?",
                    "Yes, any kind", "No, many human medicines are toxic to pets; ask a vet first",
                    "Yes, if crushed into food", "Only to cats",
                    1, "Several common human painkillers are poisonous to dogs and cats. Only give medicine your vet prescribes."),
            new Q(SAFETY, EASY, "What should a pet's ID tag show?",
                    "The owner's contact details", "The pet's favourite food", "Nothing, tags are decoration", "The vet's opening hours only",
                    0, "A tag with your phone number helps whoever finds your pet reach you quickly."),
            new Q(SAFETY, MEDIUM, "A simple way to check if pavement is too hot for a dog's paws is to:",
                    "Hold the back of your hand on it for a few seconds", "Check the colour of the sky",
                    "Ask the dog to sit", "Walk faster",
                    0, "If it is too hot for your hand, it is too hot for paws. Walk in the cooler morning or evening."),
            new Q(SAFETY, EASY, "How can you help a pet stay calm during loud fireworks?",
                    "Give it a quiet, safe space indoors", "Take it to watch the show",
                    "Leave it tied up outside", "Shout to cover the noise",
                    0, "Keep pets inside with doors and windows closed, and offer a cosy hiding place."),
            new Q(SAFETY, HARD, "Why is car antifreeze so dangerous to pets?",
                    "It tastes sweet and is highly toxic", "It is too cold to drink",
                    "It is only dangerous to fish", "It makes fur sticky",
                    0, "Antifreeze can taste sweet to animals and even a small amount can be fatal. Wipe up spills and store it safely."),
            new Q(SAFETY, MEDIUM, "What is the safest way for a dog to travel in a car?",
                    "Loose on the driver's lap", "Secured in a crate or with a car harness",
                    "With its head out of the window", "In the boot of a sedan",
                    1, "A crate or harness protects your pet and stops it from distracting the driver."),

            // ----- general -----
            new Q(GENERAL, HARD, "How many teeth does an adult dog usually have?",
                    "20", "28", "42", "50",
                    2, "Adult dogs usually have 42 teeth. Puppies have 28 baby teeth."),
            new Q(GENERAL, HARD, "How many teeth does an adult cat usually have?",
                    "30", "42", "18", "52",
                    0, "Adult cats usually have 30 teeth. Kittens have 26 baby teeth."),
            new Q(GENERAL, EASY, "Compared with people, a dog's sense of smell is:",
                    "Much weaker", "About the same", "Much stronger", "Only good at night",
                    2, "Dogs have far more scent receptors than people, which is why they are used to find people and objects."),
            new Q(GENERAL, MEDIUM, "What is a group of kittens born together called?",
                    "A kindle or a litter", "A flock", "A herd", "A pack",
                    0, "A group of kittens can be called a kindle, and kittens born together are a litter."),
            new Q(GENERAL, MEDIUM, "How do dogs mainly cool themselves down?",
                    "By sweating all over like people", "By panting and through their paw pads",
                    "By growing more fur", "By sleeping in the sun",
                    1, "Dogs pant to release heat and have sweat glands mainly in their paw pads.")
    );

    static final List<C> CHALLENGES = List.of(
            new C("Walk your pet for 20 minutes", "A 20-minute walk or active play session for your pet.",
                    ChallengeKind.DAILY, 1, 10, false),
            new C("Fresh water check", "Wash the water bowl and refill it with fresh, clean water.",
                    ChallengeKind.DAILY, 1, 5, false),
            new C("Brush your pet's coat", "A gentle brushing session. Check the skin for anything unusual.",
                    ChallengeKind.DAILY, 1, 10, false),
            new C("Practise one new trick", "Spend five minutes teaching a new trick with treats and praise.",
                    ChallengeKind.DAILY, 1, 15, false),
            new C("Ten minutes of play", "Play together with a toy your pet loves.",
                    ChallengeKind.DAILY, 1, 10, false),
            new C("Photo with your pet's favourite toy", "Snap a photo of your pet with its favourite toy.",
                    ChallengeKind.DAILY, 1, 15, true),
            new C("Paw and ear check", "Look over paws, nails and ears for dirt, redness or anything new.",
                    ChallengeKind.DAILY, 1, 10, false),
            new C("Five walks this week", "Walk or actively play with your pet on five days this week.",
                    ChallengeKind.WEEKLY, 5, 40, false),
            new C("Grooming routine", "Groom your pet on three days this week.",
                    ChallengeKind.WEEKLY, 3, 30, false),
            new C("Training week", "Practise training on four days this week.",
                    ChallengeKind.WEEKLY, 4, 40, false),
            new C("Clean the bed or litter area", "Wash your pet's bedding or give the litter area a full clean.",
                    ChallengeKind.WEEKLY, 1, 20, false),
            new C("Weekly photo diary", "Share three photos of your pet's week.",
                    ChallengeKind.WEEKLY, 3, 35, true),
            new C("Try a new enrichment game", "Hide treats, try a puzzle feeder or build a cardboard maze, twice this week.",
                    ChallengeKind.WEEKLY, 2, 25, false)
    );

    private final TriviaQuestionRepository questions;
    private final ChallengeRepository challenges;
    private final TransactionTemplate tx;
    private final boolean enabled;

    public PlaySeeder(TriviaQuestionRepository questions, ChallengeRepository challenges,
                      PlatformTransactionManager txManager, @Value("${app.catalog.seed:true}") boolean enabled) {
        this.questions = questions;
        this.challenges = challenges;
        this.tx = new TransactionTemplate(txManager);
        this.enabled = enabled;
    }

    @Override
    public void run(String... args) {
        if (!enabled) {
            return;
        }
        try {
            tx.executeWithoutResult(status -> {
                if (questions.count() == 0) {
                    questions.saveAll(QUESTIONS.stream().map(PlaySeeder::toQuestion).toList());
                    log.info("Seeded {} trivia questions", QUESTIONS.size());
                }
            });
            tx.executeWithoutResult(status -> {
                if (challenges.count() == 0) {
                    challenges.saveAll(CHALLENGES.stream().map(PlaySeeder::toChallenge).toList());
                    log.info("Seeded {} challenges", CHALLENGES.size());
                }
            });
        } catch (Exception e) {
            log.warn("Play & Challenges seed skipped: {}", e.getMessage());
        }
    }

    private static TriviaQuestion toQuestion(Q q) {
        TriviaQuestion t = new TriviaQuestion();
        t.setCategory(q.category());
        t.setDifficulty(q.difficulty());
        t.setText(q.text());
        t.setOptionA(q.a());
        t.setOptionB(q.b());
        t.setOptionC(q.c());
        t.setOptionD(q.d());
        t.setCorrectIndex(q.correct());
        t.setExplanation(q.explanation());
        t.setActive(true);
        return t;
    }

    private static Challenge toChallenge(C c) {
        Challenge ch = new Challenge();
        ch.setTitle(c.title());
        ch.setDescription(c.description());
        ch.setKind(c.kind());
        // one check-in per day, so a daily challenge always needs exactly one
        ch.setTargetCount(c.kind() == ChallengeKind.DAILY ? 1 : Math.max(1, Math.min(7, c.target())));
        ch.setPoints(c.points());
        ch.setRequiresPhoto(c.photo());
        ch.setActive(true);
        return ch;
    }
}
