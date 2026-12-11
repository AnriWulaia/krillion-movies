package com.krillion.attempt;

import com.krillion.attempt.dto.GuessResponse;
import com.krillion.attempt.dto.GuessResponse.Result;
import com.krillion.attempt.dto.StartResponse;
import com.krillion.common.BadRequestException;
import com.krillion.common.ConflictException;
import com.krillion.common.NotFoundException;
import com.krillion.common.TooManyRequestsException;
import com.krillion.question.Question;
import com.krillion.support.IntegrationTestBase;
import com.krillion.support.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static com.krillion.support.TestData.answer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Start and guess against a real database: timer, order, bonuses, duplicates, scoring, races. */
class AttemptServiceIntegrationTest extends IntegrationTestBase {

    // TMDB ids of the valid answers to question 1
    private static final long INCEPTION = 27205;   // very popular: a common answer
    private static final long MEMENTO = 77;        // much less popular: a rare answer

    @Autowired
    private AttemptService service;
    @Autowired
    private AttemptRepository attempts;
    @Autowired
    private TestData data;

    private Question q1;
    private Question q2;
    private Question q3;
    private UUID player;

    @BeforeEach
    void todaysSet() {
        q1 = data.question("Name a Nolan film", "movie",
                List.of(answer(INCEPTION, "Inception", 90), answer(MEMENTO, "Memento", 10)));
        q2 = data.question("Name an Inception actor", "person",
                List.of(answer(6193, "Leonardo DiCaprio", 100)));
        q3 = data.question("Name a Pixar film", "movie",
                List.of(answer(862, "Toy Story", 100)));
        data.dailySet(LocalDate.ofInstant(START, ZoneOffset.UTC), q1, q2, q3);
        player = data.player();
    }

    private GuessResponse guess(Question q, long tmdbId) {
        return service.guess(player, q.getId(), q.getAcceptedType(), tmdbId);
    }

    /** Guesses must be at least 500 ms apart. */
    private void pause() {
        clock.advance(Duration.ofMillis(600));
    }

    @Nested
    class Start {

        @Test
        void givesThirtySeconds() {
            StartResponse s = service.start(player, q1.getId());

            assertThat(s.state()).isEqualTo(AttemptStatus.IN_PROGRESS);
            assertThat(s.deadlineAt()).isEqualTo(START.plusSeconds(30));
            assertThat(s.bonusesUsed()).isZero();
        }

        @Test
        void startingAgainKeepsTheOriginalDeadline() {
            service.start(player, q1.getId());
            clock.advance(Duration.ofSeconds(10));

            StartResponse again = service.start(player, q1.getId());

            assertThat(again.deadlineAt()).isEqualTo(START.plusSeconds(30));
            assertThat(attempts.count()).isEqualTo(1);
        }

        @Test
        void startingAfterTheDeadlineReportsExpired() {
            service.start(player, q1.getId());
            clock.advance(Duration.ofSeconds(32));

            assertThat(service.start(player, q1.getId()).state()).isEqualTo(AttemptStatus.EXPIRED);
        }

        @Test
        void questionsMustBePlayedInOrder() {
            assertThatThrownBy(() -> service.start(player, q2.getId()))
                    .isInstanceOf(ConflictException.class)
                    .hasMessageContaining("question 1");
        }

        @Test
        void nextQuestionOpensOnceThePreviousIsSolved() {
            service.start(player, q1.getId());
            assertThatThrownBy(() -> service.start(player, q2.getId())).isInstanceOf(ConflictException.class);

            guess(q1, INCEPTION);

            assertThat(service.start(player, q2.getId()).state()).isEqualTo(AttemptStatus.IN_PROGRESS);
        }

        @Test
        void nextQuestionOpensOnceThePreviousRanOutOfTime() {
            service.start(player, q1.getId());
            clock.advance(Duration.ofSeconds(31).plusMillis(1)); // past 30 s and the 1 s grace

            assertThat(service.start(player, q2.getId()).state()).isEqualTo(AttemptStatus.IN_PROGRESS);
        }

        @Test
        void aQuestionFromAnotherDayIsNotPlayable() {
            clock.advance(Duration.ofDays(1)); // tomorrow has no set

            assertThatThrownBy(() -> service.start(player, q1.getId())).isInstanceOf(NotFoundException.class);
        }

        @Test
        void playersHaveTheirOwnTimers() {
            service.start(player, q1.getId());
            clock.advance(Duration.ofSeconds(20));
            UUID other = data.player();

            assertThat(service.start(other, q1.getId()).deadlineAt()).isEqualTo(START.plusSeconds(50));
        }
    }

    @Nested
    class Guess {

        @Test
        void guessingBeforeStartingIsRefused() {
            assertThatThrownBy(() -> guess(q1, INCEPTION)).isInstanceOf(ConflictException.class);
        }

        @Test
        void wrongMediaTypeIsRefused() {
            service.start(player, q1.getId());

            assertThatThrownBy(() -> service.guess(player, q1.getId(), "person", 6193L))
                    .isInstanceOf(BadRequestException.class);
        }

        @Test
        void wrongGuessAddsTwoSeconds() {
            service.start(player, q1.getId());

            GuessResponse g = guess(q1, 603);

            assertThat(g.result()).isEqualTo(Result.WRONG);
            assertThat(g.deadlineAt()).isEqualTo(START.plusSeconds(32));
            assertThat(g.bonusesUsed()).isEqualTo(1);
        }

        @Test
        void onlyFiveWrongGuessesAddTime() {
            service.start(player, q1.getId());
            for (long id = 1000; id < 1007; id++) {
                guess(q1, id);
                pause();
            }

            QuestionAttempt a = attempts.findByPlayerIdAndQuestionId(player, q1.getId()).orElseThrow();
            assertThat(a.getDeadlineAt()).isEqualTo(START.plusSeconds(40));
            assertThat(a.getBonusesUsed()).isEqualTo(5);
            assertThat(a.getWrongGuessCount()).isEqualTo(7);
        }

        @Test
        void theSameWrongGuessTwiceCountsOnce() {
            service.start(player, q1.getId());
            guess(q1, 603);
            pause();

            GuessResponse again = guess(q1, 603);

            assertThat(again.result()).isEqualTo(Result.DUPLICATE_GUESS);
            assertThat(again.bonusesUsed()).isEqualTo(1);
            assertThat(again.deadlineAt()).isEqualTo(START.plusSeconds(32));
        }

        @Test
        void guessesLessThanHalfASecondApartAreRefused() {
            service.start(player, q1.getId());
            guess(q1, 603);
            clock.advance(Duration.ofMillis(300));

            assertThatThrownBy(() -> guess(q1, 604)).isInstanceOf(TooManyRequestsException.class);
            QuestionAttempt a = attempts.findByPlayerIdAndQuestionId(player, q1.getId()).orElseThrow();
            assertThat(a.getWrongGuessCount()).isEqualTo(1); // the refused guess left no trace
        }

        @Test
        void aGuessAfterHalfASecondIsAccepted() {
            service.start(player, q1.getId());
            guess(q1, 603);
            clock.advance(Duration.ofMillis(500));

            assertThat(guess(q1, 604).result()).isEqualTo(Result.WRONG);
        }

        @Test
        void correctGuessSolvesAndScores() {
            service.start(player, q1.getId());

            GuessResponse g = guess(q1, MEMENTO);

            assertThat(g.result()).isEqualTo(Result.CORRECT);
            assertThat(g.points()).isBetween(10, 100);
            QuestionAttempt a = attempts.findByPlayerIdAndQuestionId(player, q1.getId()).orElseThrow();
            assertThat(a.getStatus()).isEqualTo(AttemptStatus.SOLVED);
            assertThat(a.getSolvedTmdbId()).isEqualTo(MEMENTO);
            assertThat(a.getPoints()).isEqualTo(g.points());
            assertThat(pickCount(q1, MEMENTO)).isEqualTo(1);
        }

        @Test
        void guessingAfterSolvingChangesNothing() {
            service.start(player, q1.getId());
            int points = guess(q1, MEMENTO).points();

            GuessResponse g = guess(q1, INCEPTION);

            assertThat(g.result()).isEqualTo(Result.ALREADY_SOLVED);
            assertThat(g.points()).isEqualTo(points);
            assertThat(pickCount(q1, INCEPTION)).isZero();
        }

        @Test
        void aGuessWithinTheGracePeriodStillCounts() {
            service.start(player, q1.getId());
            clock.advance(Duration.ofSeconds(30).plusMillis(900));

            assertThat(guess(q1, INCEPTION).result()).isEqualTo(Result.CORRECT);
        }

        @Test
        void aGuessAfterTheGracePeriodIsExpired() {
            service.start(player, q1.getId());
            clock.advance(Duration.ofSeconds(31).plusMillis(1));

            assertThat(guess(q1, INCEPTION).result()).isEqualTo(Result.EXPIRED);
            assertThat(attempts.findByPlayerIdAndQuestionId(player, q1.getId()).orElseThrow().getStatus())
                    .isEqualTo(AttemptStatus.EXPIRED);
            assertThat(pickCount(q1, INCEPTION)).isZero();
        }

        @Test
        void aQuestionStartedBeforeMidnightCanBeAnsweredAfterIt() {
            clock.set(START.atZone(ZoneOffset.UTC).toLocalDate().atTime(23, 59, 50).toInstant(ZoneOffset.UTC));
            service.start(player, q1.getId());
            clock.advance(Duration.ofSeconds(15));   // 00:00:05 the next day, which has no set

            assertThat(guess(q1, INCEPTION).result()).isEqualTo(Result.CORRECT);
        }

        @Test
        void rareAnswersScoreMoreThanCommonOnes() {
            service.start(player, q1.getId());
            int rare = guess(q1, MEMENTO).points();

            UUID other = data.player();
            service.start(other, q1.getId());
            int common = service.guess(other, q1.getId(), "movie", INCEPTION).points();

            assertThat(rare).isGreaterThan(common);
        }

        @Test
        void answersGetCommonerAsMorePlayersPickThem() {
            List<Integer> points = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                UUID p = data.player();
                service.start(p, q1.getId());
                points.add(service.guess(p, q1.getId(), "movie", MEMENTO).points());
            }

            assertThat(points).isSortedAccordingTo((a, b) -> b - a); // never goes up
            assertThat(points.getLast()).isLessThan(points.getFirst());
            assertThat(pickCount(q1, MEMENTO)).isEqualTo(5);
        }
    }

    @Nested
    class Races {

        @Test
        void twoStartsAtOnceCreateOneAttempt() throws Exception {
            List<StartResponse> results = runTogether(8, () -> service.start(player, q1.getId()));

            assertThat(results).extracting(StartResponse::deadlineAt).containsOnly(START.plusSeconds(30));
            assertThat(attempts.count()).isEqualTo(1);
        }

        @Test
        void theSameCorrectGuessTwiceAtOnceScoresOnce() throws Exception {
            service.start(player, q1.getId());

            List<GuessResponse> results = runTogether(8, () -> guess(q1, MEMENTO));

            assertThat(results).extracting(GuessResponse::result).containsOnlyOnce(Result.CORRECT);
            assertThat(pickCount(q1, MEMENTO)).isEqualTo(1);
        }

        @Test
        void manyDifferentGuessesAtOnceLetOnlyOneThrough() throws Exception {
            service.start(player, q1.getId());
            long[] next = {5000};

            List<Object> outcomes = runTogetherCatching(10, () -> {
                long id;
                synchronized (next) {
                    id = next[0]++;
                }
                return guess(q1, id);
            });

            // the row lock makes them wait in line, and the time check refuses all but the first
            assertThat(outcomes).filteredOn(GuessResponse.class::isInstance).hasSize(1);
            assertThat(outcomes).filteredOn(TooManyRequestsException.class::isInstance).hasSize(9);
            QuestionAttempt a = attempts.findByPlayerIdAndQuestionId(player, q1.getId()).orElseThrow();
            assertThat(a.getBonusesUsed()).isEqualTo(1);
            assertThat(a.getWrongGuessCount()).isEqualTo(1);
        }

        /** Runs the same call on several threads, released at the same moment. */
        private <T> List<T> runTogether(int threads, Callable<T> call) throws Exception {
            List<T> results = new ArrayList<>();
            for (Object o : runTogetherCatching(threads, call)) {
                if (o instanceof Exception e) {
                    throw e;
                }
                @SuppressWarnings("unchecked") T t = (T) o;
                results.add(t);
            }
            return results;
        }

        /** Like runTogether, but each slot holds either the result or the exception that call threw. */
        private <T> List<Object> runTogetherCatching(int threads, Callable<T> call) throws Exception {
            CountDownLatch go = new CountDownLatch(1);
            try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
                List<Future<T>> futures = new ArrayList<>();
                for (int i = 0; i < threads; i++) {
                    futures.add(pool.submit(() -> {
                        go.await();
                        return call.call();
                    }));
                }
                go.countDown();
                List<Object> outcomes = new ArrayList<>();
                for (Future<T> f : futures) {
                    try {
                        outcomes.add(f.get());
                    } catch (ExecutionException e) {
                        outcomes.add(e.getCause());
                    }
                }
                return outcomes;
            }
        }
    }

    private int pickCount(Question q, long tmdbId) {
        Integer n = jdbc.query("select pick_count from answer_stat where question_id = ? and tmdb_id = ?",
                rs -> rs.next() ? rs.getInt(1) : 0, q.getId(), tmdbId);
        return n == null ? 0 : n;
    }
}
