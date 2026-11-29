package com.krillion.question;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface QuestionRepository extends JpaRepository<Question, Long> {

    boolean existsByQuestionHash(String questionHash);

    Optional<Question> findByQuestionHash(String questionHash);
}
