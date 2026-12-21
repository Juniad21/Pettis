// The trivia questions.
// Feature: Games and Challenges.
package com.pettis.play.repository;

import com.pettis.play.model.TriviaQuestion;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TriviaQuestionRepository extends JpaRepository<TriviaQuestion, Long> {

    List<TriviaQuestion> findByActiveTrue();

    long countByActiveTrue();
}
