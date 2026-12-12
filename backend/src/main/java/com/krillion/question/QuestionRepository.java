package com.krillion.question;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface QuestionRepository extends JpaRepository<Question, Long> {

    boolean existsByQuestionHash(String questionHash);

    Optional<Question> findByQuestionHash(String questionHash);

    /** What the prompts of every day from this date on were about, so the generator doesn't repeat them. */
    @Query(value = """
            SELECT DISTINCT q.anchor_key
            FROM question q
            JOIN daily_set_question dsq ON dsq.question_id = q.id
            JOIN daily_set ds ON ds.id = dsq.daily_set_id
            WHERE ds.play_date >= :since""", nativeQuery = true)
    List<String> findAnchorKeysPlayedSince(@Param("since") LocalDate since);
}
