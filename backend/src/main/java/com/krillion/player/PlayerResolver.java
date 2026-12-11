package com.krillion.player;

import com.krillion.auth.AppUser;
import com.krillion.auth.AppUserRepository;
import com.krillion.common.BadRequestException;
import com.krillion.common.SignInRequiredException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

/**
 * Works out who is playing for a game request:
 *  1. logged in (session cookie) -> the player that belongs to the account
 *  2. otherwise the X-Player-Id header -> that anonymous player (created on first use);
 *     a UUID that belongs to an account gives 401 until the user signs in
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
        Optional<UUID> signedIn = signedInPlayer();
        if (signedIn.isPresent()) {
            return signedIn.get();
        }
        if (headerPlayerId == null) {
            throw new BadRequestException("X-Player-Id header is required");
        }
        Player player = players.getOrCreate(headerPlayerId);
        // an account's player is only playable while logged in, otherwise anyone who knows
        // (or copies) the UUID could play and score as that account
        if (player.isRegistered()) {
            throw new SignInRequiredException("This player belongs to an account: sign in to play as it");
        }
        return player.getId();
    }

    /** The logged-in account's player, or empty when nobody is logged in. Never creates anything. */
    public Optional<UUID> signedInPlayer() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return Optional.empty();
        }
        AppUser user = users.findByEmail(authentication.getName())
                .orElseThrow(() -> new IllegalStateException("Logged-in user no longer exists"));
        return Optional.of(players.getByUserId(user.getId()).getId());
    }
}
