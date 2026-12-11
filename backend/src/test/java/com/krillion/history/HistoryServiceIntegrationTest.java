package com.krillion.history;

import com.krillion.attempt.AttemptService;
import com.krillion.daily.DailyFinalizer;
import com.krillion.daily.DailySet;
import com.krillion.history.dto.HistoryResponse;
import com.krillion.question.Question;
import com.krillion.support.IntegrationTestBase;
import com.krillion.support.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static com.krillion.support.TestData.answer;
import static org.assertj.core.api.Assertions.assertThat;

class HistoryServiceIntegrationTest extends IntegrationTestBase {

    @Autowired
    private HistoryService history;
    @Autowired
    private AttemptService attempts;
    @Autowired
    private DailyFinalizer finalizer;
    @Autowired
    private TestData data;

    private final LocalDate day1 = LocalDate.ofInstant(START, ZoneOffset.UTC);
    private Question a1;
    private Question a2;
    private Question b1;
    private DailySet set1;
    private UUID player;

    @BeforeEach
    void twoDays() {
        // two answers, so neither one is "everybody's answer" from the start
        a1 = data.question("Name a Nolan film", "movie",
                List.of(answer(27205, "Inception", 50), answer(77, "Memento", 50)));
        a2 = data.question("Name a Pixar film", "movie", List.of(answer(862, "Toy Story", 50)));
        b1 = data.question("Name an HBO show", "tv", List.of(answer(1399, "Game of Thrones", 50)));
        set1 = data.dailySet(day1, a1, a2);
        data.dailySet(day1.plusDays(1), b1);
        player = data.player();
    }

    private void solve(Question q, long tmdbId) {
        attempts.start(player, q.getId());
        attempts.guess(player, q.getId(), q.getAcceptedType(), tmdbId);
    }

    @Test
    void anEmptyHistory() {
        HistoryResponse h = history.history(player, 30);

        assertThat(h.days()).isEmpty();
        assertThat(h.summary().daysPlayed()).isZero();
        assertThat(h.summary().bestDay()).isNull();
    }

    @Test
    void listsDaysNewestFirstWithAnswersAndPoints() {
        solve(a1, 27205);
        attempts.start(player, a2.getId());
        clock.advance(Duration.ofSeconds(40));            // a2 runs out of time
        clock.advance(Duration.ofDays(1));
        solve(b1, 1399);

        HistoryResponse h = history.history(player, 30);

        assertThat(h.days()).extracting(HistoryResponse.Day::date).containsExactly(day1.plusDays(1), day1);
        HistoryResponse.Day first = h.days().get(1);
        assertThat(first.questionCount()).isEqualTo(2);
        assertThat(first.solved()).isEqualTo(1);
        assertThat(first.questions()).extracting(HistoryResponse.Item::state).containsExactly("SOLVED", "EXPIRED");
        assertThat(first.questions().getFirst().answer().title()).isEqualTo("Inception");
        assertThat(first.questions().get(1).points()).isZero();
        assertThat(first.points()).isEqualTo(first.questions().getFirst().points());

        assertThat(h.summary().daysPlayed()).isEqualTo(2);
        assertThat(h.summary().solved()).isEqualTo(2);
        assertThat(h.summary().answered()).isEqualTo(3);
        assertThat(h.summary().totalPoints()).isEqualTo(h.days().get(0).points() + h.days().get(1).points());
    }

    @Test
    void showsFinalPointsOnceTheDayIsClosed() {
        solve(a1, 27205);
        for (int i = 0; i < 3; i++) {   // others pick the same answer, so it ends up commoner
            UUID other = data.player();
            attempts.start(other, a1.getId());
            attempts.guess(other, a1.getId(), "movie", 27205L);
        }
        int provisional = history.history(player, 30).days().getFirst().questions().getFirst().points();

        clock.advance(Duration.ofDays(1));
        finalizer.finalizeSet(set1.getId());

        HistoryResponse.Day day = history.history(player, 30).days().getFirst();
        assertThat(day.finalized()).isTrue();
        assertThat(day.questions().getFirst().points()).isLessThan(provisional);
    }

    @Test
    void onlyListsDaysInsideTheWindow() {
        solve(a1, 27205);
        clock.advance(Duration.ofDays(1));
        solve(b1, 1399);

        HistoryResponse h = history.history(player, 1);   // today only

        assertThat(h.days()).extracting(HistoryResponse.Day::date).containsExactly(day1.plusDays(1));
        assertThat(h.summary().daysPlayed()).isEqualTo(2);   // the totals still cover everything
    }
}
