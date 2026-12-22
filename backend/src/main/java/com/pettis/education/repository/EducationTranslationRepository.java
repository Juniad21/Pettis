// Translated guides.
// Feature: Education Hub.
package com.pettis.education.repository;

import com.pettis.education.model.EducationTranslation;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EducationTranslationRepository extends JpaRepository<EducationTranslation, Long> {

    Optional<EducationTranslation> findByResourceIdAndLang(Long resourceId, String lang);

    List<EducationTranslation> findByLang(String lang);
}
