package com.krillion.question;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;

public interface QuestionValidAnswerRepository
        extends JpaRepository<QuestionValidAnswer, QuestionValidAnswerId> {

    // Is a guess correct?  ->  existsById(new QuestionValidAnswerId(questionId, mediaType, tmdbId))

    long countByIdQuestionId(Long questionId);

    List<QuestionValidAnswer> findByIdQuestionId(Long questionId);

    /** Used by the local (no TMDB) search: every stored answer of a type whose title contains the text. */
    List<QuestionValidAnswer> findByIdMediaTypeAndTitleContainingIgnoreCase(String mediaType, String title);

    /** Total TMDB popularity of all valid answers of a question (null if it has none). */
    @Query("select sum(a.popularity) from QuestionValidAnswer a where a.id.questionId = :questionId")
    BigDecimal sumPopularity(@Param("questionId") Long questionId);
}
