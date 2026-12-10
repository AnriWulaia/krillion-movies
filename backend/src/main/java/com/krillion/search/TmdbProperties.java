package com.krillion.search;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Settings for talking to TMDB. The key stays on the server: the browser only ever calls /api/search.
 *
 * @param apiKey either a v3 API key (sent as ?api_key=) or a v4 read access token (sent as a Bearer header)
 */
@ConfigurationProperties(prefix = "krillion.tmdb")
public record TmdbProperties(
        String apiKey,
        @DefaultValue("https://api.themoviedb.org/3") String baseUrl,
        @DefaultValue("https://image.tmdb.org/t/p/w185") String imageBaseUrl,
        @DefaultValue("en-US") String language,
        @DefaultValue("3s") Duration connectTimeout,
        @DefaultValue("5s") Duration readTimeout,
        @DefaultValue("10") int maxResults,
        @DefaultValue("10m") Duration cacheTtl,
        @DefaultValue("1000") int cacheMaxEntries) {

    public boolean hasApiKey() {
        return apiKey != null && !apiKey.isBlank();
    }

    /** v4 read access tokens are JWTs, v3 keys are 32 hex characters. */
    public boolean isBearerToken() {
        return hasApiKey() && apiKey.startsWith("eyJ");
    }
}
