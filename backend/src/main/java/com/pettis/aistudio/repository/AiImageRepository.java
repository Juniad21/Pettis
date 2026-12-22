// The AI pictures of one user.
// Feature: AI Pet Images.
package com.pettis.aistudio.repository;

import com.pettis.aistudio.model.AiImage;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiImageRepository extends JpaRepository<AiImage, Long> {

    Page<AiImage> findByUserIdOrderByCreatedAtDescIdDesc(Long userId, Pageable pageable);

    Optional<AiImage> findByIdAndUserId(Long id, Long userId);
}
