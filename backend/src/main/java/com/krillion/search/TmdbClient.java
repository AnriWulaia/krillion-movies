package com.krillion.search;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.krillion.common.ServiceUnavailableException;
import com.krillion.question.TmdbType;
import com.krillion.search.dto.SearchResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Thin wrapper around TMDB's search endpoints. Knows TMDB's JSON shape and turns it into
 * {@link SearchResult}s; caching and input checks live in {@link SearchService}.
 */
public class TmdbClient {

    private static final Logger log = LoggerFactory.getLogger(TmdbClient.class);

    private final TmdbProperties props;
    private final RestClient http;

    public TmdbClient(TmdbProperties props, RestClient.Builder builder) {
        this.props = props;
        builder.baseUrl(props.baseUrl());
        if (props.isBearerToken()) {
            builder.defaultHeader("Authorization", "Bearer " + props.apiKey());
        }
        this.http = builder.build();
    }

    /**
     * @param type  movie, tv or person; null searches all three at once (TMDB "multi" search)
     * @param query the text the player typed, already trimmed
     */
    public List<SearchResult> search(TmdbType type, String query) {
        if (!props.hasApiKey()) {
            throw new ServiceUnavailableException("Search is not configured (TMDB_API_KEY is missing)");
        }
        String endpoint = type == null ? "multi" : type.value();

        // values go in as URI variables so that characters like & and # in the query are encoded
        Map<String, Object> vars = new HashMap<>();
        vars.put("endpoint", endpoint);
        vars.put("query", query);
        vars.put("language", props.language());
        StringBuilder uri = new StringBuilder("/search/{endpoint}?query={query}&include_adult=false&language={language}&page=1");
        if (!props.isBearerToken()) {
            vars.put("apiKey", props.apiKey());
            uri.append("&api_key={apiKey}");
        }

        TmdbPage page;
        try {
            page = http.get().uri(uri.toString(), vars).retrieve().body(TmdbPage.class);
        } catch (RestClientException e) {
            // the message can contain the URL, and with it the api key, so it is not logged
            log.warn("TMDB search failed for type={}: {}", endpoint, e.getClass().getSimpleName());
            throw new ServiceUnavailableException("Search is unavailable right now, try again", e);
        }
        if (page == null || page.results() == null) {
            return List.of();
        }
        return page.results().stream()
                .map(item -> toResult(item, type))
                .filter(Objects::nonNull)
                .limit(props.maxResults())
                .toList();
    }

    private SearchResult toResult(TmdbItem item, TmdbType requested) {
        TmdbType type;
        if (requested != null) {
            type = requested;
        } else {
            // multi search also returns things like "collection": skip anything we can't use as an answer
            try {
                type = item.mediaType() == null ? null : TmdbType.fromValue(item.mediaType());
            } catch (IllegalArgumentException e) {
                type = null;
            }
            if (type == null) {
                return null;
            }
        }
        return switch (type) {
            case MOVIE -> new SearchResult(type.value(), item.id(), item.title(),
                    year(item.releaseDate()), image(item.posterPath()), null);
            case TV -> new SearchResult(type.value(), item.id(), item.name(),
                    year(item.firstAirDate()), image(item.posterPath()), null);
            case PERSON -> new SearchResult(type.value(), item.id(), item.name(),
                    null, image(item.profilePath()), item.knownForDepartment());
        };
    }

    private String image(String path) {
        return path == null || path.isBlank() ? null : props.imageBaseUrl() + path;
    }

    /** TMDB dates look like "2010-07-15" and are sometimes empty. */
    static Integer year(String date) {
        if (date == null || date.length() < 4) {
            return null;
        }
        try {
            return Integer.parseInt(date.substring(0, 4));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // ---- TMDB JSON ---------------------------------------------------------------------

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TmdbPage(List<TmdbItem> results) {
    }

    /** Fields of a movie, a show and a person in one record: TMDB leaves the others out. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record TmdbItem(
            long id,
            @JsonProperty("media_type") String mediaType,
            String title,
            String name,
            @JsonProperty("release_date") String releaseDate,
            @JsonProperty("first_air_date") String firstAirDate,
            @JsonProperty("poster_path") String posterPath,
            @JsonProperty("profile_path") String profilePath,
            @JsonProperty("known_for_department") String knownForDepartment) {
    }
}
