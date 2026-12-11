package com.krillion.ratelimit;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Applies {@link RateLimitProperties} per client IP to login, register and search. A refused
 * request gets 429 with a Retry-After header and the usual ApiError JSON body.
 *
 * The client is request.getRemoteAddr(). Behind a reverse proxy, turn on
 * server.forward-headers-strategy so that this is the real client and not the proxy.
 */
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimitProperties props;
    private final RateLimiter limiter;

    public RateLimitFilter(RateLimitProperties props, RateLimiter limiter) {
        this.props = props;
        this.limiter = limiter;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        RateLimitProperties.Rule rule = ruleFor(request);
        if (!props.enabled() || rule == null) {
            chain.doFilter(request, response);
            return;
        }
        String key = request.getRequestURI() + "|" + request.getRemoteAddr();
        RateLimiter.Decision decision = limiter.tryAcquire(key, rule);
        if (decision.allowed()) {
            chain.doFilter(request, response);
            return;
        }
        long seconds = Math.max(1, (decision.retryAfter().toMillis() + 999) / 1000);
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(seconds));
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"code\":\"TOO_MANY_REQUESTS\",\"message\":\"Too many requests, try again in "
                + seconds + " s\"}");
    }

    private RateLimitProperties.Rule ruleFor(HttpServletRequest request) {
        String path = request.getRequestURI();
        String method = request.getMethod();
        if ("POST".equals(method) && "/api/auth/login".equals(path)) {
            return props.login();
        }
        if ("POST".equals(method) && "/api/auth/register".equals(path)) {
            return props.register();
        }
        if ("GET".equals(method) && "/api/search".equals(path)) {
            return props.search();
        }
        return null;
    }
}
