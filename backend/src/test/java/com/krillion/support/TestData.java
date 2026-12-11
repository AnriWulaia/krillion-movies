package com.krillion.support;

import com.krillion.daily.DailySet;
import com.krillion.daily.DailySetQuestion;
import com.krillion.daily.DailySetQuestionRepository;
import com.krillion.daily.DailySetRepository;
import com.krillion.player.PlayerService;
import com.krillion.question.Question;
import com.krillion.question.QuestionRepository;
import com.krillion.question.QuestionValidAnswer;
import com.krillion.question.QuestionValidAnswerRepository;
import com.krillion.question.RuleType;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Small builders for questions, daily sets and players in integration tests. */
@Component
public class TestData {

    public record Answer(long tmdbId, String title, double popularity) {
    }

    private final QuestionRepository questions;
    private final QuestionValidAnswerRepository validAnswers;
    private final DailySetRepository dailySets;
    private final DailySetQuestionRepository dailySetQuestions;
    private final PlayerService players;

    public TestData(QuestionRepository questions, QuestionValidAnswerRepository validAnswers,
                    DailySetRepository dailySets, DailySetQuestionRepository dailySetQuestions,
                    PlayerService players) {
        this.questions = questions;
        this.validAnswers = validAnswers;
        this.dailySets = dailySets;
        this.dailySetQuestions = dailySetQuestions;
        this.players = players;
    }

    public static Answer answer(long tmdbId, String title, double popularity) {
        return new Answer(tmdbId, title, popularity);
    }

    public Question question(String text, String acceptedType, List<Answer> answers) {
        Question q = questions.save(new Question(text, RuleType.STUDIO, "{}", acceptedType,
                "test", UUID.randomUUID().toString(), answers.size()));
        for (Answer a : answers) {
            validAnswers.save(new QuestionValidAnswer(q.getId(), acceptedType, a.tmdbId(), a.title(), 2000,
                    BigDecimal.valueOf(a.popularity())));
        }
        return q;
    }

    /** A daily set for that date with the questions at positions 1, 2, 3, ... */
    public DailySet dailySet(LocalDate date, Question... inOrder) {
        DailySet set = dailySets.save(new DailySet(date));
        for (int i = 0; i < inOrder.length; i++) {
            dailySetQuestions.save(new DailySetQuestion(set.getId(), i + 1, inOrder[i].getId()));
        }
        return set;
    }

    public UUID player() {
        return players.getOrCreate(UUID.randomUUID()).getId();
    }
}
