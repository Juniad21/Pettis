package com.pettis.repository;

import com.pettis.model.EducationResource;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EducationResourceRepository extends JpaRepository<EducationResource, Long> {

    List<EducationResource> findAllByOrderByIdAsc();
}
