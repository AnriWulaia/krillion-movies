package com.krillion.daily;

import com.krillion.attempt.AttemptRepository;
import com.krillion.attempt.AttemptStatus;
import com.krillion.attempt.AttemptTimer;
import com.krillion.attempt.QuestionAttempt;
import com.krillion.question.QuestionValidAnswer;
import com.krillion.question.QuestionValidAnswerRepository;
import com.krillion.scoring.AnswerStat;
import com.krillion.scoring.AnswerStatRepository;
import com.krillion.scoring.ScoringService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Closes a finished day. During the day, points are provisional: they are worked out from the
 * counts at the moment of answering, so the first player to give a popular answer is scored
 * as if it were rare. Once the day is over every solve is scored again with the final counts,
 * so everyone who gave the same answer gets the same points.
 */
@Service
public class DailyFinalizer {

    public enum Outcome {
        FINALIZED,
        ALREADY_FINALIZED,
        /** Someone's clock is still running (a question started just before midnight): try later. */
        STILL_RUNNING
    }

    private static final Logger log = LoggerFactory.getLogger(DailyFinalizer.class);

    private final Clock clock;
    private final AttemptTimer timer;
    private final ScoringService scoring;
    private final DailySetRepository dailySets;
    private final DailySetQuestionRepository dailySetQuestions;
    private final AttemptRepository attempts;
    private final AnswerStatRepository answerStats;
    private final QuestionValidAnswerRepository validAnswers;

    public DailyFinalizer(Clock clock, AttemptTimer timer, ScoringService scoring,
                          DailySetRepository dailySets, DailySetQuestionRepository dailySetQuestions,
                          AttemptRepository attempts, AnswerStatRepository answerStats,
                          QuestionValidAnswerRepository validAnswers) {
        this.clock = clock;
        this.timer = timer;
        this.scoring = scoring;
        this.dailySets = dailySets;
        this.dailySetQuestions = dailySetQuestions;
        this.attempts = attempts;
        this.answerStats = answerStats;
        this.validAnswers = validAnswers;
    }

    @Transactional
    public Outcome finalizeSet(Long dailySetId) {
        DailySet set = dailySets.findById(dailySetId).orElseThrow();
        if (set.getStatus() == DailySetStatus.FINALIZED) {
            return Outcome.ALREADY_FINALIZED;
        }
        Instant now = clock.instant();
        List<DailySetQuestion> entries = dailySetQuestions.findByIdDailySetIdOrderByIdPositionAsc(set.getId());

        // load everything first: if any clock is still running, leave the whole day untouched
        Map<Long, List<QuestionAttempt>> attemptsByQuestion = new HashMap<>();
        for (DailySetQuestion entry : entries) {
            List<QuestionAttempt> list = attempts.findByPlayDateAndQuestionId(set.getPlayDate(), entry.getQuestionId());
            for (QuestionAttempt a : list) {
                if (a.isInProgress() && !timer.isExpired(a.getDeadlineAt(), now)) {
                    return Outcome.STILL_RUNNING;
                }
            }
            attemptsByQuestion.put(entry.getQuestionId(), list);
        }

        int rescored = 0;
        for (DailySetQuestion entry : entries) {
            rescored += finalizeQuestion(entry.getQuestionId(), attemptsByQuestion.get(entry.getQuestionId()), now);
        }
        set.markFinalized();
        log.info("Finalized the daily set for {}: {} attempts scored", set.getPlayDate(), rescored);
        return Outcome.FINALIZED;
    }

    private int finalizeQuestion(Long questionId, List<QuestionAttempt> list, Instant now) {
        Map<String, Integer> picks = new HashMap<>();
        long totalSolves = 0;
        for (AnswerStat s : answerStats.findByIdQuestionId(questionId)) {
            picks.put(key(s.getId().mediaType(), s.getId().tmdbId()), s.getPickCount());
            totalSolves += s.getPickCount();
        }
        Map<String, Double> popularity = new HashMap<>();
        double popularitySum = 0;
        for (QuestionValidAnswer a : validAnswers.findByIdQuestionId(questionId)) {
            double p = a.getPopularity().doubleValue();
            popularity.put(key(a.getId().mediaType(), a.getId().tmdbId()), p);
            popularitySum += p;
        }

        for (QuestionAttempt a : list) {
            if (a.isInProgress()) {
                a.markExpired(now);   // time ran out and nobody touched the attempt again
            }
            if (a.getStatus() == AttemptStatus.SOLVED) {
                String k = key(a.getSolvedMediaType(), a.getSolvedTmdbId());
                long pickCount = picks.getOrDefault(k, 1);
                a.setPointsFinal(scoring.points(pickCount, Math.max(totalSolves, pickCount),
                        popularity.getOrDefault(k, 0.0), popularitySum));
            } else {
                a.setPointsFinal(0);
            }
        }
        return list.size();
    }

    private static String key(String mediaType, long tmdbId) {
        return mediaType + ":" + tmdbId;
    }
}
