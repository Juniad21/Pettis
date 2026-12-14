package com.pettis.repository;

import com.pettis.model.TriviaQuestion;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TriviaQuestionRepository extends JpaRepository<TriviaQuestion, Long> {

    List<TriviaQuestion> findByActiveTrue();

    long countByActiveTrue();
}
