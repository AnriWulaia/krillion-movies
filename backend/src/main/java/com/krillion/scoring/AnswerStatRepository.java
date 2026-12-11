package com.krillion.scoring;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface AnswerStatRepository extends JpaRepository<AnswerStat, AnswerStatId> {

    /**
     * Adds one solve for this answer. Creates the row the first time. The addition happens
     * inside the database, so many players solving at once never lose a count.
     */
    @Modifying
    @Query(value = """
            INSERT INTO answer_stat (question_id, media_type, tmdb_id, pick_count)
            VALUES (:questionId, :mediaType, :tmdbId, 1)
            ON CONFLICT (question_id, media_type, tmdb_id)
            DO UPDATE SET pick_count = answer_stat.pick_count + 1
            """, nativeQuery = true)
    int increment(@Param("questionId") Long questionId,
                  @Param("mediaType") String mediaType,
                  @Param("tmdbId") Long tmdbId);

    /** Solves of a question with any answer (0 if nobody solved it yet). */
    @Query("select coalesce(sum(s.pickCount), 0L) from AnswerStat s where s.id.questionId = :questionId")
    long totalSolves(@Param("questionId") Long questionId);

    /** All answers players solved a question with, and how often. */
    List<AnswerStat> findByIdQuestionId(Long questionId);
}
