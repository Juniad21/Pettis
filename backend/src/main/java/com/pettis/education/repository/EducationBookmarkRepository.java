// Saved guides of one user.
// Feature: Education Hub.
package com.pettis.education.repository;

import com.pettis.auth.model.User;
import com.pettis.education.model.EducationBookmark;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Every query is scoped to one user, so nobody can see or change another user's bookmarks. */
public interface EducationBookmarkRepository extends JpaRepository<EducationBookmark, Long> {

    Optional<EducationBookmark> findByUserAndResourceId(User user, Long resourceId);

    List<EducationBookmark> findByUserOrderByCreatedAtDesc(User user);
}
