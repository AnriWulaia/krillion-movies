package com.krillion.leaderboard;

import com.krillion.common.BadRequestException;
import com.krillion.daily.DailySet;
import com.krillion.daily.DailySetRepository;
import com.krillion.daily.DailySetStatus;
import com.krillion.daily.GameDay;
import com.krillion.leaderboard.dto.LeaderboardResponse;
import com.krillion.leaderboard.dto.LeaderboardResponse.Entry;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Rankings of registered players only: anonymous players have no name to show and could
 * flood the board with throwaway ids. Names are the generated display names, never emails.
 */
@Service
public class LeaderboardService {

    public static final int TOP = 50;

    /** Points that count for an attempt: final once the day is closed, provisional before. */
    private static final String POINTS =
            "case when a.status = 'SOLVED' then coalesce(a.points_final, a.points_provisional) else 0 end";

    /**
     * Scores per registered player, ranked, then only the top rows plus the caller's own row.
     * %s is the extra filter (the day, or nothing for all time).
     */
    private static final String RANKED = """
            with scores as (
                select a.player_id, u.display_name,
                       sum(%s)                                   as points,
                       count(*) filter (where a.status = 'SOLVED') as solved,
                       count(distinct a.play_date)                as days
                from question_attempt a
                join player p   on p.id = a.player_id
                join app_user u on u.id = p.user_id
                where true %s
                group by a.player_id, u.display_name
            ), ranked as (
                select *, rank() over (order by points desc, solved desc) as rnk,
                          count(*) over ()                                as players
                from scores
            )
            select * from ranked
            where rnk <= ? or player_id = cast(? as uuid)
            order by rnk, display_name
            """;

    private final JdbcTemplate jdbc;
    private final GameDay gameDay;
    private final DailySetRepository dailySets;

    public LeaderboardService(JdbcTemplate jdbc, GameDay gameDay, DailySetRepository dailySets) {
        this.jdbc = jdbc;
        this.gameDay = gameDay;
        this.dailySets = dailySets;
    }

    /**
     * @param date     the day to rank, null for today; future days are refused
     * @param playerId the caller's player when signed in, otherwise null
     */
    @Transactional(readOnly = true)
    public LeaderboardResponse daily(LocalDate date, UUID playerId) {
        LocalDate today = gameDay.today();
        LocalDate day = date == null ? today : date;
        if (day.isAfter(today)) {
            throw new BadRequestException("That day has not been played yet");
        }
        boolean finalized = dailySets.findByPlayDate(day).map(DailySet::getStatus)
                .map(s -> s == DailySetStatus.FINALIZED).orElse(false);
        Board board = query(RANKED.formatted(POINTS, "and a.play_date = ?"), false, playerId, day, TOP, playerId);
        return new LeaderboardResponse("daily", day, finalized, board.players(), board.entries(), board.you());
    }

    @Transactional(readOnly = true)
    public LeaderboardResponse allTime(UUID playerId) {
        Board board = query(RANKED.formatted(POINTS, ""), true, playerId, TOP, playerId);
        return new LeaderboardResponse("all-time", null, false, board.players(), board.entries(), board.you());
    }

    private record Board(int players, List<Entry> entries, Entry you) {
    }

    private Board query(String sql, boolean withDays, UUID me, Object... args) {
        List<Entry> top = new ArrayList<>();
        Entry[] you = {null};
        int[] players = {0};
        jdbc.query(sql, (ResultSet rs) -> {
            players[0] = rs.getInt("players");
            Entry e = entry(rs, withDays, me);
            if (e.rank() <= TOP) {
                top.add(e);
            }
            if (e.you()) {
                you[0] = e;
            }
        }, args);
        return new Board(players[0], top, you[0]);
    }

    private static Entry entry(ResultSet rs, boolean withDays, UUID me) throws SQLException {
        UUID player = rs.getObject("player_id", UUID.class);
        return new Entry(rs.getInt("rnk"), rs.getString("display_name"), rs.getLong("points"), rs.getInt("solved"),
                withDays ? rs.getInt("days") : null, player.equals(me));
    }
}
