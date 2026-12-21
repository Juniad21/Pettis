// What the demo loader needs from the database.
// Feature: Demo data.
package com.pettis.demo;

import com.pettis.auth.model.User;
import com.pettis.petid.dto.PetDtos.PetRequest;
import com.pettis.petid.model.Pet;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * What the demo data seeder needs from the database, kept small so the seeder can be unit tested with an in-memory
 * store. Lookups are by "natural key": a map of entity property name to value, all of which must be equal.
 * Accounts and pets go through the real services (AuthService and PetService), so passwords are hashed with the
 * app's PasswordEncoder and pet tag codes are generated as usual.
 */
public interface DemoSeedStore {

    /** The one entity of the type whose properties equal the given values, if any. */
    <T> Optional<T> findOne(Class<T> type, Map<String, Object> where);

    /** How many entities of the type have properties equal to the given values. */
    long count(Class<?> type, Map<String, Object> where);

    /** Inserts or updates the entity and returns it (with its id). */
    <T> T save(T entity);

    /** Runs the work in one transaction (rolled back if it throws). */
    <T> T inTransaction(Supplier<T> work);

    /** The account with this email (lower case), if it exists. */
    Optional<User> findUserByEmail(String email);

    /** Creates an account through AuthService.register (the password is hashed there). */
    User register(String fullName, String email, String password);

    /** Sets a new password on an existing account (hashed with the app's PasswordEncoder). */
    void resetPassword(User user, String rawPassword);

    /** Creates a pet through PetService.create (the tag code is generated there). */
    Pet createPet(User owner, PetRequest request);
}
