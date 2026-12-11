package com.krillion.auth;

import com.krillion.auth.dto.UserResponse;
import com.krillion.history.HistoryService;
import com.krillion.history.dto.HistoryResponse;
import com.krillion.player.PlayerResolver;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Requires login (see SecurityConfig). */
@RestController
@RequestMapping("/api/me")
public class MeController {

    private final AuthService authService;
    private final PlayerResolver playerResolver;
    private final HistoryService historyService;

    public MeController(AuthService authService, PlayerResolver playerResolver, HistoryService historyService) {
        this.authService = authService;
        this.playerResolver = playerResolver;
        this.historyService = historyService;
    }

    @GetMapping
    public UserResponse me(Authentication authentication) {
        return authService.profile(authentication.getName());
    }

    /** The account's results: lifetime totals and the last {@code days} days (default 30, at most 365). */
    @GetMapping("/history")
    public HistoryResponse history(@RequestParam(defaultValue = "30") int days) {
        // logged in, so this is always the account's player
        return historyService.history(playerResolver.resolve(null), days);
    }
}
