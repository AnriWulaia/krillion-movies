package com.krillion.player;

import com.krillion.auth.AppUser;
import com.krillion.auth.AppUserRepository;
import com.krillion.common.BadRequestException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Works out who is playing for a game request:
 *  1. logged in (session cookie) -> the player that belongs to the account
 *  2. otherwise the X-Player-Id header -> that anonymous player (created on first use)
 *  3. otherwise -> 400
 *
 * A logged-in user always wins over the header.
 */
@Component
public class PlayerResolver {

    private final AppUserRepository users;
    private final PlayerService players;

    public PlayerResolver(AppUserRepository users, PlayerService players) {
        this.users = users;
        this.players = players;
    }

    /** @param headerPlayerId the X-Player-Id header value, or null if the request had none */
    public UUID resolve(UUID headerPlayerId) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken)) {
            AppUser user = users.findByEmail(authentication.getName())
                    .orElseThrow(() -> new IllegalStateException("Logged-in user no longer exists"));
            return players.getByUserId(user.getId()).getId();
        }
        if (headerPlayerId == null) {
            throw new BadRequestException("X-Player-Id header is required");
        }
        return players.getOrCreate(headerPlayerId).getId();
    }
}
