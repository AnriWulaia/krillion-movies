package com.krillion.ratelimit;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Token buckets kept in memory, one per key (rule + client). Each bucket holds up to
 * {@code requests} tokens and refills at {@code requests / per}; a request takes one token.
 * Short bursts are fine, a steady flood is not.
 *
 * In memory means per app instance and reset on restart, which is enough for one server.
 */
public class RateLimiter {

    /** The result of one check. retryAfter is how long until a token is free (zero when allowed). */
    public record Decision(boolean allowed, Duration retryAfter) {
    }

    private static final class Bucket {
        double tokens;
        Instant updatedAt;

        Bucket(double tokens, Instant updatedAt) {
            this.tokens = tokens;
            this.updatedAt = updatedAt;
        }
    }

    private final Clock clock;
    private final int maxKeys;
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    public RateLimiter(Clock clock, int maxKeys) {
        this.clock = clock;
        this.maxKeys = maxKeys;
    }

    public Decision tryAcquire(String key, RateLimitProperties.Rule rule) {
        Instant now = clock.instant();
        double perMilli = (double) rule.requests() / rule.per().toMillis();
        if (buckets.size() >= maxKeys) {
            evictFull(now, rule);
        }
        Bucket bucket = buckets.computeIfAbsent(key, k -> new Bucket(rule.requests(), now));
        synchronized (bucket) {
            long elapsed = Math.max(0, Duration.between(bucket.updatedAt, now).toMillis());
            bucket.tokens = Math.min(rule.requests(), bucket.tokens + elapsed * perMilli);
            bucket.updatedAt = now;
            if (bucket.tokens >= 1) {
                bucket.tokens -= 1;
                return new Decision(true, Duration.ZERO);
            }
            long waitMs = (long) Math.ceil((1 - bucket.tokens) / perMilli);
            return new Decision(false, Duration.ofMillis(waitMs));
        }
    }

    /**
     * Drops buckets that have been idle long enough to be full again: forgetting them changes
     * nothing. Keeps memory bounded when many different IPs pass by.
     */
    private void evictFull(Instant now, RateLimitProperties.Rule rule) {
        buckets.entrySet().removeIf(e -> Duration.between(e.getValue().updatedAt, now).compareTo(rule.per()) >= 0);
    }

    int trackedKeys() {
        return buckets.size();
    }
}
