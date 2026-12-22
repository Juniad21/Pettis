// Demo rows for communities, chats, posts, adoption and games.
// Feature: Demo data.
package com.pettis.demo;

import com.pettis.adoption.model.AdoptionGender;
import com.pettis.adoption.model.AdoptionListing;
import com.pettis.adoption.model.AdoptionListingStatus;
import com.pettis.adoption.model.AdoptionRequest;
import com.pettis.adoption.model.AdoptionRequestStatus;
import com.pettis.adoption.model.AdoptionSize;
import com.pettis.adoption.model.AdoptionSpecies;
import com.pettis.aistudio.model.AiImage;
import com.pettis.aistudio.model.StylePreset;
import com.pettis.auth.model.User;
import com.pettis.communities.model.Community;
import com.pettis.communities.model.CommunityMember;
import com.pettis.communities.model.CommunityPost;
import com.pettis.communities.model.CommunityRole;
import com.pettis.communities.model.CommunityThread;
import com.pettis.communities.service.CommunitySeeder;
import com.pettis.communities.service.CommunitySupport;
import com.pettis.demo.DemoDataSeeder.Tally;
import com.pettis.messaging.model.ChatMessageType;
import com.pettis.messaging.model.CommunityChatMessage;
import com.pettis.messaging.model.DirectConversation;
import com.pettis.messaging.model.DirectMessage;
import com.pettis.messaging.model.UserBlock;
import com.pettis.petid.model.Pet;
import com.pettis.play.model.BadgeType;
import com.pettis.play.model.Challenge;
import com.pettis.play.model.ChallengeCheckin;
import com.pettis.play.model.ChallengeKind;
import com.pettis.play.model.GameSession;
import com.pettis.play.model.GameSessionStatus;
import com.pettis.play.model.GameType;
import com.pettis.play.model.PlayerBadge;
import com.pettis.play.model.PlayerProfile;
import com.pettis.posts.model.PetPost;
import com.pettis.posts.model.PostComment;
import com.pettis.posts.model.PostLike;
import com.pettis.posts.model.PostSave;
import com.pettis.posts.model.PostVisibility;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Demo rows between people: communities, chats, posts, adoption, games and AI pictures. */
class DemoSocialSteps extends DemoSeedSteps {

    DemoSocialSteps(DemoSeedStore store, People people, Instant now, LocalDate today) {
        super(store, people, now, today);
    }

    void run(BiConsumer<String, Consumer<Tally>> step) {
        step.accept("Community talks and chat", this::communities);
        step.accept("Direct messages", this::direct);
        step.accept("Pet posts", this::posts);
        step.accept("Adoption", this::adoption);
        step.accept("Games and challenges", this::games);
        step.accept("AI pictures", this::pictures);
    }

    // ---------- Communities ----------

    private record TalkSeed(String community, int author, String title, String body, String[] replies) {}

    private static final List<TalkSeed> TALKS = List.of(
            new TalkSeed("Dog Lovers Bangladesh", 1, "Good parks in Mirpur for a big dog?",
                    "Tommy needs to run. Where do you take yours?", new String[] {
                    "The lake side is quiet before 7 am.", "Bring water, there is no tap inside."}),
            new TalkSeed("Dog Lovers Bangladesh", 7, "Fireworks are coming. How do you keep your dog calm?",
                    "Zorro shakes for hours every New Year.", new String[] {
                    "We close the curtains and play the radio.", "A dark room and his own blanket helps Shera.",
                    "Ask your vet early, do not wait for the night."}),
            new TalkSeed("Cat Corner", 2, "Brushing a Persian without a fight",
                    "Minu bites the brush after two minutes.", new String[] {
                    "Two minutes is fine. Do it twice a day.", "Give a treat before and after."}),
            new TalkSeed("Cat Corner", 5, "Safe net for a balcony", "Leo opens every door. Which net is strong enough?",
                    new String[] {"We used steel mesh from the hardware market.", "Check the corners every month."}),
            new TalkSeed("Birds and Parrots", 6, "My parakeet only eats guava", "How do I get Mithu to try greens?",
                    new String[] {"Clip the leaves next to the guava.", "Eat some in front of him, it works!"}),
            new TalkSeed("Rabbits and Small Pets", 4, "Where do you find hay in Dhaka?",
                    "Tulu finishes a bag in two weeks.", new String[] {
                    "The shop here has rabbit pellets with hay.", "Share an order with us next month?"}),
            new TalkSeed("Pet Health and Nutrition", 0, "Cheap blood test for a yearly check?",
                    "What did you pay this year?", new String[] {
                    "Around 2,500 taka in Banani.", "Ask for the full panel, it is worth it."}),
            new TalkSeed("Adoption and Rescue Stories", 3, "Laalu: from the bus stand to the sofa",
                    "He slept under a bus for a year. Today he has his own cushion.", new String[] {
                    "This made my day.", "Thank you for giving him a home."}));

    private static final String[] ROOM_LINES = {"Good morning everyone!", "Anyone going to the pet fair on Friday?",
            "We are! See you near the food stalls.", "Please bring vaccine cards, they check at the gate."};

    private void communities(Tally t) {
        int n = 0;
        for (CommunitySeeder.Starter s : CommunitySeeder.STARTERS) {
            int index = n++;
            User host = people.owner(index);
            Community community = findOrCreate(t, Community.class, key("slug", CommunitySupport.slugify(s.name())), () -> {
                Community c = new Community();
                c.setName(s.name());
                c.setSlug(CommunitySupport.slugify(s.name()));
                c.setDescription(s.description());
                c.setTopic(s.topic());
                c.setCreatedBy(host);
                c.setCreatedAt(daysAgo(20));
                return c;
            });
            boolean mine = community.getCreatedBy() != null && host.getId().equals(community.getCreatedBy().getId());
            for (User u : people.owners()) {
                findOrCreate(t, CommunityMember.class, key("community", community, "user", u), () -> {
                    CommunityMember m = new CommunityMember();
                    m.setCommunity(community);
                    m.setUser(u);
                    m.setRole(mine && u == host ? CommunityRole.OWNER : CommunityRole.MEMBER);
                    m.setJoinedAt(daysAgo(18 - index));
                    return m;
                });
            }
            for (int i = 0; i < ROOM_LINES.length; i++) {
                User sender = people.owner(index + i * 2);
                String line = ROOM_LINES[i];
                Instant at = hoursAgo(26 - index).plus(Duration.ofMinutes(17L * i));
                findOrCreate(t, CommunityChatMessage.class,
                        key("community", community, "sender", sender, "body", line), () -> {
                            CommunityChatMessage m = new CommunityChatMessage();
                            m.setCommunity(community);
                            m.setSender(sender);
                            m.setMessageType(ChatMessageType.TEXT);
                            m.setBody(line);
                            m.setCreatedAt(at);
                            return m;
                        });
            }
        }
        int k = 0;
        for (TalkSeed s : TALKS) {
            int index = k++;
            Community community = store.findOne(Community.class,
                    key("slug", CommunitySupport.slugify(s.community()))).orElse(null);
            if (community == null) {
                continue;
            }
            User author = people.owner(s.author());
            Instant started = hoursAgo(90 - 10L * index);
            CommunityThread thread = findOrCreate(t, CommunityThread.class,
                    key("community", community, "title", s.title()), () -> {
                        CommunityThread x = new CommunityThread();
                        x.setCommunity(community);
                        x.setAuthor(author);
                        x.setTitle(s.title());
                        x.setBody(s.body());
                        x.setCreatedAt(started);
                        x.setLastActivityAt(started.plus(Duration.ofHours(s.replies().length)));
                        return x;
                    });
            for (int r = 0; r < s.replies().length; r++) {
                User replier = people.owner(s.author() + 1 + r);
                String body = s.replies()[r];
                Instant at = started.plus(Duration.ofHours(r + 1L));
                findOrCreate(t, CommunityPost.class, key("thread", thread, "body", body), () -> {
                    CommunityPost p = new CommunityPost();
                    p.setThread(thread);
                    p.setAuthor(replier);
                    p.setBody(body);
                    p.setCreatedAt(at);
                    return p;
                });
            }
        }
    }

    // ---------- Direct messages ----------

    private record DmSeed(int a, int b, String[] lines) {}

    /** Lines alternate: a, b, a, b. The last one is still unread. */
    private static final List<DmSeed> CHATS = List.of(
            new DmSeed(0, 3, new String[] {"Is the brown dog you found wearing a green collar?", "Yes! And a round tag.",
                    "That is Shera! Can I come now?", "Of course. We gave her water and biscuits."}),
            new DmSeed(2, 5, new String[] {"Your found cat looks like my Minu.", "Does she have one white paw?",
                    "Yes, the front left one."}),
            new DmSeed(6, 2, new String[] {"Thank you for helping Chini.", "Any time. Is she eating again?",
                    "Hay and coriander since this morning."}),
            new DmSeed(4, 7, new String[] {"Tulu is fine now, the vet was great.", "So happy to hear that!"}),
            new DmSeed(1, 0, new String[] {"Are you going to the pet fair?", "Yes, with Shera and Puchi.",
                    "See you at the gate at 10."}),
            new DmSeed(7, 5, new String[] {"Which net did you buy for the balcony?", "Steel mesh, 1,200 taka."}));

    private void direct(Tally t) {
        int n = 0;
        for (DmSeed s : CHATS) {
            User a = people.owner(s.a());
            User b = people.owner(s.b());
            User low = a.getId() < b.getId() ? a : b;
            User high = low == a ? b : a;
            Instant start = hoursAgo(30 - 4L * n++);
            Instant last = start.plus(Duration.ofMinutes(9L * (s.lines().length - 1)));
            DirectConversation conversation = findOrCreate(t, DirectConversation.class,
                    key("userA", low, "userB", high), () -> {
                        DirectConversation c = new DirectConversation();
                        c.setUserA(low);
                        c.setUserB(high);
                        c.setStartedById(a.getId());
                        c.setCreatedAt(start);
                        c.setLastMessageAt(last);
                        return c;
                    });
            for (int i = 0; i < s.lines().length; i++) {
                User sender = i % 2 == 0 ? a : b;
                String line = s.lines()[i];
                Instant at = start.plus(Duration.ofMinutes(9L * i));
                boolean unread = i == s.lines().length - 1;
                findOrCreate(t, DirectMessage.class,
                        key("conversation", conversation, "sender", sender, "body", line), () -> {
                            DirectMessage m = new DirectMessage();
                            m.setConversation(conversation);
                            m.setSender(sender);
                            m.setBody(line);
                            m.setMessageType(ChatMessageType.TEXT);
                            m.setCreatedAt(at);
                            m.setDeliveredAt(at.plusSeconds(4));
                            m.setReadAt(unread ? null : at.plus(Duration.ofMinutes(3)));
                            return m;
                        });
            }
        }
        findOrCreate(t, UserBlock.class, key("blocker", people.owner(6), "blocked", people.owner(1)), () -> {
            UserBlock b = new UserBlock();
            b.setBlocker(people.owner(6));
            b.setBlocked(people.owner(1));
            b.setCreatedAt(daysAgo(6));
            return b;
        });
    }

    // ---------- Pet posts ----------

    private record PostSeed(int author, int pet, String caption, String tags, int[] fans, String comment) {}

    private static final List<PostSeed> POSTS = List.of(
            new PostSeed(0, 0, "Shera is home! Thank you to everyone who shared her photo.", "lostandfound,happy",
                    new int[] {1, 2, 3, 4, 5, 7}, "Best news of the week!"),
            new PostSeed(1, 0, "Two kilos lost. Tommy is proud, the treat jar is not.", "dogs,health",
                    new int[] {0, 3, 7}, "Well done Tommy!"),
            new PostSeed(2, 1, "Tweety sings louder than the rain today.", "birds,monsoon", new int[] {6, 4},
                    "Mithu would love this song."),
            new PostSeed(3, 0, "One year since Laalu chose us at the bus stand.", "rescue,deshi",
                    new int[] {0, 1, 2, 5, 6}, "He is the lucky one, and so are you."),
            new PostSeed(4, 0, "Bella found the only puddle in Banani.", "dogs,funny", new int[] {1, 7},
                    "Of course she did."),
            new PostSeed(5, 0, "Leo learned to open the fridge. Please send help.", "cats,funny",
                    new int[] {0, 2, 4, 6}, "Put a child lock on it, trust me."),
            new PostSeed(6, 1, "Chini tried coriander for the first time.", "rabbits,food", new int[] {4},
                    "Tulu wants some too."),
            new PostSeed(7, 0, "Zorro passed his basic training. Sit, stay and a perfect recall!", "training,dogs",
                    new int[] {0, 1, 3, 4}, "Which trainer did you go to?"),
            new PostSeed(4, 1, "Tulu under the jute mat. Nobody can see her, she is sure.", "rabbits,cute",
                    new int[] {6, 2}, "Perfect hiding place."),
            new PostSeed(7, 1, "Oreo versus the laundry basket. The basket lost.", "kittens,funny", new int[] {5, 2},
                    "Round two tomorrow?"));

    private void posts(Tally t) {
        int n = 0;
        for (PostSeed s : POSTS) {
            User author = people.owner(s.author());
            Pet pet = people.pet(s.author(), s.pet());
            Instant at = hoursAgo(4 + 8L * n++);
            PetPost post = findOrCreate(t, PetPost.class, key("author", author, "caption", s.caption()), () -> {
                PetPost p = new PetPost();
                p.setAuthor(author);
                p.setPet(pet);
                p.setPetName(pet.getName());
                p.setSpecies(pet.getSpecies());
                p.setCaption(s.caption());
                p.setTags(s.tags());
                p.setVisibility(PostVisibility.PUBLIC);
                p.setCreatedAt(at);
                p.setUpdatedAt(at);
                return p;
            });
            for (int fan : s.fans()) {
                User u = people.owner(fan);
                findOrCreate(t, PostLike.class, key("post", post, "user", u), () -> {
                    PostLike l = new PostLike();
                    l.setPost(post);
                    l.setUser(u);
                    l.setActive(true);
                    l.setCreatedAt(at.plus(Duration.ofMinutes(15L + fan)));
                    return l;
                });
            }
            User first = people.owner(s.fans()[0]);
            findOrCreate(t, PostComment.class, key("post", post, "author", first, "body", s.comment()), () -> {
                PostComment c = new PostComment();
                c.setPost(post);
                c.setAuthor(first);
                c.setBody(s.comment());
                c.setCreatedAt(at.plus(Duration.ofMinutes(40)));
                return c;
            });
            findOrCreate(t, PostSave.class, key("post", post, "user", first), () -> {
                PostSave x = new PostSave();
                x.setPost(post);
                x.setUser(first);
                x.setCreatedAt(at.plus(Duration.ofMinutes(45)));
                return x;
            });
        }
    }

    // ---------- Adoption ----------

    private record AdoptSeed(int poster, String name, AdoptionSpecies species, String breed, int months,
                             AdoptionGender gender, AdoptionSize size, String area, String about, String reason,
                             AdoptionListingStatus status, int asker, String message) {}

    private static final List<AdoptSeed> ADOPTIONS = List.of(
            new AdoptSeed(0, "Moti", AdoptionSpecies.DOG, "Deshi", 7, AdoptionGender.FEMALE, AdoptionSize.MEDIUM,
                    "Dhanmondi", "Playful puppy who learns fast. Good with children.", "Found beside our building.",
                    AdoptionListingStatus.AVAILABLE, 6, "We have a roof garden and time for her. Can we visit?"),
            new AdoptSeed(2, "Billu", AdoptionSpecies.CAT, "Deshi", 4, AdoptionGender.MALE, AdoptionSize.SMALL,
                    "Uttara", "Litter trained, loves laps.", "Minu does not like a second cat.",
                    AdoptionListingStatus.AVAILABLE, 7, "Oreo needs a friend. We live in Gulshan."),
            new AdoptSeed(3, "Kalu", AdoptionSpecies.DOG, "Deshi mix", 18, AdoptionGender.MALE, AdoptionSize.LARGE,
                    "Mohammadpur", "Calm guard dog, vaccinated, walks well on a leash.", "We can keep only one dog.",
                    AdoptionListingStatus.PENDING, 1, "Tommy and I would love to meet him."),
            new AdoptSeed(4, "Tuntun", AdoptionSpecies.RABBIT, "Dutch", 5, AdoptionGender.FEMALE, AdoptionSize.SMALL,
                    "Banani", "Tulu's daughter. Eats hay and greens.", "Tulu had four babies.",
                    AdoptionListingStatus.AVAILABLE, 6, "Chini is alone, this would be perfect."),
            new AdoptSeed(6, "Pori", AdoptionSpecies.BIRD, "Budgerigar", 9, AdoptionGender.FEMALE, AdoptionSize.SMALL,
                    "Khilgaon", "Blue budgie with her own cage.", "Mithu chases her.",
                    AdoptionListingStatus.ADOPTED, 2, "Tweety would be so happy."),
            new AdoptSeed(7, "Jhumpa", AdoptionSpecies.CAT, "Persian mix", 14, AdoptionGender.FEMALE,
                    AdoptionSize.SMALL, "Gulshan", "Quiet indoor cat, spayed.", "Moving to a smaller flat.",
                    AdoptionListingStatus.AVAILABLE, 5, "I work from home and have a net on the balcony."));

    private void adoption(Tally t) {
        int n = 0;
        for (AdoptSeed s : ADOPTIONS) {
            User poster = people.owner(s.poster());
            User asker = people.owner(s.asker());
            int index = n++;
            AdoptionListing listing = findOrCreate(t, AdoptionListing.class, key("poster", poster, "name", s.name()), () -> {
                AdoptionListing l = new AdoptionListing();
                l.setPoster(poster);
                l.setName(s.name());
                l.setSpecies(s.species());
                l.setBreed(s.breed());
                l.setAgeMonths(s.months());
                l.setGender(s.gender());
                l.setSize(s.size());
                l.setVaccinated(index % 3 != 0);
                l.setNeutered(s.months() > 12);
                l.setCity("Dhaka");
                l.setArea(s.area());
                l.setDescription(s.about());
                l.setReason(s.reason());
                l.setStatus(s.status());
                l.setCreatedAt(daysAgo(2 + index));
                return l;
            });
            findOrCreate(t, AdoptionRequest.class, key("listing", listing, "requester", asker), () -> {
                AdoptionRequest r = new AdoptionRequest();
                r.setListing(listing);
                r.setRequester(asker);
                r.setMessage(s.message());
                r.setStatus(s.status() == AdoptionListingStatus.AVAILABLE ? AdoptionRequestStatus.PENDING
                        : AdoptionRequestStatus.ACCEPTED);
                r.setCreatedAt(daysAgo(1 + index));
                return r;
            });
        }
    }

    // ---------- Games ----------

    private static final String[] HABITS = {"Paw and ear check", "Five walks this week", "Grooming routine",
            "Training week"};

    private void games(Tally t) {
        for (int i = 0; i < people.owners().size(); i++) {
            User u = people.owner(i);
            int index = i;
            int correct = 6 + i % 5;
            int moves = 11 + i;
            int trivia = correct * 10 + 5;
            int memory = 180 - moves * 5;
            Challenge habit = store.findOne(Challenge.class, key("title", HABITS[i % HABITS.length])).orElse(null);
            findOrCreate(t, GameSession.class, key("user", u, "gameType", GameType.TRIVIA, "details", correct + "/10 correct"),
                    () -> session(u, GameType.TRIVIA, "{\"questionIds\":[]}", trivia, correct + "/10 correct", 6 + index * 5L));
            findOrCreate(t, GameSession.class,
                    key("user", u, "gameType", GameType.MEMORY_MATCH, "details", "8 pairs in " + moves + " moves"),
                    () -> session(u, GameType.MEMORY_MATCH, "{\"pairs\":8,\"seed\":" + (1000 + index) + "}", memory,
                            "8 pairs in " + moves + " moves", 20 + index * 7L));
            if (habit != null) {
                findOrCreate(t, ChallengeCheckin.class, key("user", u, "challenge", habit), () -> {
                    ChallengeCheckin c = new ChallengeCheckin();
                    c.setUser(u);
                    c.setChallenge(habit);
                    c.setPetId(people.pet(index, 0).getId());
                    c.setCheckinDate(today.minusDays(1));
                    c.setNote("Done together this morning.");
                    c.setPoints(habit.getKind() == ChallengeKind.DAILY ? habit.getPoints() : 0);
                    c.setCreatedAt(daysAgo(1));
                    return c;
                });
            }
            findOrCreate(t, PlayerBadge.class, key("user", u, "badge", BadgeType.FIRST_GAME),
                    () -> badge(u, BadgeType.FIRST_GAME, index));
            if (index % 2 == 0) {
                findOrCreate(t, PlayerBadge.class, key("user", u, "badge", BadgeType.STREAK_3),
                        () -> badge(u, BadgeType.STREAK_3, index));
            }
            int total = trivia + memory + (habit == null ? 0 : habit.getPoints()) + index * 35;
            findOrCreate(t, PlayerProfile.class, key("user", u), () -> {
                PlayerProfile p = new PlayerProfile();
                p.setUser(u);
                p.setTotalPoints(total);
                p.setLevel(PlayerProfile.levelFor(total));
                p.setCurrentStreak(1 + index % 4);
                p.setLongestStreak(3 + index % 5);
                p.setLastActiveDate(today.minusDays(index % 2));
                p.setCreatedAt(daysAgo(14));
                return p;
            });
        }
    }

    private GameSession session(User u, GameType type, String payload, int points, String details, long hours) {
        GameSession s = new GameSession();
        s.setUser(u);
        s.setGameType(type);
        s.setStatus(GameSessionStatus.COMPLETED);
        s.setStartedAt(hoursAgo(hours).minusSeconds(95));
        s.setCompletedAt(hoursAgo(hours));
        s.setPayload(payload);
        s.setScore(points);
        s.setPointsAwarded(points);
        s.setDetails(details);
        return s;
    }

    private PlayerBadge badge(User u, BadgeType type, int days) {
        PlayerBadge b = new PlayerBadge();
        b.setUser(u);
        b.setBadge(type);
        b.setEarnedAt(daysAgo(1 + days));
        return b;
    }

    /** The gallery shows its friendly placeholder for these: no picture address is stored. */
    private void pictures(Tally t) {
        StylePreset[] styles = {StylePreset.CARTOON, StylePreset.WATERCOLOR, StylePreset.SUPERHERO,
                StylePreset.ROYAL_PORTRAIT, StylePreset.STICKER, StylePreset.PIXEL_ART};
        for (int i = 0; i < styles.length; i++) {
            User u = people.owner(i);
            Pet pet = people.pet(i, 0);
            StylePreset style = styles[i];
            int index = i;
            findOrCreate(t, AiImage.class, key("user", u, "stylePreset", style), () -> {
                AiImage x = new AiImage();
                x.setUser(u);
                x.setPetId(pet.getId());
                x.setStylePreset(style);
                x.setUserPrompt(pet.getName() + " smiling");
                x.setFinalPrompt("Demo picture of " + pet.getName() + " (no image was generated)");
                x.setResultUrl("");
                x.setModel("demo");
                x.setCreatedAt(hoursAgo(12 + index * 10L));
                return x;
            });
        }
    }
}
