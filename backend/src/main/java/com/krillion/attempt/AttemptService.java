package com.krillion.attempt;

import com.krillion.attempt.dto.GuessResponse;
import com.krillion.attempt.dto.StartResponse;
import com.krillion.common.BadRequestException;
import com.krillion.common.ConflictException;
import com.krillion.common.NotFoundException;
import com.krillion.common.TooManyRequestsException;
import com.krillion.config.GameProperties;
import com.krillion.daily.DailySet;
import com.krillion.daily.DailySetQuestion;
import com.krillion.daily.DailySetQuestionId;
import com.krillion.daily.DailySetQuestionRepository;
import com.krillion.daily.DailySetRepository;
import com.krillion.daily.GameDay;
import com.krillion.question.Question;
import com.krillion.question.QuestionRepository;
import com.krillion.question.QuestionValidAnswer;
import com.krillion.question.QuestionValidAnswerId;
import com.krillion.question.QuestionValidAnswerRepository;
import com.krillion.question.TmdbType;
import com.krillion.scoring.AnswerStat;
import com.krillion.scoring.AnswerStatId;
import com.krillion.scoring.AnswerStatRepository;
import com.krillion.scoring.ScoringService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/**
 * The heart of the game: starting a question (the timer) and guessing (validity, +2 s on a wrong
 * guess, points on a correct one). Every public method is one database transaction.
 */
@Service
public class AttemptService {

    private final GameDay gameDay;
    private final Clock clock;
    private final GameProperties props;
    private final AttemptTimer timer;
    private final ScoringService scoring;
    private final DailySetRepository dailySets;
    private final DailySetQuestionRepository dailySetQuestions;
    private final QuestionRepository questions;
    private final QuestionValidAnswerRepository validAnswers;
    private final AttemptRepository attempts;
    private final GuessRepository guesses;
    private final AnswerStatRepository answerStats;

    public AttemptService(GameDay gameDay,
                          Clock clock,
                          GameProperties props,
                          AttemptTimer timer,
                          ScoringService scoring,
                          DailySetRepository dailySets,
                          DailySetQuestionRepository dailySetQuestions,
                          QuestionRepository questions,
                          QuestionValidAnswerRepository validAnswers,
                          AttemptRepository attempts,
                          GuessRepository guesses,
                          AnswerStatRepository answerStats) {
        this.gameDay = gameDay;
        this.clock = clock;
        this.props = props;
        this.timer = timer;
        this.scoring = scoring;
        this.dailySets = dailySets;
        this.dailySetQuestions = dailySetQuestions;
        this.questions = questions;
        this.validAnswers = validAnswers;
        this.attempts = attempts;
        this.guesses = guesses;
        this.answerStats = answerStats;
    }

    // ---- start -----------------------------------------------------------------------

    /**
     * Starts the 30-second timer for this player and question. Calling it again does not
     * restart anything: it returns the attempt as it is now.
     */
    @Transactional
    public StartResponse start(UUID playerId, Long questionId) {
        Instant now = clock.instant();
        TodaysQuestion todays = loadTodaysQuestion(questionId);

        int position = todays.entry().getPosition();
        if (props.sequential() && position > 1) {
            requirePreviousFinished(playerId, todays.set().getId(), position, now);
        }

        QuestionAttempt attempt = attempts.findByPlayerIdAndQuestionId(playerId, questionId).orElse(null);
        if (attempt == null) {
            // "insert if absent" is safe when two start requests arrive at the same moment
            attempts.insertIfAbsent(playerId, questionId, todays.set().getPlayDate(),
                    now, timer.initialDeadline(now));
            attempt = attempts.findByPlayerIdAndQuestionId(playerId, questionId).orElseThrow();
        }
        expireIfOverdue(attempt, now);
        return StartResponse.of(attempt, now, props.maxBonuses());
    }

    // ---- guess -----------------------------------------------------------------------

    @Transactional
    public GuessResponse guess(UUID playerId, Long questionId, String rawMediaType, Long tmdbId) {
        Instant now = clock.instant();
        String mediaType = parseType(rawMediaType).value();

        // lock the attempt row: two guesses for the same attempt are handled one after the other
        QuestionAttempt attempt = attempts.findForUpdate(playerId, questionId)
                .orElseThrow(() -> new ConflictException("Start the question before guessing"));

        // the attempt's own day, not today: a question started at 23:59:50 can still be
        // answered at 00:00:05, its timer decides
        Question question = loadQuestion(questionId, attempt.getPlayDate()).question();
        String accepted = question.getAcceptedType();
        if (!mediaType.equals(accepted)) {
            throw new BadRequestException("This question accepts only " + accepted + " answers");
        }

        if (attempt.getStatus() == AttemptStatus.SOLVED) {
            return GuessResponse.alreadySolved(attempt.getPoints());
        }
        expireIfOverdue(attempt, now);
        if (attempt.getStatus() == AttemptStatus.EXPIRED) {
            return GuessResponse.expired();
        }

        if (guesses.countByAttemptId(attempt.getId()) >= props.maxGuessesPerQuestion()) {
            throw new TooManyRequestsException("Too many guesses for this question");
        }
        // stops scripts from trying hundreds of answers in a few seconds; the row lock above
        // means two guesses sent at once are checked one after the other
        Instant lastGuess = guesses.lastGuessAt(attempt.getId());
        if (lastGuess != null && Duration.between(lastGuess, now).toMillis() < props.minGuessIntervalMs()) {
            throw new TooManyRequestsException("Too fast: wait a moment between guesses");
        }

        Optional<QuestionValidAnswer> answer =
                validAnswers.findById(new QuestionValidAnswerId(questionId, mediaType, tmdbId));

        // the same guess twice is ignored: no penalty and no extra time
        boolean isNewGuess = guesses.insertIfAbsent(attempt.getId(), mediaType, tmdbId, answer.isPresent(), now) == 1;
        if (!isNewGuess) {
            return GuessResponse.duplicate(now, attempt, props.maxBonuses());
        }

        if (answer.isPresent()) {
            return solve(attempt, answer.get(), now);
        }
        return wrong(attempt, now);
    }

    private GuessResponse solve(QuestionAttempt attempt, QuestionValidAnswer answer, Instant now) {
        Long questionId = answer.getId().questionId();
        String mediaType = answer.getId().mediaType();
        Long tmdbId = answer.getId().tmdbId();

        // count this solve first, so the player is part of the numbers that decide the points
        answerStats.increment(questionId, mediaType, tmdbId);
        long pickCount = answerStats.findById(new AnswerStatId(questionId, mediaType, tmdbId))
                .map(AnswerStat::getPickCount)
                .orElse(0);
        long totalSolves = answerStats.totalSolves(questionId);
        BigDecimal popularitySum = validAnswers.sumPopularity(questionId);

        double popularity = answer.getPopularity().doubleValue();
        double sum = popularitySum == null ? 0.0 : popularitySum.doubleValue();
        int points = scoring.points(pickCount, totalSolves, popularity, sum);
        double sharePercent = scoring.sharePercent(pickCount, totalSolves, popularity, sum);

        attempt.markSolved(mediaType, tmdbId, points, now);
        return GuessResponse.correct(points, sharePercent);
    }

    private GuessResponse wrong(QuestionAttempt attempt, Instant now) {
        AttemptTimer.Extension extension =
                timer.afterWrongGuess(attempt.getDeadlineAt(), attempt.getBonusesUsed());
        attempt.recordWrongGuess(extension.deadline(), extension.bonusesUsed());
        return GuessResponse.wrong(now, attempt, props.maxBonuses());
    }

    // ---- helpers ---------------------------------------------------------------------

    private record TodaysQuestion(DailySet set, DailySetQuestion entry, Question question) {
    }

    /** A question can only be started if it is part of today's set. */
    private TodaysQuestion loadTodaysQuestion(Long questionId) {
        return loadQuestion(questionId, gameDay.today());
    }

    private TodaysQuestion loadQuestion(Long questionId, LocalDate date) {
        DailySet set = dailySets.findByPlayDate(date)
                .orElseThrow(() -> new NotFoundException("There is no daily set for " + date));
        DailySetQuestion entry = dailySetQuestions.findByIdDailySetIdAndQuestionId(set.getId(), questionId)
                .orElseThrow(() -> new NotFoundException("Question " + questionId + " is not part of the set for " + date));
        Question question = questions.findById(questionId)
                .orElseThrow(() -> new NotFoundException("Question " + questionId + " does not exist"));
        return new TodaysQuestion(set, entry, question);
    }

    /** Question N can only be started once question N-1 is solved or out of time. */
    private void requirePreviousFinished(UUID playerId, Long dailySetId, int position, Instant now) {
        DailySetQuestion previous = dailySetQuestions
                .findById(new DailySetQuestionId(dailySetId, (short) (position - 1)))
                .orElseThrow();
        QuestionAttempt previousAttempt = attempts
                .findByPlayerIdAndQuestionId(playerId, previous.getQuestionId())
                .orElse(null);
        boolean finished = previousAttempt != null
                && (!previousAttempt.isInProgress()
                || timer.isExpired(previousAttempt.getDeadlineAt(), now));
        if (!finished) {
            throw new ConflictException("Finish question " + (position - 1) + " first");
        }
    }

    /** Time ran out and nobody touched the attempt since: record it as expired now. */
    private void expireIfOverdue(QuestionAttempt attempt, Instant now) {
        if (attempt.isInProgress() && timer.isExpired(attempt.getDeadlineAt(), now)) {
            attempt.markExpired(now);
        }
    }

    private static TmdbType parseType(String rawMediaType) {
        try {
            return TmdbType.fromValue(rawMediaType.trim());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("mediaType must be movie, tv or person");
        }
    }
}
