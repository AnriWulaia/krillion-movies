package com.krillion.generation;

import com.krillion.daily.DailySetQuestionRepository;
import com.krillion.daily.DailySetRepository;
import com.krillion.question.QuestionRepository;
import com.krillion.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TmdbQuestionGeneratorIntegrationTest extends IntegrationTestBase {

    @Autowired DailySetRepository dailySets;
    @Autowired DailySetQuestionRepository dailySetQuestions;
    @Autowired QuestionRepository questions;
    @Autowired TransactionTemplate tx;

    private final GeneratorProperties props =
            new GeneratorProperties(true, 6, 3, 3000, 90, 6, Duration.ZERO, Duration.ofSeconds(5));

    private TmdbQuestionGenerator generator() {
        return new TmdbQuestionGenerator(new QuestionFactory(new FakeCatalog(), props), props, dailySets,
                dailySetQuestions, questions, jdbc, tx);
    }

    @Test
    void createsADayOfSevenPromptsWithEveryAnswerStored() {
        LocalDate day = LocalDate.of(2026, 6, 1);
        generator().createFor(day);

        Long setId = dailySets.findByPlayDate(day).orElseThrow().getId();
        assertThat(dailySetQuestions.findByIdDailySetIdOrderByIdPositionAsc(setId)).hasSize(7);

        List<String> anchors = jdbc.queryForList("SELECT anchor_key FROM question", String.class);
        assertThat(anchors).hasSize(7).doesNotHaveDuplicates();

        // every question's answer rows match its count
        Integer mismatches = jdbc.queryForObject("""
                SELECT count(*) FROM question q
                WHERE q.valid_answer_count <> (SELECT count(*) FROM question_valid_answer a WHERE a.question_id = q.id)
                   OR q.valid_answer_count = 0""", Integer.class);
        assertThat(mismatches).isZero();
    }

    @Test
    void doesNothingWhenTheDayExists() {
        LocalDate day = LocalDate.of(2026, 6, 1);
        generator().createFor(day);
        generator().createFor(day);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM daily_set", Integer.class)).isEqualTo(1);
    }

    @Test
    void theNextDayAsksAboutOtherThings() {
        generator().createFor(LocalDate.of(2026, 6, 1));
        generator().createFor(LocalDate.of(2026, 6, 2));
        List<String> anchors = jdbc.queryForList("SELECT anchor_key FROM question", String.class);
        assertThat(anchors).hasSize(14).doesNotHaveDuplicates();
    }
}
