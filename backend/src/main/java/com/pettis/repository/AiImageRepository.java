package com.pettis.repository;

import com.pettis.model.AiImage;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiImageRepository extends JpaRepository<AiImage, Long> {

    Page<AiImage> findByUserIdOrderByCreatedAtDescIdDesc(Long userId, Pageable pageable);

    Optional<AiImage> findByIdAndUserId(Long id, Long userId);
}
