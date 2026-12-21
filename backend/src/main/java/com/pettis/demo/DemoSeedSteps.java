// Helpers shared by the demo steps.
// Feature: Demo data.
package com.pettis.demo;

import com.pettis.auth.model.User;
import com.pettis.demo.DemoDataSeeder.Tally;
import com.pettis.petid.model.Pet;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Shared helpers for the demo steps. Every row is looked up by a natural key first, so running the seeder again adds
 * only what is missing. All times are relative to the moment the app starts, so the demo always looks recent.
 */
abstract class DemoSeedSteps {

    /** The fictional people the steps use. pets.get(i) are the pets of owners.get(i). */
    record People(List<User> owners, List<List<Pet>> pets, List<User> volunteers, List<User> vets) {

        User owner(int i) {
            return owners.get(i % owners.size());
        }

        /** The n-th pet of an owner, or the last one when the owner has fewer. */
        Pet pet(int owner, int n) {
            List<Pet> own = pets.get(owner % pets.size());
            return own.get(Math.min(n, own.size() - 1));
        }
    }

    protected final DemoSeedStore store;
    protected final People people;
    protected final Instant now;
    protected final LocalDate today;

    DemoSeedSteps(DemoSeedStore store, People people, Instant now, LocalDate today) {
        this.store = store;
        this.people = people;
        this.now = now;
        this.today = today;
    }

    protected Instant hoursAgo(long hours) {
        return now.minus(Duration.ofHours(hours));
    }

    protected Instant daysAgo(long days) {
        return now.minus(Duration.ofDays(days));
    }

    protected Instant inHours(long hours) {
        return now.plus(Duration.ofHours(hours));
    }

    /** The row with this key, or the one made and saved now. */
    protected <T> T findOrCreate(Tally t, Class<T> type, Map<String, Object> key, Supplier<T> make) {
        Optional<T> existing = store.findOne(type, key);
        if (existing.isPresent()) {
            t.existed++;
            return existing.get();
        }
        t.created++;
        return store.save(make.get());
    }

    protected static Map<String, Object> key(Object... kv) {
        return DemoDataSeeder.key(kv);
    }

    /** Average of 1 to 5 star rows of a type, counted with the same key plus "stars". Index 0: average, 1: count. */
    protected double[] stars(Class<?> type, String property, Object value) {
        long count = 0;
        long sum = 0;
        for (int s = 1; s <= 5; s++) {
            long n = store.count(type, key(property, value, "stars", s));
            count += n;
            sum += n * s;
        }
        return new double[] {count == 0 ? 0 : Math.round(sum * 100.0 / count) / 100.0, count};
    }
}
