package com.krillion.attempt;

import com.krillion.attempt.dto.GuessRequest;
import com.krillion.attempt.dto.GuessResponse;
import com.krillion.attempt.dto.StartResponse;
import com.krillion.player.PlayerResolver;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/questions")
public class AttemptController {

    private final PlayerResolver playerResolver;
    private final AttemptService attemptService;

    public AttemptController(PlayerResolver playerResolver, AttemptService attemptService) {
        this.playerResolver = playerResolver;
        this.attemptService = attemptService;
    }

    @PostMapping("/{questionId}/start")
    public StartResponse start(@PathVariable Long questionId,
                               @RequestHeader(value = "X-Player-Id", required = false) UUID playerId) {
        return attemptService.start(playerResolver.resolve(playerId), questionId);
    }

    @PostMapping("/{questionId}/guess")
    public GuessResponse guess(@PathVariable Long questionId,
                               @Valid @RequestBody GuessRequest body,
                               @RequestHeader(value = "X-Player-Id", required = false) UUID playerId) {
        return attemptService.guess(playerResolver.resolve(playerId), questionId,
                body.mediaType(), body.tmdbId());
    }
}
