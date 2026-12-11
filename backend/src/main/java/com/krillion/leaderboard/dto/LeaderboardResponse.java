package com.krillion.leaderboard.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDate;
import java.util.List;

/**
 * A ranking of registered players. Ties share a rank (1, 2, 2, 4).
 *
 * @param date    the day ranked, null for all time
 * @param finalized true when every point on the board is final (a finalized day)
 * @param entries the top of the board
 * @param you     the caller's own row when signed in and on the board, also when outside the top
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record LeaderboardResponse(String scope, LocalDate date, boolean finalized, int players,
                                  List<Entry> entries, Entry you) {

    /** @param days days played: only filled on the all-time board */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Entry(int rank, String displayName, long points, int solved, Integer days, boolean you) {
    }
}
