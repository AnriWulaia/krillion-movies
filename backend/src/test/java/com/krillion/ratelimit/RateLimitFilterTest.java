package com.krillion.ratelimit;

import com.krillion.support.MutableClock;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitFilterTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-06-01T12:00:00Z"));
    private final RateLimitProperties props = new RateLimitProperties(true,
            new RateLimitProperties.Rule(3, Duration.ofMinutes(1)), null, null, 10_000);
    private final RateLimiter limiter = new RateLimiter(clock, 10_000);
    private final RateLimitFilter filter = new RateLimitFilter(props, limiter);

    private MockHttpServletResponse call(String method, String path, String ip) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setRemoteAddr(ip);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    @Test
    void allowsUpToTheLimitThenRefuses() throws Exception {
        for (int i = 0; i < 3; i++) {
            assertThat(call("POST", "/api/auth/login", "1.1.1.1").getStatus()).isEqualTo(200);
        }
        MockHttpServletResponse refused = call("POST", "/api/auth/login", "1.1.1.1");

        assertThat(refused.getStatus()).isEqualTo(429);
        assertThat(refused.getHeader("Retry-After")).isEqualTo("20"); // one token every 20 s
        assertThat(refused.getContentAsString()).contains("TOO_MANY_REQUESTS");
    }

    @Test
    void tokensComeBackOverTime() throws Exception {
        for (int i = 0; i < 3; i++) {
            call("POST", "/api/auth/login", "1.1.1.1");
        }
        clock.advance(Duration.ofSeconds(20));

        assertThat(call("POST", "/api/auth/login", "1.1.1.1").getStatus()).isEqualTo(200);
        assertThat(call("POST", "/api/auth/login", "1.1.1.1").getStatus()).isEqualTo(429);
    }

    @Test
    void eachClientHasItsOwnLimit() throws Exception {
        for (int i = 0; i < 3; i++) {
            call("POST", "/api/auth/login", "1.1.1.1");
        }

        assertThat(call("POST", "/api/auth/login", "2.2.2.2").getStatus()).isEqualTo(200);
    }

    @Test
    void eachEndpointHasItsOwnLimit() throws Exception {
        for (int i = 0; i < 3; i++) {
            call("POST", "/api/auth/login", "1.1.1.1");
        }

        assertThat(call("GET", "/api/search", "1.1.1.1").getStatus()).isEqualTo(200);
        assertThat(call("POST", "/api/auth/register", "1.1.1.1").getStatus()).isEqualTo(200);
    }

    @Test
    void otherEndpointsAreNotLimited() throws Exception {
        for (int i = 0; i < 50; i++) {
            assertThat(call("GET", "/api/daily", "1.1.1.1").getStatus()).isEqualTo(200);
        }
    }

    @Test
    void canBeSwitchedOff() throws Exception {
        RateLimitFilter off = new RateLimitFilter(new RateLimitProperties(false,
                new RateLimitProperties.Rule(1, Duration.ofMinutes(1)), null, null, 10_000), limiter);
        for (int i = 0; i < 5; i++) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            off.doFilter(new MockHttpServletRequest("POST", "/api/auth/login"), response, new MockFilterChain());
            assertThat(response.getStatus()).isEqualTo(200);
        }
    }

    @Test
    void forgetsIdleClientsWhenTooManyAreTracked() {
        RateLimiter small = new RateLimiter(clock, 2);
        RateLimitProperties.Rule rule = new RateLimitProperties.Rule(3, Duration.ofMinutes(1));
        small.tryAcquire("a", rule);
        small.tryAcquire("b", rule);
        clock.advance(Duration.ofMinutes(2));

        small.tryAcquire("c", rule);

        assertThat(small.trackedKeys()).isEqualTo(1);
    }
}
