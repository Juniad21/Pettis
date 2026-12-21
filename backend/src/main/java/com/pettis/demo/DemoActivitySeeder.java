// Adds fictional owners and starts the demo steps below.
// Feature: Demo data.
package com.pettis.demo;

import com.pettis.auth.model.User;
import com.pettis.common.config.AppProperties;
import com.pettis.demo.DemoContent.PetSeed;
import com.pettis.demo.DemoDataSeeder.Report;
import com.pettis.demo.DemoDataSeeder.Tally;
import com.pettis.demo.DemoSeedSteps.People;
import com.pettis.petid.dto.PetDtos.PetRequest;
import com.pettis.petid.model.Pet;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Fills every module with lively demo rows from eight fictional Dhaka pet owners, next to the fictional providers,
 * volunteers and vets. Runs after {@link DemoDataSeeder}, only when app.seed.enabled=true, and is idempotent.
 * All accounts use fictional @pettis.example addresses and the same SEED_DEMO_PASSWORD, hashed by AuthService.
 * It needs no users file. Each module runs in its own transaction: a failure is logged and the next one still runs.
 */
@Component
public class DemoActivitySeeder {

    private static final Logger log = LoggerFactory.getLogger(DemoActivitySeeder.class);

    /** One fictional owner with their pets. */
    record OwnerSeed(String name, String email, String phone, String area, List<PetSeed> pets) {}

    static final List<OwnerSeed> OWNERS = List.of(
            new OwnerSeed("Tahmina Akter", "tahmina.owner@pettis.example", "01700-101001", "Dhanmondi", List.of(
                    new PetSeed("Shera", "Dog", "Deshi mix", 4, "Very friendly. Afraid of fireworks."),
                    new PetSeed("Puchi", "Cat", "Deshi", 2, "Indoor cat. Loves boiled fish."))),
            new OwnerSeed("Sabbir Hossain", "sabbir.owner@pettis.example", "01700-101002", "Mirpur", List.of(
                    new PetSeed("Tommy", "Dog", "Labrador Retriever", 5, "On a weight plan: no extra treats please."))),
            new OwnerSeed("Nusaiba Chowdhury", "nusaiba.owner@pettis.example", "01700-101003", "Uttara", List.of(
                    new PetSeed("Minu", "Cat", "Persian mix", 3, "Long coat, brush every day."),
                    new PetSeed("Tweety", "Bird", "Budgerigar", 1, "Sings in the morning. Keep away from the fan."))),
            new OwnerSeed("Rakib Hasan", "rakib.owner@pettis.example", "01700-101004", "Mohammadpur", List.of(
                    new PetSeed("Laalu", "Dog", "Deshi", 6, "Rescued from the street. Gentle but shy with men."))),
            new OwnerSeed("Sharmin Sultana", "sharmin.owner@pettis.example", "01700-101005", "Banani", List.of(
                    new PetSeed("Bella", "Dog", "Golden Retriever", 3, "Loves water. Dry her ears after a bath."),
                    new PetSeed("Tulu", "Rabbit", "Dutch", 2, "Hay all day. Never lift by the ears."))),
            new OwnerSeed("Adnan Karim", "adnan.owner@pettis.example", "01700-101006", "Bashundhara", List.of(
                    new PetSeed("Leo", "Cat", "Siamese mix", 4, "Opens doors. Check the balcony."))),
            new OwnerSeed("Lamia Rahman", "lamia.owner@pettis.example", "01700-101007", "Khilgaon", List.of(
                    new PetSeed("Mithu", "Bird", "Rose-ringed parakeet", 3, "Says a few words. Loves guava."),
                    new PetSeed("Chini", "Rabbit", "Holland Lop", 1, "Still growing. Pellets twice a day."))),
            new OwnerSeed("Mehedi Islam", "mehedi.owner@pettis.example", "01700-101008", "Gulshan", List.of(
                    new PetSeed("Zorro", "Dog", "German Shepherd", 4, "Trained. Answers to English commands."),
                    new PetSeed("Oreo", "Cat", "Deshi", 1, "Playful kitten. Hides under sofas."))));

    static final List<String> VOLUNTEER_EMAILS = List.of("rafi.volunteer@pettis.example",
            "nadia.volunteer@pettis.example", "tanvir.volunteer@pettis.example");
    static final List<String> VET_EMAILS = List.of("dr.farhana@pettis.example", "dr.tanvir@pettis.example",
            "dr.nusrat@pettis.example", "dr.imran@pettis.example", "dr.sadia@pettis.example");

    private final DemoSeedStore store;
    private final DemoDataSeeder base;
    private final Environment environment;
    private final ZoneId zone;
    private final boolean enabled;

    public DemoActivitySeeder(DemoSeedStore store, DemoDataSeeder base, Environment environment, AppProperties app,
                              @Value("${app.seed.enabled:false}") boolean enabled) {
        this.store = store;
        this.base = base;
        this.environment = environment;
        this.zone = ZoneId.of(app.timezone());
        this.enabled = enabled;
    }

    // ===== IMPORTANT: runs only when app.seed.enabled is true =====
    @Order(20)
    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        if (!enabled) {
            return;
        }
        try {
            log.info("Demo activity seeding finished:{}", run().table());
        } catch (RuntimeException e) {
            log.warn("Demo activity seeding stopped ({})", e.getClass().getSimpleName());
        }
    }

    Report run() {
        Report report = new Report();
        String raw = environment.getProperty(DemoDataSeeder.PASSWORD_VARIABLE);
        String password = raw != null && raw.length() >= DemoDataSeeder.MIN_PASSWORD_LENGTH ? raw : null;

        List<User> owners = new ArrayList<>();
        List<List<Pet>> pets = new ArrayList<>();
        step(report, "Demo owners and pets", t -> seedOwners(t, password, owners, pets));
        if (owners.isEmpty()) {
            log.warn("Demo activity: no accounts. Set {} (at least {} characters) and restart.",
                    DemoDataSeeder.PASSWORD_VARIABLE, DemoDataSeeder.MIN_PASSWORD_LENGTH);
            return report;
        }
        // These come from the first seeder when its users file exists; without the file they are made here
        step(report, "Service providers", t -> base.seedProviders(t, password));
        step(report, "Volunteers", t -> base.seedVolunteers(t, password));
        step(report, "Education guides", base::seedEducation);

        People people = new People(owners, pets, accounts(VOLUNTEER_EMAILS), accounts(VET_EMAILS));
        Instant now = Instant.now();
        LocalDate today = LocalDate.now(zone);
        new DemoCareSteps(store, people, now, today).run((name, step) -> step(report, name, step));
        new DemoSocialSteps(store, people, now, today).run((name, step) -> step(report, name, step));
        new DemoServiceSteps(store, people, now, today).run((name, step) -> step(report, name, step));
        return report;
    }

    /** Runs one module in its own transaction, so one failure never stops the others. */
    private void step(Report report, String name, Consumer<Tally> work) {
        Tally t = new Tally();
        try {
            store.inTransaction(() -> {
                work.accept(t);
                return null;
            });
        } catch (RuntimeException e) {
            log.warn("Demo activity: {} failed ({}); continuing with the next one", name, e.getMessage());
            t.created = 0;
            t.note = "failed: " + e.getClass().getSimpleName() + " (rolled back)";
        }
        report.add(name, t);
    }

    private void seedOwners(Tally t, String password, List<User> owners, List<List<Pet>> pets) {
        for (OwnerSeed s : OWNERS) {
            Optional<User> existing = store.findUserByEmail(s.email());
            User user;
            if (existing.isPresent()) {
                user = existing.get();
                t.existed++;
            } else if (password != null) {
                user = store.register(s.name(), s.email(), password);
                user.setPhone(s.phone());
                user = store.save(user);
                t.created++;
            } else {
                t.note = "no new accounts: set " + DemoDataSeeder.PASSWORD_VARIABLE;
                continue;
            }
            List<Pet> mine = new ArrayList<>();
            for (PetSeed p : s.pets()) {
                Optional<Pet> pet = store.findOne(Pet.class, DemoDataSeeder.key("owner", user, "name", p.name()));
                if (pet.isPresent()) {
                    t.existed++;
                    mine.add(pet.get());
                } else {
                    mine.add(store.createPet(user, new PetRequest(p.name(), p.species(), p.breed(), p.age(), null,
                            s.name(), s.phone(), p.careNotes(), true)));
                    t.created++;
                }
            }
            owners.add(user);
            pets.add(mine);
        }
    }

    private List<User> accounts(List<String> emails) {
        return emails.stream().map(store::findUserByEmail).flatMap(Optional::stream).toList();
    }
}
