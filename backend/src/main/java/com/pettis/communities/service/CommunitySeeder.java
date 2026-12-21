// Adds the starter communities on first start.
// Feature: Communities.
package com.pettis.communities.service;

import com.pettis.auth.model.User;
import com.pettis.communities.model.Community;
import com.pettis.communities.model.CommunityMember;
import com.pettis.communities.model.CommunityRole;
import com.pettis.communities.model.CommunityThread;
import com.pettis.communities.model.CommunityTopic;
import com.pettis.communities.repository.CommunityMemberRepository;
import com.pettis.communities.repository.CommunityRepository;
import com.pettis.communities.repository.CommunityThreadRepository;
import com.pettis.communities.repository.CommunityUserRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Creates 8 starter communities with a welcome thread each on startup (Module 2, Mashia), only when the
 * communities table is empty, so it never duplicates anything. They are created by the first existing account,
 * which becomes their OWNER (a real user, no invented members). With no users yet it silently skips and tries again
 * on the next start. A seeding problem is logged and never stops the app.
 */
@Component
public class CommunitySeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(CommunitySeeder.class);

    public record Starter(String name, CommunityTopic topic, String description, String welcomeTitle, String welcomeBody) {}

    public static final List<Starter> STARTERS = List.of(
            new Starter("Dog Lovers Bangladesh", CommunityTopic.DOGS,
                    "For dog owners across Bangladesh: deshi dogs and every breed. Share walks, food that works in "
                            + "our climate, vet recommendations by area and stories about your best friend.",
                    "Welcome! Introduce yourself and your dog",
                    "Tell us your dog's name, age and what they love most. Tips for keeping dogs cool in the "
                            + "summer heat and calm during monsoon storms are always welcome."),
            new Starter("Cat Corner", CommunityTopic.CATS,
                    "A friendly corner for cat parents: litter training, indoor enrichment, grooming, feeding and the "
                            + "funny things our cats do.",
                    "Welcome to Cat Corner",
                    "Say hello and share a little about your cat. What is one thing you wish you had known when "
                            + "you first brought a cat home?"),
            new Starter("Birds and Parrots", CommunityTopic.BIRDS,
                    "Budgies, cockatiels, lovebirds, mynas and parrots. Talk about cages, safe foods, taming, "
                            + "talking and keeping birds healthy.",
                    "Welcome, bird keepers",
                    "Which birds do you keep and how did you set up their cage or aviary? Please share safe-food "
                            + "lists and signs of illness that others should watch for."),
            new Starter("Rabbits and Small Pets", CommunityTopic.SMALL_PETS,
                    "Rabbits, guinea pigs, hamsters and other small companions. Housing, hay and diet, handling "
                            + "and finding vets who treat small animals.",
                    "Welcome! Show us your small pets",
                    "Introduce your rabbit, guinea pig or hamster. What does a normal day of food and play look "
                            + "like for them?"),
            new Starter("Aquarium Hobbyists", CommunityTopic.FISH_AND_AQUARIUM,
                    "Freshwater and marine tanks, water quality, cycling, plants and fish health. Beginners and "
                            + "experienced fishkeepers both welcome.",
                    "Welcome! Share your tank setup",
                    "Post your tank size, filter, fish and plants. If you are just starting, ask about cycling a "
                            + "new tank before adding fish."),
            new Starter("Pet Health and Nutrition", CommunityTopic.HEALTH_AND_NUTRITION,
                    "Everyday health, vaccinations, parasite prevention and balanced diets for all pets. Shared "
                            + "experience only: always confirm medical decisions with a vet.",
                    "Welcome: how to ask a good health question",
                    "Include your pet's species, age, weight and what you have noticed. Remember that advice "
                            + "here is from other owners, not vets. In an emergency, contact a vet right away."),
            new Starter("Training Tips", CommunityTopic.TRAINING,
                    "Positive-reinforcement training for dogs, cats and more: house training, recall, leash "
                            + "manners, socialisation and solving problem behaviour.",
                    "Welcome! What are you working on?",
                    "Share the skill you are teaching right now and what has worked so far. Short, kind, "
                            + "reward-based sessions work best."),
            new Starter("Adoption and Rescue Stories", CommunityTopic.ADOPTION_AND_RESCUE,
                    "Adoption journeys, rescue work and advice for welcoming a rescued animal home. Celebrate "
                            + "happy endings and help new adopters settle in.",
                    "Welcome! Share your adoption story",
                    "How did your rescued pet come into your life? Tips for the first weeks after adoption help "
                            + "new adopters a lot."));

    private final CommunityRepository communities;
    private final CommunityMemberRepository members;
    private final CommunityThreadRepository threads;
    private final CommunityUserRepository users;
    private final TransactionTemplate tx;

    public CommunitySeeder(CommunityRepository communities, CommunityMemberRepository members,
                           CommunityThreadRepository threads, CommunityUserRepository users,
                           PlatformTransactionManager txManager) {
        this.communities = communities;
        this.members = members;
        this.threads = threads;
        this.users = users;
        this.tx = new TransactionTemplate(txManager);
    }

    @Override
    public void run(String... args) {
        try {
            if (communities.count() > 0) {
                return;
            }
            Optional<User> creator = users.findFirstByOrderByIdAsc();
            if (creator.isEmpty()) {
                return; // no accounts yet: nothing to seed with
            }
            Integer saved = tx.execute(status -> seed(creator.get()));
            log.info("Communities: seeded {} starter communities", saved);
        } catch (RuntimeException e) {
            log.warn("Communities: starter communities were not seeded ({})", e.getClass().getSimpleName());
        }
    }

    private int seed(User creator) {
        Instant now = Instant.now();
        for (Starter s : STARTERS) {
            Community c = new Community();
            c.setName(s.name());
            c.setSlug(CommunitySupport.slugify(s.name()));
            c.setDescription(s.description());
            c.setTopic(s.topic());
            c.setCreatedBy(creator);
            c.setCreatedAt(now);
            communities.save(c);

            CommunityMember owner = new CommunityMember();
            owner.setCommunity(c);
            owner.setUser(creator);
            owner.setRole(CommunityRole.OWNER);
            owner.setJoinedAt(now);
            members.save(owner);

            CommunityThread t = new CommunityThread();
            t.setCommunity(c);
            t.setAuthor(creator);
            t.setTitle(s.welcomeTitle());
            t.setBody(s.welcomeBody());
            t.setPinned(true);
            t.setCreatedAt(now);
            t.setLastActivityAt(now);
            threads.save(t);
        }
        return STARTERS.size();
    }
}
