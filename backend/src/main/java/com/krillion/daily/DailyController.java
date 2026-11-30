package com.krillion.daily;

import com.krillion.daily.dto.DailyResponse;
import com.krillion.player.PlayerResolver;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/daily")
public class DailyController {

    private final PlayerResolver playerResolver;
    private final DailyService dailyService;

    public DailyController(PlayerResolver playerResolver, DailyService dailyService) {
        this.playerResolver = playerResolver;
        this.dailyService = dailyService;
    }

    @GetMapping
    public DailyResponse daily(@RequestHeader(value = "X-Player-Id", required = false) UUID playerId) {
        return dailyService.getDaily(playerResolver.resolve(playerId));
    }
}
