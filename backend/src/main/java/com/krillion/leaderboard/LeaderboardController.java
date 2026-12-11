package com.krillion.leaderboard;

import com.krillion.leaderboard.dto.LeaderboardResponse;
import com.krillion.player.PlayerResolver;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** Public: anyone can look. When signed in, the caller's own row is marked and always included. */
@RestController
@RequestMapping("/api/leaderboard")
public class LeaderboardController {

    private final LeaderboardService leaderboard;
    private final PlayerResolver playerResolver;

    public LeaderboardController(LeaderboardService leaderboard, PlayerResolver playerResolver) {
        this.leaderboard = leaderboard;
        this.playerResolver = playerResolver;
    }

    /** GET /api/leaderboard/daily?date=2026-12-10 (default today) */
    @GetMapping("/daily")
    public LeaderboardResponse daily(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return leaderboard.daily(date, playerResolver.signedInPlayer().orElse(null));
    }

    @GetMapping("/all-time")
    public LeaderboardResponse allTime() {
        return leaderboard.allTime(playerResolver.signedInPlayer().orElse(null));
    }
}
