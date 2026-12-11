package com.krillion.history;

import com.krillion.attempt.AttemptRepository;
import com.krillion.attempt.AttemptStatus;
import com.krillion.attempt.AttemptTimer;
import com.krillion.attempt.QuestionAttempt;
import com.krillion.daily.DailySet;
import com.krillion.daily.DailySetQuestion;
import com.krillion.daily.DailySetQuestionRepository;
import com.krillion.daily.DailySetRepository;
import com.krillion.daily.DailySetStatus;
import com.krillion.daily.GameDay;
import com.krillion.history.dto.HistoryResponse;
import com.krillion.history.dto.HistoryResponse.Answer;
import com.krillion.history.dto.HistoryResponse.BestDay;
import com.krillion.history.dto.HistoryResponse.Day;
import com.krillion.history.dto.HistoryResponse.Item;
import com.krillion.history.dto.HistoryResponse.Summary;
import com.krillion.question.Question;
import com.krillion.question.QuestionRepository;
import com.krillion.question.QuestionValidAnswerId;
import com.krillion.question.QuestionValidAnswerRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class HistoryService {

    public static final int MAX_DAYS = 365;

    /** Points that count for an attempt: final once the day is closed, provisional before. */
    private static final String POINTS_SQL =
            "case when status = 'SOLVED' then coalesce(points_final, points_provisional) else 0 end";

    private final Clock clock;
    private final GameDay gameDay;
    private final AttemptTimer timer;
    private final AttemptRepository attempts;
    private final DailySetRepository dailySets;
    private final DailySetQuestionRepository dailySetQuestions;
    private final QuestionRepository questions;
    private final QuestionValidAnswerRepository validAnswers;
    private final JdbcTemplate jdbc;

    public HistoryService(Clock clock, GameDay gameDay, AttemptTimer timer, AttemptRepository attempts,
                          DailySetRepository dailySets, DailySetQuestionRepository dailySetQuestions,
                          QuestionRepository questions, QuestionValidAnswerRepository validAnswers,
                          JdbcTemplate jdbc) {
        this.clock = clock;
        this.gameDay = gameDay;
        this.timer = timer;
        this.attempts = attempts;
        this.dailySets = dailySets;
        this.dailySetQuestions = dailySetQuestions;
        this.questions = questions;
        this.validAnswers = validAnswers;
        this.jdbc = jdbc;
    }

    /** @param days how many days back to list, today included (1 to MAX_DAYS) */
    @Transactional(readOnly = true)
    public HistoryResponse history(UUID playerId, int days) {
        int window = Math.clamp(days, 1, MAX_DAYS);
        LocalDate from = gameDay.today().minusDays(window - 1L);
        Instant now = clock.instant();

        Map<LocalDate, List<QuestionAttempt>> byDate = attempts
                .findByPlayerIdAndPlayDateGreaterThanEqualOrderByPlayDateDesc(playerId, from).stream()
                .collect(Collectors.groupingBy(QuestionAttempt::getPlayDate, LinkedHashMap::new, Collectors.toList()));

        List<Day> list = new ArrayList<>();
        for (Map.Entry<LocalDate, List<QuestionAttempt>> e : byDate.entrySet()) {
            list.add(day(e.getKey(), e.getValue(), now));
        }
        return new HistoryResponse(summary(playerId), list);
    }

    private Day day(LocalDate date, List<QuestionAttempt> dayAttempts, Instant now) {
        DailySet set = dailySets.findByPlayDate(date).orElseThrow();
        Map<Long, Integer> positions = dailySetQuestions.findByIdDailySetIdOrderByIdPositionAsc(set.getId()).stream()
                .collect(Collectors.toMap(DailySetQuestion::getQuestionId, q -> (int) q.getPosition()));
        Map<Long, Question> byId = questions.findAllById(dayAttempts.stream().map(QuestionAttempt::getQuestionId).toList())
                .stream().collect(Collectors.toMap(Question::getId, Function.identity()));

        List<Item> items = new ArrayList<>();
        long points = 0;
        int solved = 0;
        for (QuestionAttempt a : dayAttempts) {
            Question q = byId.get(a.getQuestionId());
            String state = a.getStatus().name();
            if (a.getStatus() == AttemptStatus.IN_PROGRESS && timer.isExpired(a.getDeadlineAt(), now)) {
                state = AttemptStatus.EXPIRED.name();
            }
            Answer answer = null;
            int itemPoints = 0;
            if (a.getStatus() == AttemptStatus.SOLVED) {
                itemPoints = a.getPoints();
                points += itemPoints;
                solved++;
                answer = validAnswers.findById(new QuestionValidAnswerId(a.getQuestionId(), a.getSolvedMediaType(),
                                a.getSolvedTmdbId()))
                        .map(v -> new Answer(a.getSolvedMediaType(), a.getSolvedTmdbId(), v.getTitle()))
                        .orElse(null);
            }
            items.add(new Item(positions.getOrDefault(a.getQuestionId(), 0), q.getText(), q.getAcceptedType(),
                    state, itemPoints, answer));
        }
        items.sort(Comparator.comparingInt(Item::position));
        return new Day(date, set.getStatus() == DailySetStatus.FINALIZED, points, solved, positions.size(), items);
    }

    private Summary summary(UUID playerId) {
        Summary totals = jdbc.queryForObject("""
                select count(distinct play_date)                       as days,
                       coalesce(sum(%s), 0)                             as points,
                       count(*) filter (where status = 'SOLVED')        as solved,
                       count(*)                                         as answered
                from question_attempt where player_id = ?
                """.formatted(POINTS_SQL),
                (rs, n) -> {
                    int daysPlayed = rs.getInt("days");
                    long total = rs.getLong("points");
                    return new Summary(daysPlayed, total, rs.getInt("solved"), rs.getInt("answered"),
                            daysPlayed == 0 ? 0 : Math.round(total * 10.0 / daysPlayed) / 10.0, null);
                }, playerId);

        List<BestDay> best = jdbc.query("""
                select play_date, sum(%s) as points from question_attempt
                where player_id = ? group by play_date
                order by points desc, play_date desc limit 1
                """.formatted(POINTS_SQL),
                (rs, n) -> new BestDay(rs.getObject("play_date", LocalDate.class), rs.getLong("points")), playerId);

        return new Summary(totals.daysPlayed(), totals.totalPoints(), totals.solved(), totals.answered(),
                totals.averagePerDay(), best.isEmpty() ? null : best.getFirst());
    }
}
