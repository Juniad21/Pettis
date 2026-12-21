// Adds demo vets, consultations and adoption listings.
// Feature: Demo data.
package com.pettis.demo;

import com.pettis.adoption.model.AdoptionGender;
import com.pettis.adoption.model.AdoptionListing;
import com.pettis.adoption.model.AdoptionListingStatus;
import com.pettis.adoption.model.AdoptionRequest;
import com.pettis.adoption.model.AdoptionRequestStatus;
import com.pettis.adoption.model.AdoptionSize;
import com.pettis.adoption.model.AdoptionSpecies;
import com.pettis.adoption.repository.AdoptionListingRepository;
import com.pettis.adoption.repository.AdoptionRequestRepository;
import com.pettis.auth.model.AccountRole;
import com.pettis.auth.model.User;
import com.pettis.auth.repository.UserRepository;
import com.pettis.petid.model.Pet;
import com.pettis.petid.repository.PetRepository;
import com.pettis.televet.model.Consultation;
import com.pettis.televet.model.ConsultationMessage;
import com.pettis.televet.model.ConsultationRating;
import com.pettis.televet.model.ConsultationStatus;
import com.pettis.televet.model.VetProfile;
import com.pettis.televet.repository.ConsultationMessageRepository;
import com.pettis.televet.repository.ConsultationRatingRepository;
import com.pettis.televet.repository.ConsultationRepository;
import com.pettis.televet.repository.VetProfileRepository;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Module 3 (Junaid) demo data: vet doctors with profiles, a main demo owner account with pets, consultations in
 * every status (with chat messages, advice and ratings) and adoption listings with requests.
 * <p>
 * Runs on startup when app.care-demo.enabled is true (the default; set APP_CARE_DEMO_ENABLED=false to turn it off,
 * for example on a public deployment). It is idempotent: accounts, profiles and pets are looked up first, and
 * the consultation and adoption scenarios are only created once. Existing accounts keep their password.
 * Everything runs in one transaction; a failure is logged and never stops the app.
 * <p>
 * Every account it creates uses the password {@value #DEMO_PASSWORD}. Vets and the helper owners use fictional
 * {@code @pettis.example} addresses.
 */
@Component
public class CareDemoSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(CareDemoSeeder.class);

    /** Fictional fallback; the real login address comes from app.care-demo.main-email in an untracked file. */
    static final String DEFAULT_MAIN_EMAIL = "junaid@pettis.example";
    static final String DEMO_PASSWORD = "pettis123";
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final String TOPIC_CHARS = "abcdefghijklmnopqrstuvwxyz0123456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository users;
    private final PetRepository pets;
    private final VetProfileRepository vetProfiles;
    private final ConsultationRepository consultations;
    private final ConsultationMessageRepository messages;
    private final ConsultationRatingRepository ratings;
    private final AdoptionListingRepository listings;
    private final AdoptionRequestRepository requests;
    private final PasswordEncoder encoder;
    private final TransactionTemplate tx;
    private final boolean enabled;
    private final String mainEmail;

    public CareDemoSeeder(UserRepository users, PetRepository pets, VetProfileRepository vetProfiles,
                          ConsultationRepository consultations, ConsultationMessageRepository messages,
                          ConsultationRatingRepository ratings, AdoptionListingRepository listings,
                          AdoptionRequestRepository requests, PasswordEncoder encoder,
                          PlatformTransactionManager txManager,
                          @Value("${app.care-demo.enabled:true}") boolean enabled,
                          @Value("${app.care-demo.main-email:" + DEFAULT_MAIN_EMAIL + "}") String mainEmail) {
        this.users = users;
        this.pets = pets;
        this.vetProfiles = vetProfiles;
        this.consultations = consultations;
        this.messages = messages;
        this.ratings = ratings;
        this.listings = listings;
        this.requests = requests;
        this.encoder = encoder;
        this.tx = new TransactionTemplate(txManager);
        this.enabled = enabled;
        this.mainEmail = mainEmail == null || mainEmail.isBlank()
                ? DEFAULT_MAIN_EMAIL : mainEmail.trim().toLowerCase();
    }

    record VetSeed(String email, String name, String phone, String license, String clinic, String specialization,
                   int years, int fee, String languages, boolean available, boolean verified, String bio) {}

    static final List<VetSeed> VETS = List.of(
            new VetSeed("dr.farhana@pettis.example", "Dr. Farhana Rahman", "01700-100001", "BVC-DHK-2016-0412",
                    "Dhanmondi Pet Clinic, Dhaka", "Dogs and cats (general practice)", 9, 800, "Bangla, English",
                    true, true,
                    "General small-animal vet with 9 years in Dhaka. I help with skin problems, vomiting and "
                            + "diarrhoea, vaccination plans and puppy and kitten care."),
            new VetSeed("dr.tanvir@pettis.example", "Dr. Tanvir Hasan", "01700-100002", "BVC-CTG-2013-0187",
                    "Chattogram Animal Care Centre", "Surgery and orthopaedics", 12, 1200, "Bangla, English",
                    true, true,
                    "Surgeon focused on fractures, limping, wounds and post-operative care. I can tell you whether "
                            + "your pet needs an in-person visit."),
            new VetSeed("dr.nusrat@pettis.example", "Dr. Nusrat Jahan", "01700-100003", "BVC-DHK-2019-0733",
                    "Gulshan Feline Clinic, Dhaka", "Cats and dermatology", 6, 700, "Bangla, English, Hindi",
                    true, true,
                    "Cat-only clinic. Hair loss, itching, ear mites, litter problems and diet for indoor cats."),
            new VetSeed("dr.imran@pettis.example", "Dr. Imran Kabir", "01700-100004", "BVC-SYL-2017-0258",
                    "Sylhet Vet Point", "Birds and exotic pets", 8, 600, "Bangla, Sylheti, English",
                    true, true,
                    "Budgies, parrots, lovebirds, rabbits and other small exotics: feather loss, diet and cage setup."),
            new VetSeed("dr.sadia@pettis.example", "Dr. Sadia Islam", "01700-100005", "BVC-DHK-2021-0954",
                    "Uttara Pet Hospital, Dhaka", "Nutrition and behaviour", 4, 500, "Bangla, English",
                    true, false,
                    "Diet plans, weight loss, picky eaters and behaviour problems such as barking, scratching and "
                            + "separation anxiety."),
            new VetSeed("dr.arif@pettis.example", "Dr. Arif Chowdhury", "01700-100006", "BVC-RAJ-2010-0091",
                    "Rajshahi Vet Care", "Vaccination and preventive care", 15, 900, "Bangla, English",
                    false, true,
                    "Vaccination schedules, deworming, tick and flea prevention. Currently on leave, back next month."));

    record OwnerSeed(String email, String name, String phone) {}

    static final List<OwnerSeed> OWNERS = List.of(
            new OwnerSeed("ayesha@pettis.example", "Ayesha Siddiqua", "01800-200001"),
            new OwnerSeed("rafiq@pettis.example", "Rafiq Ahmed", "01800-200002"),
            new OwnerSeed("mitu@pettis.example", "Mitu Akter", "01800-200003"));

    // ===== IMPORTANT: runs at start unless APP_CARE_DEMO_ENABLED is false =====
    @Override
    public void run(String... args) {
        if (!enabled) {
            return;
        }
        try {
            tx.executeWithoutResult(status -> seed());
        } catch (RuntimeException e) {
            log.warn("Module 3 demo data was not seeded: {}", e.getMessage(), e);
        }
    }

    private void seed() {
        User junaid = ensureUser(mainEmail, "Junaid Rahman", "01900-300001", AccountRole.OWNER);

        Map<String, User> vets = new LinkedHashMap<>();
        for (VetSeed v : VETS) {
            User u = ensureUser(v.email(), v.name(), v.phone(), AccountRole.VET);
            ensureVetProfile(u, v);
            vets.put(v.email().substring(3, v.email().indexOf('@')), u);
        }
        User farhana = vets.get("farhana");
        User tanvir = vets.get("tanvir");
        User nusrat = vets.get("nusrat");
        User imran = vets.get("imran");
        User sadia = vets.get("sadia");
        User arif = vets.get("arif");

        User ayesha = ensureUser(OWNERS.get(0).email(), OWNERS.get(0).name(), OWNERS.get(0).phone(), AccountRole.OWNER);
        User rafiq = ensureUser(OWNERS.get(1).email(), OWNERS.get(1).name(), OWNERS.get(1).phone(), AccountRole.OWNER);
        User mitu = ensureUser(OWNERS.get(2).email(), OWNERS.get(2).name(), OWNERS.get(2).phone(), AccountRole.OWNER);

        Pet max = ensurePet(junaid, "Max", "Dog", "Golden Retriever", 3,
                "Loves fetch. Allergic to chicken-based food.");
        Pet luna = ensurePet(junaid, "Luna", "Cat", "Persian", 2, "Indoor cat. Needs daily brushing.");
        Pet kiwi = ensurePet(junaid, "Kiwi", "Bird", "Budgerigar", 1, "Eats seed mix and fresh greens.");
        Pet bruno = ensurePet(ayesha, "Bruno", "Dog", "Deshi mixed", 4, "Rescued street dog, very friendly.");
        Pet simba = ensurePet(rafiq, "Simba", "Cat", "Deshi", 3, null);
        Pet rocky = ensurePet(mitu, "Rocky", "Dog", "German Shepherd", 6, "Older dog with stiff hips.");

        boolean consultationsDone = consultations.countByOwnerAndVetAndStatusIn(junaid, farhana,
                EnumSet.allOf(ConsultationStatus.class)) > 0;
        if (!consultationsDone) {
            seedConsultations(junaid, ayesha, rafiq, mitu, farhana, tanvir, nusrat, imran, sadia, arif,
                    max, luna, kiwi, bruno, simba, rocky);
        }

        boolean adoptionDone = !listings.findByPosterOrderByCreatedAtDesc(ayesha).isEmpty();
        if (!adoptionDone) {
            seedAdoption(junaid, ayesha, rafiq, mitu, sadia);
        }

        log.info("Module 3 demo data ready. Log in as {} / {} (vets: dr.farhana@pettis.example etc., same password)."
                + " Consultations {}, adoption {}.", mainEmail, DEMO_PASSWORD,
                consultationsDone ? "already existed" : "created", adoptionDone ? "already existed" : "created");
    }

    // ------------------------------------------------------------------ consultations

    private void seedConsultations(User junaid, User ayesha, User rafiq, User mitu, User farhana, User tanvir,
                                   User nusrat, User imran, User sadia, User arif, Pet max, Pet luna, Pet kiwi,
                                   Pet bruno, Pet simba, Pet rocky) {
        Instant now = Instant.now();

        // 1. Junaid + Max + Dr. Farhana: COMPLETED with advice, follow-up and a 5-star rating.
        Consultation c1 = consultation(junaid, farhana, max, ConsultationStatus.COMPLETED,
                "Max has been scratching his ears and shaking his head for 4 days. The left ear smells bad and "
                        + "looks red inside.", now.minus(Duration.ofDays(6)));
        c1.setMeetingLink("https://meet.jit.si/pettis-demo-max-ear-check");
        c1.setAdvice("Likely a yeast ear infection (otitis externa), common in Golden Retrievers in humid weather.\n"
                + "1. Clean both ears once a day with a vet ear cleaner; never use cotton buds deep in the ear.\n"
                + "2. Keep the ears dry after baths.\n"
                + "3. Visit a clinic for ear drops if it is not clearly better in 5 days, or at once if he cries "
                + "when you touch the ear or tilts his head.");
        c1.setFollowUpDate(LocalDate.now().plusDays(5));
        c1.setCompletedAt(now.minus(Duration.ofDays(4)));
        c1 = consultations.saveAndFlush(c1);
        Long last1 = chat(c1,
                junaid, "Hello doctor, here is Max. He keeps scratching his left ear.",
                farhana, "Hello Junaid. Is there any discharge? What colour is it?",
                junaid, "Yes, a little brown discharge and it smells.",
                farhana, "Thanks. Let's do a quick video call. I've added a meeting link above.",
                junaid, "Joined. Thank you!",
                farhana, "I've written the advice in the summary. Please update me in 5 days.");
        markRead(c1, last1, last1);
        rate(c1, 5, "Very clear advice, Max's ear is much better after 3 days. Thank you Dr. Farhana!");

        // 2. Junaid + Luna + Dr. Nusrat: ACCEPTED, ongoing chat with an unread reply for Junaid.
        Consultation c2 = consultation(junaid, nusrat, luna, ConsultationStatus.ACCEPTED,
                "Luna is losing hair near her tail and licking the spot a lot. She is eating normally.",
                now.plus(Duration.ofDays(1)));
        c2.setMeetingLink("https://meet.jit.si/pettis-demo-luna-skin");
        c2 = consultations.saveAndFlush(c2);
        Long read2 = chat(c2,
                junaid, "Hi Dr. Nusrat, Luna has a bald patch near her tail.",
                nusrat, "Hi! Have you seen any fleas or black specks in her fur?",
                junaid, "I am not sure, she is an indoor cat.");
        Long last2 = chat(c2,
                nusrat, "Indoor cats can still get fleas. Please comb her with a fine comb over white paper and "
                        + "tell me if you see black specks. We can talk on the video call tomorrow.");
        markRead(c2, read2, last2);

        // 3. Junaid + Kiwi + Dr. Imran: REQUESTED, waiting for the vet.
        consultations.saveAndFlush(consultation(junaid, imran, kiwi, ConsultationStatus.REQUESTED,
                "Kiwi is fluffed up and sleeping more than usual since yesterday. Droppings look a bit watery.",
                now.plus(Duration.ofHours(20))));

        // 4. Junaid + Max + Dr. Tanvir: DECLINED with a reason.
        Consultation c4 = consultation(junaid, tanvir, max, ConsultationStatus.DECLINED,
                "Max is limping slightly on his back right leg after playing.", now.minus(Duration.ofDays(10)));
        c4.setVetNote("I am in surgery all week. Please book Dr. Farhana, or visit a clinic if the limp gets worse.");
        consultations.saveAndFlush(c4);

        // 5. Junaid + Luna + Dr. Sadia: CANCELLED by Junaid.
        consultations.saveAndFlush(consultation(junaid, sadia, luna, ConsultationStatus.CANCELLED,
                "Luna is a picky eater. Which wet food brands are good?", now.minus(Duration.ofDays(15))));

        // Other owners: completed consultations with reviews (so vets have ratings) and new requests (so the vet
        // dashboards have work waiting).
        completedWithRating(ayesha, farhana, bruno, "Bruno has small ticks after walks. What prevention is safe?",
                "Use a monthly vet-approved tick and flea spot-on, check his ears and paws after walks and wash "
                        + "his bedding weekly.", 4, "Helpful and quick. Would book again.");
        completedWithRating(mitu, tanvir, rocky, "Rocky (6) is stiff when he gets up in the morning.",
                "Early arthritis is likely. Keep him lean, use short frequent walks, a soft bed and ask a clinic "
                        + "about joint supplements and an X-ray.", 5, "Dr. Tanvir explained everything patiently.");
        completedWithRating(rafiq, tanvir, simba, "Simba has a small wound on his paw after a fight.",
                "Clean with saline twice a day and keep him indoors. Visit a clinic if it swells or smells.",
                4, "Good advice, the wound healed well.");
        completedWithRating(rafiq, nusrat, simba, "Simba keeps scratching his ears.",
                "Probably ear mites. A clinic can confirm with a swab and prescribe drops for both ears.",
                5, "Very knowledgeable about cats.");
        completedWithRating(ayesha, arif, bruno, "Which vaccines does Bruno still need this year?",
                "He needs his yearly rabies and DHPPiL boosters, and deworming every 3 months.",
                5, "Clear vaccination plan, thank you.");
        completedWithRating(mitu, imran, rocky, "Can Rocky share the room with my budgie?",
                "Keep the cage high and out of his reach, never leave them alone together and watch for stress.",
                4, "Useful tips for a mixed-pet home.");

        consultations.saveAndFlush(consultation(ayesha, farhana, bruno, ConsultationStatus.REQUESTED,
                "Bruno vomited twice this morning but is drinking water. Should I worry?",
                now.plus(Duration.ofHours(4))));
        consultations.saveAndFlush(consultation(rafiq, nusrat, simba, ConsultationStatus.REQUESTED,
                "Simba is not using the litter box since we moved house.", now.plus(Duration.ofDays(2))));

        for (User vet : List.of(farhana, tanvir, nusrat, imran, sadia, arif)) {
            vetProfiles.findByUser(vet).ifPresent(v -> {
                Double avg = ratings.averageForVet(vet);
                v.setAverageRating(avg == null ? 0 : avg);
                v.setRatingCount((int) ratings.countByVet(vet));
                vetProfiles.saveAndFlush(v);
            });
        }
    }

    private Consultation consultation(User owner, User vet, Pet pet, ConsultationStatus status, String concern,
                                      Instant preferredTime) {
        Consultation c = new Consultation();
        c.setOwner(owner);
        c.setVet(vet);
        c.setPet(pet);
        c.setConcern(concern);
        c.setPreferredTime(preferredTime);
        c.setStatus(status);
        return c;
    }

    private void completedWithRating(User owner, User vet, Pet pet, String concern, String advice, int stars,
                                     String review) {
        Consultation c = consultation(owner, vet, pet, ConsultationStatus.COMPLETED, concern,
                Instant.now().minus(Duration.ofDays(20)));
        c.setAdvice(advice);
        c.setCompletedAt(Instant.now().minus(Duration.ofDays(18)));
        c = consultations.saveAndFlush(c);
        Long last = chat(c, owner, concern, vet, "Thanks for the details. I've written my advice in the summary.");
        markRead(c, last, last);
        rate(c, stars, review);
    }

    /** Saves the messages as (sender, body) pairs in order and returns the id of the last one. */
    private Long chat(Consultation c, Object... senderAndBody) {
        Long lastId = null;
        for (int i = 0; i < senderAndBody.length; i += 2) {
            ConsultationMessage m = new ConsultationMessage();
            m.setConsultation(c);
            m.setSender((User) senderAndBody[i]);
            m.setBody((String) senderAndBody[i + 1]);
            lastId = messages.saveAndFlush(m).getId();
        }
        return lastId;
    }

    private void markRead(Consultation c, Long ownerLastRead, Long vetLastRead) {
        c.setOwnerLastReadId(ownerLastRead);
        c.setVetLastReadId(vetLastRead);
        consultations.saveAndFlush(c);
    }

    private void rate(Consultation c, int stars, String review) {
        ConsultationRating r = new ConsultationRating();
        r.setConsultation(c);
        r.setVet(c.getVet());
        r.setOwner(c.getOwner());
        r.setStars(stars);
        r.setReview(review);
        ratings.saveAndFlush(r);
    }

    // ------------------------------------------------------------------ adoption

    private void seedAdoption(User junaid, User ayesha, User rafiq, User mitu, User sadia) {
        AdoptionListing bhulu = listing(ayesha, "Bhulu", AdoptionSpecies.DOG, "Deshi mixed", 8, AdoptionGender.MALE,
                AdoptionSize.MEDIUM, true, false, "Dhaka", "Mirpur",
                "Playful, house-trained puppy who loves children. Walks well on a leash and knows 'sit'.",
                "We are moving abroad and cannot take him with us.", AdoptionListingStatus.AVAILABLE);
        AdoptionListing mishti = listing(rafiq, "Mishti", AdoptionSpecies.CAT, "Deshi", 5, AdoptionGender.FEMALE,
                AdoptionSize.SMALL, true, false, "Chattogram", "Nasirabad",
                "Calm and cuddly kitten, litter trained, eats dry and wet food.",
                "Our cat had a litter and we cannot keep all the kittens.", AdoptionListingStatus.AVAILABLE);
        AdoptionListing tota = listing(mitu, "Tota", AdoptionSpecies.BIRD, "Rose-ringed parakeet", 14,
                AdoptionGender.MALE, AdoptionSize.SMALL, false, false, "Sylhet", "Zindabazar",
                "Hand-tamed parakeet that says a few words. Comes with his cage.",
                "My grandmother can no longer look after him.", AdoptionListingStatus.AVAILABLE);
        listing(sadia, "Coco", AdoptionSpecies.RABBIT, "Holland Lop", 10, AdoptionGender.FEMALE,
                AdoptionSize.SMALL, false, true, "Dhaka", "Uttara",
                "Gentle rabbit, spayed, used to being handled. Needs hay and fresh greens every day.",
                "A client surrendered her to the clinic and she needs a family.", AdoptionListingStatus.AVAILABLE);
        AdoptionListing tiger = listing(rafiq, "Tiger", AdoptionSpecies.DOG, "Labrador mix", 24,
                AdoptionGender.MALE, AdoptionSize.LARGE, true, true, "Chattogram", "Halishahar",
                "Big friendly dog, good with other dogs, needs a home with space to run.",
                "Not enough space in our flat.", AdoptionListingStatus.ADOPTED);
        AdoptionListing snowy = listing(junaid, "Snowy", AdoptionSpecies.CAT, "Persian mix", 10,
                AdoptionGender.FEMALE, AdoptionSize.SMALL, true, true, "Dhaka", "Dhanmondi",
                "White long-haired cat, very gentle, gets along with Luna. Needs regular brushing.",
                "Two cats are too much for our small flat.", AdoptionListingStatus.AVAILABLE);

        // Junaid's own listing has two pending requests he can accept or decline.
        request(snowy, ayesha, "Hi, I have a cat-safe flat in Mirpur and work from home. I'd love to adopt Snowy.",
                AdoptionRequestStatus.PENDING);
        request(snowy, mitu, "We lost our old cat last year and would give Snowy a loving home.",
                AdoptionRequestStatus.PENDING);

        // Requests Junaid sent: one pending; one accepted (he can now see the poster's phone).
        request(mishti, junaid, "Luna would love a little sister. We live in Dhaka but can travel to collect her.",
                AdoptionRequestStatus.PENDING);
        request(tota, junaid, "We already keep a budgie and know how to care for birds.",
                AdoptionRequestStatus.ACCEPTED);
        tota.setStatus(AdoptionListingStatus.ADOPTED);
        listings.saveAndFlush(tota);

        // History: the adopted dog shows one accepted and one declined request.
        request(tiger, ayesha, "We have a yard in Mirpur.", AdoptionRequestStatus.ACCEPTED);
        request(tiger, mitu, "We would love to adopt Tiger.", AdoptionRequestStatus.DECLINED);

        // Bhulu stays open with one request from another user.
        request(bhulu, mitu, "My children have wanted a puppy for a long time. Can we meet him this weekend?",
                AdoptionRequestStatus.PENDING);
    }

    private AdoptionListing listing(User poster, String name, AdoptionSpecies species, String breed, int ageMonths,
                                    AdoptionGender gender, AdoptionSize size, boolean vaccinated, boolean neutered,
                                    String city, String area, String description, String reason,
                                    AdoptionListingStatus status) {
        AdoptionListing l = new AdoptionListing();
        l.setPoster(poster);
        l.setName(name);
        l.setSpecies(species);
        l.setBreed(breed);
        l.setAgeMonths(ageMonths);
        l.setGender(gender);
        l.setSize(size);
        l.setVaccinated(vaccinated);
        l.setNeutered(neutered);
        l.setCity(city);
        l.setArea(area);
        l.setDescription(description);
        l.setReason(reason);
        l.setStatus(status);
        return listings.saveAndFlush(l);
    }

    private void request(AdoptionListing listing, User requester, String message, AdoptionRequestStatus status) {
        AdoptionRequest r = new AdoptionRequest();
        r.setListing(listing);
        r.setRequester(requester);
        r.setMessage(message);
        r.setStatus(status);
        requests.saveAndFlush(r);
    }

    // ------------------------------------------------------------------ accounts and pets

    private User ensureUser(String email, String name, String phone, AccountRole role) {
        return users.findByEmail(email).orElseGet(() -> {
            User u = new User();
            u.setFullName(name);
            u.setEmail(email);
            u.setPasswordHash(encoder.encode(DEMO_PASSWORD));
            u.setPhone(phone);
            u.setNtfyTopic(uniqueTopic());
            if (role == AccountRole.VET) {
                u.setRole(AccountRole.VET);
            }
            return users.saveAndFlush(u);
        });
    }

    private void ensureVetProfile(User u, VetSeed v) {
        if (!u.isVet() || vetProfiles.findByUser(u).isPresent()) {
            return;
        }
        VetProfile p = new VetProfile();
        p.setUser(u);
        p.setLicenseNumber(v.license());
        p.setClinicName(v.clinic());
        p.setSpecialization(v.specialization());
        p.setExperienceYears(v.years());
        p.setBio(v.bio());
        p.setConsultationFee(BigDecimal.valueOf(v.fee()));
        p.setLanguages(v.languages());
        p.setAvailable(v.available());
        p.setVerified(v.verified());
        vetProfiles.saveAndFlush(p);
    }

    private Pet ensurePet(User owner, String name, String species, String breed, int ageYears, String careNotes) {
        return pets.findByOwnerOrderByCreatedAtDesc(owner).stream()
                .filter(p -> p.getName().equalsIgnoreCase(name))
                .findFirst()
                .orElseGet(() -> {
                    Pet p = new Pet();
                    p.setOwner(owner);
                    p.setName(name);
                    p.setSpecies(species);
                    p.setBreed(breed);
                    p.setAgeYears(ageYears);
                    p.setCareNotes(careNotes);
                    p.setOwnerName(owner.getFullName());
                    p.setOwnerPhone(owner.getPhone() == null ? "N/A" : owner.getPhone());
                    p.setTagCode(uniqueTagCode());
                    return pets.saveAndFlush(p);
                });
    }

    private String uniqueTopic() {
        String topic;
        do {
            topic = "pettis-" + random(TOPIC_CHARS, 16);
        } while (users.existsByNtfyTopic(topic));
        return topic;
    }

    private String uniqueTagCode() {
        String code;
        do {
            code = "PET-" + random(CODE_CHARS, 6);
        } while (pets.existsByTagCode(code));
        return code;
    }

    private static String random(String chars, int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(chars.charAt(RANDOM.nextInt(chars.length())));
        }
        return sb.toString();
    }
}
