// Reads and writes the demo rows in the real database.
// Feature: Demo data.
package com.pettis.demo;

import com.pettis.auth.dto.AuthDtos.RegisterRequest;
import com.pettis.auth.model.User;
import com.pettis.auth.repository.UserRepository;
import com.pettis.auth.service.AuthService;
import com.pettis.petid.dto.PetDtos.PetRequest;
import com.pettis.petid.dto.PetDtos.PetResponse;
import com.pettis.petid.model.Pet;
import com.pettis.petid.repository.PetRepository;
import com.pettis.petid.service.PetService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** The real {@link DemoSeedStore}: JPA queries built from fixed property names, plus the account and pet services. */
@Component
public class JpaDemoSeedStore implements DemoSeedStore {

    /** Property names are code constants, never user input; still, only plain identifiers are accepted. */
    private static final Pattern PROPERTY = Pattern.compile("[a-zA-Z][a-zA-Z0-9]*");

    @PersistenceContext
    private EntityManager em;

    private final TransactionTemplate tx;
    private final AuthService auth;
    private final PetService petService;
    private final UserRepository users;
    private final PetRepository pets;
    private final PasswordEncoder encoder;

    public JpaDemoSeedStore(PlatformTransactionManager txManager, AuthService auth, PetService petService,
                            UserRepository users, PetRepository pets, PasswordEncoder encoder) {
        this.tx = new TransactionTemplate(txManager);
        this.auth = auth;
        this.petService = petService;
        this.users = users;
        this.pets = pets;
        this.encoder = encoder;
    }

    @Override
    public <T> Optional<T> findOne(Class<T> type, Map<String, Object> where) {
        TypedQuery<T> q = em.createQuery("select e from " + type.getSimpleName() + " e" + whereClause(where), type);
        bind(q, where);
        List<T> found = q.setMaxResults(1).getResultList();
        return found.stream().findFirst();
    }

    @Override
    public long count(Class<?> type, Map<String, Object> where) {
        TypedQuery<Long> q = em.createQuery(
                "select count(e) from " + type.getSimpleName() + " e" + whereClause(where), Long.class);
        bind(q, where);
        return q.getSingleResult();
    }

    @Override
    public <T> T save(T entity) {
        return tx.execute(status -> em.merge(entity));
    }

    @Override
    public <T> T inTransaction(Supplier<T> work) {
        return tx.execute(status -> work.get());
    }

    @Override
    public Optional<User> findUserByEmail(String email) {
        return users.findByEmail(email.trim().toLowerCase(Locale.ROOT));
    }

    @Override
    public User register(String fullName, String email, String password) {
        auth.register(new RegisterRequest(fullName, email, null, password));
        return findUserByEmail(email).orElseThrow();
    }

    @Override
    public void resetPassword(User user, String rawPassword) {
        tx.executeWithoutResult(status -> users.findById(user.getId()).ifPresent(u -> {
            u.setPasswordHash(encoder.encode(rawPassword));
            users.save(u);
        }));
    }

    @Override
    public Pet createPet(User owner, PetRequest request) {
        PetResponse created = petService.create(owner, request);
        return pets.findById(created.id()).orElseThrow();
    }

    private static String whereClause(Map<String, Object> where) {
        if (where.isEmpty()) {
            return "";
        }
        return " where " + where.entrySet().stream()
                .map(e -> {
                    if (!PROPERTY.matcher(e.getKey()).matches()) {
                        throw new IllegalArgumentException("Bad property name");
                    }
                    return e.getValue() == null ? "e." + e.getKey() + " is null"
                            : "e." + e.getKey() + " = :" + e.getKey();
                })
                .collect(Collectors.joining(" and "));
    }

    private static void bind(TypedQuery<?> q, Map<String, Object> where) {
        where.forEach((k, v) -> {
            if (v != null) {
                q.setParameter(k, v);
            }
        });
    }
}
