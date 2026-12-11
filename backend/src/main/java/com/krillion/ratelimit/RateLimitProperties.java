package com.krillion.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Per-IP request limits for endpoints that are worth abusing: guessing passwords, creating
 * accounts in bulk, and burning the TMDB quota through search.
 *
 * Override a rule with both of its values, e.g. krillion.rate-limit.search.requests=200 and
 * krillion.rate-limit.search.per=1m.
 */
@ConfigurationProperties(prefix = "krillion.rate-limit")
public record RateLimitProperties(
        @DefaultValue("true") boolean enabled,
        Rule login,
        Rule register,
        Rule search,
        @DefaultValue("10000") int maxTrackedClients) {

    public RateLimitProperties {
        login = login != null ? login : new Rule(10, Duration.ofMinutes(1));
        register = register != null ? register : new Rule(5, Duration.ofMinutes(10));
        // typing in the search box sends a request at most every 250 ms
        search = search != null ? search : new Rule(120, Duration.ofMinutes(1));
    }

    /** At most {@code requests} per {@code per}, refilled smoothly over that time. */
    public record Rule(int requests, Duration per) {
        public Rule {
            if (requests < 1 || per == null || per.isZero() || per.isNegative()) {
                throw new IllegalArgumentException("a rate limit needs requests >= 1 and a positive duration");
            }
        }
    }
}
