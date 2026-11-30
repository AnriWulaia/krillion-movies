package com.krillion.daily;

import com.krillion.attempt.AttemptRepository;
import com.krillion.attempt.AttemptTimer;
import com.krillion.attempt.QuestionAttempt;
import com.krillion.common.NotFoundException;
import com.krillion.config.GameProperties;
import com.krillion.daily.dto.DailyQuestionDto;
import com.krillion.daily.dto.DailyQuestionDto.State;
import com.krillion.daily.dto.DailyResponse;
import com.krillion.question.Question;
import com.krillion.question.QuestionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class DailyService {

    private final GameDay gameDay;
    private final Clock clock;
    private final GameProperties gameProperties;
    private final AttemptTimer timer;
    private final DailySetRepository dailySets;
    private final DailySetQuestionRepository dailySetQuestions;
    private final QuestionRepository questions;
    private final AttemptRepository attempts;

    public DailyService(GameDay gameDay,
                        Clock clock,
                        GameProperties gameProperties,
                        AttemptTimer timer,
                        DailySetRepository dailySets,
                        DailySetQuestionRepository dailySetQuestions,
                        QuestionRepository questions,
                        AttemptRepository attempts) {
        this.gameDay = gameDay;
        this.clock = clock;
        this.gameProperties = gameProperties;
        this.timer = timer;
        this.dailySets = dailySets;
        this.dailySetQuestions = dailySetQuestions;
        this.questions = questions;
        this.attempts = attempts;
    }

    /** Today's 7 questions and this player's state on each. Read-only. */
    @Transactional(readOnly = true)
    public DailyResponse getDaily(UUID playerId) {
        Instant now = clock.instant();
        LocalDate today = gameDay.today();

        DailySet set = dailySets.findByPlayDate(today)
                .orElseThrow(() -> new NotFoundException("There is no daily set for " + today));
        List<DailySetQuestion> entries =
                dailySetQuestions.findByIdDailySetIdOrderByIdPositionAsc(set.getId());

        Map<Long, Question> questionsById = questions
                .findAllById(entries.stream().map(DailySetQuestion::getQuestionId).toList())
                .stream()
                .collect(Collectors.toMap(Question::getId, Function.identity()));
        Map<Long, QuestionAttempt> attemptsByQuestion = attempts
                .findByPlayerIdAndPlayDate(playerId, today)
                .stream()
                .collect(Collectors.toMap(QuestionAttempt::getQuestionId, Function.identity()));

        List<DailyQuestionDto> dtos = entries.stream()
                .map(entry -> toDto(entry,
                        questionsById.get(entry.getQuestionId()),
                        attemptsByQuestion.get(entry.getQuestionId()),
                        now))
                .toList();
        return new DailyResponse(today, now, dtos);
    }

    private DailyQuestionDto toDto(DailySetQuestion entry, Question question,
                                   QuestionAttempt attempt, Instant now) {
        long id = question.getId();
        int position = entry.getPosition();
        String text = question.getText();
        String type = question.getAcceptedType();

        if (attempt == null) {
            return new DailyQuestionDto(id, position, text, type, State.NOT_STARTED,
                    null, null, null, null);
        }
        return switch (attempt.getStatus()) {
            case SOLVED -> new DailyQuestionDto(id, position, text, type, State.SOLVED,
                    attempt.getPoints(), null, null, null);
            case EXPIRED -> expired(id, position, text, type);
            case IN_PROGRESS -> timer.isExpired(attempt.getDeadlineAt(), now)
                    // the time ran out but nobody has touched the attempt since: report it as expired
                    ? expired(id, position, text, type)
                    : new DailyQuestionDto(id, position, text, type, State.IN_PROGRESS,
                            null, attempt.getDeadlineAt(), attempt.getBonusesUsed(),
                            gameProperties.maxBonuses());
        };
    }

    private static DailyQuestionDto expired(long id, int position, String text, String type) {
        return new DailyQuestionDto(id, position, text, type, State.EXPIRED, 0, null, null, null);
    }
}
