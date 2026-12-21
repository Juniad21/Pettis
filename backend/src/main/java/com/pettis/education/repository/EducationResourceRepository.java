// The pet care guides.
// Feature: Education Hub.
package com.pettis.education.repository;

import com.pettis.education.model.EducationResource;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EducationResourceRepository extends JpaRepository<EducationResource, Long> {

    List<EducationResource> findAllByOrderByIdAsc();
}
