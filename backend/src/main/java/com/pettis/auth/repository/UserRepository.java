// Finds accounts by email or id.
// Feature: Accounts and login.
package com.pettis.auth.repository;

import com.pettis.auth.model.User;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByNtfyTopic(String ntfyTopic);
}
