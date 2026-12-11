package com.krillion.leaderboard;

import com.krillion.common.BadRequestException;
import com.krillion.daily.DailySet;
import com.krillion.daily.DailySetRepository;
import com.krillion.leaderboard.dto.LeaderboardResponse;
import com.krillion.leaderboard.dto.LeaderboardResponse.Entry;
import com.krillion.question.Question;
import com.krillion.support.IntegrationTestBase;
import com.krillion.support.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static com.krillion.support.TestData.answer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LeaderboardServiceIntegrationTest extends IntegrationTestBase {

    @Autowired
    private LeaderboardService leaderboard;
    @Autowired
    private DailySetRepository dailySets;
    @Autowired
    private TestData data;

    private final LocalDate today = LocalDate.ofInstant(START, ZoneOffset.UTC);
    private final LocalDate yesterday = today.minusDays(1);
    private Question q1;
    private Question q2;
    private Question old;
    private DailySet yesterdaysSet;

    @BeforeEach
    void sets() {
        q1 = data.question("Today 1", "movie", List.of(answer(1, "A", 50)));
        q2 = data.question("Today 2", "movie", List.of(answer(2, "B", 50)));
        old = data.question("Yesterday 1", "movie", List.of(answer(3, "C", 50)));
        data.dailySet(today, q1, q2);
        yesterdaysSet = data.dailySet(yesterday, old);
    }

    // ---- direct inserts: the leaderboard is pure SQL over these tables -------------------

    private UUID registered(String name) {
        Long userId = jdbc.queryForObject(
                "insert into app_user (email, password_hash, display_name) values (?, 'x', ?) returning id",
                Long.class, name.toLowerCase() + "@example.test", name);
        UUID id = UUID.randomUUID();
        jdbc.update("insert into player (id, user_id) values (?, ?)", id, userId);
        return id;
    }

    private UUID anonymous() {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into player (id) values (?)", id);
        return id;
    }

    private void solved(UUID player, Question q, LocalDate date, int provisional, Integer fin) {
        attempt(player, q, date, "SOLVED", provisional, fin);
    }

    private void attempt(UUID player, Question q, LocalDate date, String status, int provisional, Integer fin) {
        Timestamp t = Timestamp.from(START);
        jdbc.update("""
                insert into question_attempt (player_id, question_id, play_date, status, started_at, deadline_at,
                                              points_provisional, points_final)
                values (?, ?, ?, ?, ?, ?, ?, ?)
                """, player, q.getId(), date, status, t, t, provisional, fin);
    }

    // ---- tests -----------------------------------------------------------------------

    @Test
    void ranksRegisteredPlayersByTodaysPoints() {
        UUID ann = registered("Ann");
        UUID bob = registered("Bob");
        solved(ann, q1, today, 40, null);
        solved(bob, q1, today, 90, null);
        solved(bob, q2, today, 20, null);
        solved(anonymous(), q1, today, 100, null);   // no account: not on the board

        LeaderboardResponse board = leaderboard.daily(null, null);

        assertThat(board.date()).isEqualTo(today);
        assertThat(board.players()).isEqualTo(2);
        assertThat(board.entries()).extracting(Entry::displayName, Entry::points, Entry::rank)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Bob", 110L, 1),
                        org.assertj.core.groups.Tuple.tuple("Ann", 40L, 2));
        assertThat(board.you()).isNull();
    }

    @Test
    void tiesShareARank() {
        solved(registered("Ann"), q1, today, 50, null);
        solved(registered("Bob"), q1, today, 50, null);
        solved(registered("Cid"), q1, today, 10, null);

        assertThat(leaderboard.daily(today, null).entries()).extracting(Entry::rank).containsExactly(1, 1, 3);
    }

    @Test
    void timedOutQuestionsCountZero() {
        UUID ann = registered("Ann");
        solved(ann, q1, today, 30, null);
        attempt(ann, q2, today, "EXPIRED", 0, null);

        Entry e = leaderboard.daily(today, null).entries().getFirst();
        assertThat(e.points()).isEqualTo(30);
        assertThat(e.solved()).isEqualTo(1);
    }

    @Test
    void finalPointsWinOverProvisionalOnes() {
        UUID ann = registered("Ann");
        solved(ann, old, yesterday, 80, 35);
        dailySets.findById(yesterdaysSet.getId()).ifPresent(s -> {
            s.markFinalized();
            dailySets.save(s);
        });

        LeaderboardResponse board = leaderboard.daily(yesterday, null);

        assertThat(board.finalized()).isTrue();
        assertThat(board.entries().getFirst().points()).isEqualTo(35);
    }

    @Test
    void marksTheCallerAndIncludesThemOutsideTheTop() {
        for (int i = 0; i < LeaderboardService.TOP + 5; i++) {
            solved(registered("P" + i), q1, today, 90, null);
        }
        UUID me = registered("Me");
        solved(me, q1, today, 10, null);

        LeaderboardResponse board = leaderboard.daily(today, me);

        assertThat(board.entries()).hasSize(LeaderboardService.TOP + 5);   // 55 tied at rank 1
        assertThat(board.entries()).noneMatch(Entry::you);
        assertThat(board.you()).isNotNull();
        assertThat(board.you().rank()).isEqualTo(LeaderboardService.TOP + 6);
        assertThat(board.you().you()).isTrue();
    }

    @Test
    void theTopIsCutOffAtFifty() {
        for (int i = 0; i < LeaderboardService.TOP + 10; i++) {
            solved(registered("P" + i), q1, today, 10 + i, null);   // all different points
        }

        LeaderboardResponse board = leaderboard.daily(today, null);

        assertThat(board.entries()).hasSize(LeaderboardService.TOP);
        assertThat(board.players()).isEqualTo(LeaderboardService.TOP + 10);
    }

    @Test
    void allTimeAddsUpEveryDay() {
        UUID ann = registered("Ann");
        UUID bob = registered("Bob");
        solved(ann, old, yesterday, 70, 60);
        solved(ann, q1, today, 50, null);
        solved(bob, q1, today, 100, null);

        LeaderboardResponse board = leaderboard.allTime(ann);

        assertThat(board.scope()).isEqualTo("all-time");
        assertThat(board.entries()).extracting(Entry::displayName).containsExactly("Ann", "Bob");
        assertThat(board.entries().getFirst().points()).isEqualTo(110);
        assertThat(board.entries().getFirst().days()).isEqualTo(2);
        assertThat(board.you().displayName()).isEqualTo("Ann");
    }

    @Test
    void futureDaysAreRefused() {
        assertThatThrownBy(() -> leaderboard.daily(today.plusDays(1), null)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void anEmptyBoard() {
        LeaderboardResponse board = leaderboard.daily(today, null);

        assertThat(board.entries()).isEmpty();
        assertThat(board.players()).isZero();
    }
}
