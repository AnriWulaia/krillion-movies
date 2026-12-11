package com.krillion.daily;

import com.krillion.attempt.AttemptRepository;
import com.krillion.attempt.AttemptService;
import com.krillion.attempt.AttemptStatus;
import com.krillion.attempt.QuestionAttempt;
import com.krillion.question.Question;
import com.krillion.support.IntegrationTestBase;
import com.krillion.support.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.krillion.support.TestData.answer;
import static org.assertj.core.api.Assertions.assertThat;

class DailyFinalizerIntegrationTest extends IntegrationTestBase {

    private static final long INCEPTION = 27205;
    private static final long MEMENTO = 77;

    @Autowired
    private DailyFinalizer finalizer;
    @Autowired
    private AttemptService attemptService;
    @Autowired
    private AttemptRepository attempts;
    @Autowired
    private DailySetRepository dailySets;
    @Autowired
    private DailyService dailyService;
    @Autowired
    private GameDay gameDay;
    @Autowired
    private TestData data;

    private Question q1;
    private DailySet today;

    @BeforeEach
    void todaysSet() {
        q1 = data.question("Name a Nolan film", "movie",
                List.of(answer(INCEPTION, "Inception", 50), answer(MEMENTO, "Memento", 50)));
        today = data.dailySet(LocalDate.ofInstant(START, ZoneOffset.UTC), q1);
    }

    private UUID solve(long tmdbId) {
        UUID p = data.player();
        attemptService.start(p, q1.getId());
        attemptService.guess(p, q1.getId(), "movie", tmdbId);
        return p;
    }

    private QuestionAttempt attempt(UUID player) {
        return attempts.findByPlayerIdAndQuestionId(player, q1.getId()).orElseThrow();
    }

    @Test
    void sameAnswerEndsWithTheSamePointsForEveryone() {
        List<UUID> players = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            players.add(solve(INCEPTION));
        }
        int firstProvisional = attempt(players.getFirst()).getPointsProvisional();
        int lastProvisional = attempt(players.getLast()).getPointsProvisional();
        assertThat(firstProvisional).isGreaterThan(lastProvisional); // early solvers looked rarer

        assertThat(finalizer.finalizeSet(today.getId())).isEqualTo(DailyFinalizer.Outcome.FINALIZED);

        assertThat(players).extracting(p -> attempt(p).getPointsFinal()).containsOnly(lastProvisional);
    }

    @Test
    void theRarerAnswerStillWinsAfterFinalizing() {
        UUID common = solve(INCEPTION);
        solve(INCEPTION);
        solve(INCEPTION);
        UUID rare = solve(MEMENTO);

        finalizer.finalizeSet(today.getId());

        assertThat(attempt(rare).getPointsFinal()).isGreaterThan(attempt(common).getPointsFinal());
    }

    @Test
    void attemptsLeftRunningAreClosedWithZero() {
        UUID p = data.player();
        attemptService.start(p, q1.getId());
        clock.advance(Duration.ofMinutes(5));

        finalizer.finalizeSet(today.getId());

        assertThat(attempt(p).getStatus()).isEqualTo(AttemptStatus.EXPIRED);
        assertThat(attempt(p).getPointsFinal()).isZero();
    }

    @Test
    void waitsWhileSomeonesClockIsStillRunning() {
        UUID p = data.player();
        attemptService.start(p, q1.getId());

        assertThat(finalizer.finalizeSet(today.getId())).isEqualTo(DailyFinalizer.Outcome.STILL_RUNNING);
        assertThat(dailySets.findById(today.getId()).orElseThrow().getStatus()).isEqualTo(DailySetStatus.ACTIVE);
        assertThat(attempt(p).getStatus()).isEqualTo(AttemptStatus.IN_PROGRESS);
    }

    @Test
    void finalizingTwiceChangesNothing() {
        solve(INCEPTION);
        finalizer.finalizeSet(today.getId());

        assertThat(finalizer.finalizeSet(today.getId())).isEqualTo(DailyFinalizer.Outcome.ALREADY_FINALIZED);
    }

    @Test
    void theDailyOverviewShowsFinalPoints() {
        List<UUID> players = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            players.add(solve(INCEPTION));
        }
        finalizer.finalizeSet(today.getId());
        int finalPoints = attempt(players.getFirst()).getPointsFinal();

        assertThat(dailyService.getDaily(players.getFirst()).questions().getFirst().points()).isEqualTo(finalPoints);
    }

    @Test
    void schedulerFinalizesFinishedDaysAndCreatesUpcomingOnes() {
        solve(INCEPTION);
        List<LocalDate> created = new ArrayList<>();
        DailySetCreator creator = date -> {
            created.add(date);
            data.dailySet(date, q1);
        };
        DailyScheduler scheduler = new DailyScheduler(gameDay, dailySets, finalizer, Optional.of(creator));

        clock.advance(Duration.ofDays(1));   // the next day: yesterday is over, today has no set yet
        scheduler.run();

        assertThat(dailySets.findById(today.getId()).orElseThrow().getStatus()).isEqualTo(DailySetStatus.FINALIZED);
        LocalDate tomorrow = today.getPlayDate().plusDays(1);
        assertThat(created).containsExactly(tomorrow, tomorrow.plusDays(1));

        scheduler.run();   // nothing left to do
        assertThat(created).hasSize(2);
    }
}
